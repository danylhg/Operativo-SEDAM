import fs from "fs";
import path from "path";
import { fileURLToPath } from "url";
import { pool } from "../db.js";
import { advancedPoiPosition, isTargetPoi } from "../utils/poiMotion.js";

/**
 * Transmite a la red SEDAM los waypoints y blancos PÚBLICOS de las operaciones activas, con las
 * mismas tramas que la web de SEDAM Móvil (messageBuilder.js), por el Bridge TCP de esta API:
 *   TRACKPOS,id_api,num,sidc,nombre,lat,lon,0,rumbo,velocidad      (blanco; lat/lon 0 → quitar)
 *   WAYPOINTPOS,id_api,num,sidc,nombre,lat,lon,0                   (waypoint)
 *   WAYPOINTPOS,id_api,num,REMOVE,0,0                              (quitar waypoint)
 * lat/lon con 4 decimales; num es un consecutivo de 3 dígitos por unidad ("001"–"999"), compartido
 * entre blancos y waypoints, como takeObjectSerial() de SEDAM Móvil. Cada vez que un punto vuelve a
 * hacerse público recibe un número NUEVO: el servidor SEDAM ignora un objeto ya retirado si vuelve
 * a llegar con el mismo número.
 * Se lee la base de datos cada TICK_MS, así no importa desde dónde se publicó (web o Android):
 *  - blancos: se reenvían cada 2 s con su posición actual (como useTrackPosTransmitter).
 *  - waypoints: al cambiar y cada WAYPOINT_REFRESH_MS, para quien se conecte después.
 *  - al pasar a privado, borrarse o cerrar la operación se manda la señal de quitar y se repite un
 *    rato (REMOVE_REPEAT_*) por si alguien estaba desconectado.
 *  - al (re)conectar se manda quitar lo de los últimos días que ya no es público y tenía número.
 */

const TICK_MS = 2_000;
const WAYPOINT_REFRESH_MS = 30_000;
const REMOVE_REPEAT_MS = 30_000;
const REMOVE_REPEAT_FOR_MS = 10 * 60_000;
const SWEEP_DAYS = 30;
const MAX_SERIAL = 999;
const DEFAULT_TARGET_SIDC = "SUGP-----------";
const DEFAULT_WAYPOINT_SIDC = "GFGPGPRW------X";
const API_DIR = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");

const clean = (text) => String(text ?? "").replace(/\[:\]/g, "").replace(/,/g, ";").trim();
const coord = (value) => Number(value).toFixed(4);

// SEDAM usa SIDC de 15 caracteres; los waypoints del dashboard vienen cortos ("GFGPGPRW---X").
function sedamSidc(raw, target) {
  const sidc = String(raw || "").trim().toUpperCase();
  if (!sidc) return target ? DEFAULT_TARGET_SIDC : DEFAULT_WAYPOINT_SIDC;
  if (sidc.length >= 15) return sidc.slice(0, 15);
  if (!target && sidc.endsWith("X")) return `${sidc.slice(0, -1).padEnd(14, "-")}X`;
  return sidc.padEnd(15, "-");
}

function describe(poi) {
  const target = isTargetPoi(poi);
  return {
    target,
    sidc: sedamSidc(poi.sidc || poi.icono_src, target),
    name: clean(poi.nombre) || (target ? "BLANCO" : "WAYPOINT"),
  };
}

async function fetchPublicPois() {
  const { rows } = await pool.query(
    `SELECT poi.id_poi, poi.nombre, poi.tipo_poi, poi.sidc, poi.icono_src, poi.latitud, poi.longitud,
            poi.visibilidad, poi.velocidad_kmh, poi.rumbo_grados, poi.movimiento_desde, poi.fecha_creacion
       FROM puntos_interes poi
       JOIN operacion o ON o.id_operacion = poi.id_operacion
      WHERE poi.activo = TRUE AND poi.visibilidad = 'PUBLICO' AND o.estado = 'ACTIVA'`
  );
  return rows;
}

// Todo lo reciente que pudo haberse transmitido alguna vez (público o no, borrado o no).
async function fetchRecentPois() {
  const { rows } = await pool.query(
    `SELECT id_poi, nombre, tipo_poi, sidc, icono_src
       FROM puntos_interes
      WHERE fecha_creacion > NOW() - make_interval(days => $1) AND tipo_poi <> 'RADAR'`,
    [SWEEP_DAYS]
  );
  return rows;
}

/** Números SEDAM (001–999) de cada punto, guardados para que sobrevivan a un reinicio. */
function createSerials(file, log) {
  let map = new Map(); // id_poi → "001"
  let next = 1;
  try {
    const saved = JSON.parse(fs.readFileSync(file, "utf8"));
    map = new Map(Object.entries(saved.serials || {}));
    next = Number(saved.next) || 1;
  } catch (err) {
    if (err.code !== "ENOENT") log.warn(`[SEDAM PUBLICAR] No se pudo leer ${file}: ${err.message}`);
  }
  const save = () => {
    try {
      fs.mkdirSync(path.dirname(file), { recursive: true });
      fs.writeFileSync(file, JSON.stringify({ next, serials: Object.fromEntries(map) }));
    } catch (err) {
      log.warn(`[SEDAM PUBLICAR] No se pudieron guardar los números: ${err.message}`);
    }
  };
  return {
    get: (idPoi) => map.get(idPoi),
    /** Número del punto; si no tiene, el siguiente libre (salta los ocupados y vuelve a 001 tras 999). */
    take(idPoi, busy = new Set()) {
      if (map.has(idPoi)) return map.get(idPoi);
      const used = new Set([...map.values(), ...busy]);
      let n = ((Math.max(1, next) - 1) % MAX_SERIAL) + 1;
      for (let i = 0; i < MAX_SERIAL && used.has(String(n).padStart(3, "0")); i += 1) n = (n % MAX_SERIAL) + 1;
      const serial = String(n).padStart(3, "0");
      map.set(idPoi, serial);
      next = (n % MAX_SERIAL) + 1;
      save();
      return serial;
    },
    release(idPoi) {
      if (map.delete(idPoi)) save();
    },
  };
}

export function startSedamPublisher({ sedam, env = process.env, log = console }) {
  if (!sedam) return null;

  const serials = createSerials(path.resolve(API_DIR, env.SEDAM_SERIALS_FILE || "storage/sedam/seriales.json"), log);
  const sent = new Map();       // id_poi → lo último enviado: { target, serial, sidc, name, signature, at }
  const tombstones = new Map(); // "id_poi:num" → { target, serial, sidc, name, until, at } (quitar repetido)
  let wasOnline = false;
  let lastError = "";
  let running = false;

  // mostrar = true deja la trama en el log ("TX [auto] ..."), que ver_bridge.py muestra como 📤.
  const send = (identity, body, mostrar = false) => {
    const event = body.slice(0, body.indexOf(","));
    const frame = `[:]${identity.session}[:]${body}`;
    sedam.send(event, frame);
    if (mostrar) log.log(`TX [auto] ${frame}`);
  };

  const sendRemove = (identity, info, now, mostrar = false) => {
    send(identity, info.target
      ? `TRACKPOS,${identity.id},${info.serial},${info.sidc},${info.name},0,0,0,0,0`
      : `WAYPOINTPOS,${identity.id},${info.serial},REMOVE,0,0`, mostrar);
    const key = `${info.idPoi}:${info.serial}`;
    const previous = tombstones.get(key);
    tombstones.set(key, { ...info, at: now, until: previous?.until ?? now + REMOVE_REPEAT_FOR_MS });
  };

  // Se quita de SEDAM y el punto pierde su número: si vuelve a ser público, sale con otro.
  const retire = (identity, idPoi, info, now) => {
    sendRemove(identity, { ...info, idPoi }, now, true);
    serials.release(idPoi);
  };

  const busySerials = () => new Set([...tombstones.values()].map((info) => info.serial));

  const tick = async () => {
    const identity = sedam.identity();
    if (!identity) {
      wasOnline = false;
      return;
    }
    // Al (re)conectar se manda todo de nuevo.
    const justConnected = !wasOnline;

    let pois;
    let recent = [];
    try {
      pois = await fetchPublicPois();
      if (justConnected) recent = await fetchRecentPois();
      lastError = "";
    } catch (err) {
      if (err.message !== lastError) log.warn(`[SEDAM PUBLICAR] No se pudieron leer los puntos: ${err.message}`);
      lastError = err.message;
      return;
    }
    wasOnline = true;

    const now = Date.now();
    const current = new Set();
    for (const poi of pois) {
      const pos = advancedPoiPosition(poi, now);
      if (!pos) continue;
      const idPoi = String(poi.id_poi);
      const { target, sidc, name } = describe(poi);
      let previous = sent.get(idPoi);
      current.add(idPoi);

      // Cambió de blanco a waypoint (o al revés): se quita el anterior y sale con número nuevo.
      if (previous && previous.target !== target) {
        retire(identity, idPoi, previous, now);
        previous = null;
      }
      const serial = serials.take(idPoi, busySerials());

      if (target) {
        const speed = Math.max(0.1, Number(poi.velocidad_kmh) || 0);
        const heading = Number(poi.rumbo_grados) || 0;
        // En el log solo al aparecer o cambiar (no en cada repetición de 2 s).
        const look = `${serial}|${sidc}|${name}|${heading.toFixed(1)}|${speed.toFixed(1)}`;
        const mostrar = justConnected || !previous || previous.look !== look;
        send(identity, `TRACKPOS,${identity.id},${serial},${sidc},${name},${coord(pos.lat)},${coord(pos.lon)},0,${heading.toFixed(1)},${speed.toFixed(1)}`, mostrar);
        sent.set(idPoi, { target, serial, sidc, name, look, at: now });
      } else {
        const signature = `${serial}|${sidc}|${name}|${coord(pos.lat)}|${coord(pos.lon)}`;
        const stale = justConnected || !previous || previous.signature !== signature
          || now - previous.at >= WAYPOINT_REFRESH_MS;
        if (stale) {
          const mostrar = justConnected || !previous || previous.signature !== signature;
          send(identity, `WAYPOINTPOS,${identity.id},${serial},${sidc},${name},${coord(pos.lat)},${coord(pos.lon)},0`, mostrar);
          sent.set(idPoi, { target, serial, sidc, name, signature, at: now });
        }
      }
    }

    // Dejó de ser público, se borró o se cerró la operación.
    for (const [idPoi, previous] of sent) {
      if (current.has(idPoi)) continue;
      retire(identity, idPoi, previous, now);
      sent.delete(idPoi);
    }

    // Recién conectados: quitar lo que se borró o se hizo privado mientras no había conexión
    // (solo lo que llegó a tener número, o sea, que alguna vez se transmitió).
    for (const poi of recent) {
      const idPoi = String(poi.id_poi);
      const serial = serials.get(idPoi);
      if (!serial || current.has(idPoi)) continue;
      retire(identity, idPoi, { ...describe(poi), serial }, now);
    }

    for (const [key, info] of tombstones) {
      if (now >= info.until) tombstones.delete(key);
      else if (now - info.at >= REMOVE_REPEAT_MS) sendRemove(identity, info, now);
    }
  };

  const timer = setInterval(() => {
    if (running) return;
    running = true;
    tick().finally(() => { running = false; });
  }, TICK_MS);
  log.log("[SEDAM PUBLICAR] Waypoints y blancos públicos se transmitirán a SEDAM.");

  return {
    stop() {
      clearInterval(timer);
    },
  };
}
