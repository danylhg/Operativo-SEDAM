import fs from "fs";
import net from "net";
import path from "path";
import { fileURLToPath } from "url";
import { pool } from "../db.js";
import { emitChatMessage } from "../sockets/index.js";
import { setSedamChatHandler } from "./sedamChat.service.js";
import { ensureSedamTrackingSchema, saveSedamPosition } from "../utils/sedamTracking.js";

/**
 * Bridge SEDAM: servidor TCP propio, copia del bridge.js del servidor SEDAM Móvil (servers/bridge.js
 * + util.js), para que el cliente Bridge SEDAM se conecte directo a esta API sin depender de SEDAM Móvil.
 * Las tramas que llegan se interpretan y se reparten por Socket.IO a la app móvil y al dashboard.
 * Por el mismo TCP se transmiten, con el mismo formato que SEDAM Móvil ("[:]SESION[:]TRAMA"), los
 * waypoints y blancos públicos (sedamPublisher) y lo que se escribe en el chat de la operación
 * (sedamChat.service): el chat General va al canal general de SEDAM y cada otro chat sale con su
 * propio id (722–799). Lo que SEDAM manda al canal general (o en privado a nuestro id) entra al chat General.
 *
 * Trama:  SESION[:]TIPO,campo1,campo2,...[:]TIPO,...
 *   OWNPOS,id,lat,lon,alt,rumbo,velocidad
 *   RADIOPOS,id,lat,lon,rumbo,velocidad,proveedor,fecha
 *   TRACKPOS,id_origen,serie,sidc,nombre,lat,lon,alt,rumbo,velocidad   (lat=0,lon=0 → borrar)
 *   WAYPOINTPOS,id_dueño,num,sidc,nombre,lat,lon,alt   (sidc=REMOVE → borrar)
 *   ID_ALIAS,id,alias
 *   MSGTXT,de,para,texto   (para=ALL o 0 → general)
 *   MSGGEOCHAT,de,lat,lon,texto
 *   MSGPANIC,id,ON|OFF
 *   SESSION_OUT,id
 *
 * Por el mismo puerto también entran ubicaciones de sistemas externos (VIRGULA) como líneas JSON;
 * ver parseLocationLine(). Si una deja de reportar SEDAM_EXTERNAL_TIMEOUT_S segundos (60), se quita.
 *
 * Variables de entorno:
 *   SEDAM_BRIDGE_PORT  puerto TCP donde escucha (5910; en SEDAM Móvil es 5908). Vacío = deshabilitado.
 *   SEDAM_BRIDGE_ID  nuestro id en la red SEDAM (como el id de un celular). Sin él solo se recibe:
 *     no se transmiten waypoints, blancos ni chat.
 *   SEDAM_BRIDGE_SESSION  sesión de trabajo ("801 SEDAMEMG1 SEDAMEMG1"). Si se define, solo se aceptan
 *     tramas de esa sesión; si no, se transmite en la última sesión que llegó por el Bridge.
 *   SEDAM_UNITS_FILE  catálogo id → { sidc, name } (por defecto data/sedam_units.json).
 *   SEDAM_STATE_FILE  último estado recibido (por defecto storage/sedam/estado.json; vacío = no guardar).
 *     SEDAM no repite los waypoints: sin este archivo, al reiniciar la API se perderían hasta que
 *     su dueño los vuelva a mandar. Solo guarda blancos, waypoints, alias y mensajes: las unidades y
 *     radios (OWNPOS, RADIOPOS, VIRGULA) no, para no mostrar posiciones viejas tras reiniciar.
 *   SEDAM_POSITION_SAVE_S  cada cuántos segundos, como máximo, se guarda en la tabla tracking_sedam
 *     la posición de cada unidad o radio (5; 0 = guardar todas).
 */

export const SEDAM_BRIDGE_EVENT = "sedam_bridge_event";
export const SEDAM_BRIDGE_SNAPSHOT = "sedam_bridge_snapshot";
export const SEDAM_BRIDGE_SUBSCRIBE = "sedam_bridge_subscribe";
export const SEDAM_BRIDGE_STATUS = "sedam_bridge_status";
// El operador borra de su mapa un blanco/waypoint de otro equipo: se ignora aunque lo sigan mandando.
export const SEDAM_BRIDGE_HIDE = "sedam_bridge_hide";

// Igual que bridge.js: detecta Bridges caídos sin FIN (cable/red).
const KEEPALIVE_MS = 10_000;
// Igual que SEDAM Móvil: el SESSION_IN se manda unos segundos después de conectar.
const SESSION_IN_DELAY_MS = 3_000;
const SESSION_OUT_GRACE_MS = 10_000;
const STATE_SAVE_MS = 10_000;
const EXTERNAL_CHECK_MS = 5_000;
const MAX_MESSAGES = 200;
const MAX_MESSAGE_LENGTH = 500;
// Cada unidad SEDAM firma en el chat de la operación con un usuario de sistema (inactivo, no puede
// iniciar sesión) cuyo nombre es su alias: "sedam_726" → "Hanger".
const SEDAM_CHAT_USERNAME_PREFIX = "sedam_";
// Un mensaje igual (de, para, texto) dentro de esta ventana es el mismo: eco del Bridge o del historial.
// Corta a propósito: una unidad que repite el mismo texto un par de minutos después ("Recibido")
// manda un mensaje nuevo y debe llegar.
const SAME_MESSAGE_WINDOW_MS = 10_000;
const MAX_HIDDEN = 2_000;
const API_DIR = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");

// Blancos (T...) y waypoints (W...) tienen dueño; las unidades y radios (OWNPOS, RADIOPOS, VIRGULA) no.
const isTrackedObject = (unit) => Boolean(unit?.owner);

const num = (value) => {
  const parsed = Number.parseFloat(String(value ?? "").trim());
  return Number.isFinite(parsed) ? parsed : null;
};

// Parte numérica sin ceros a la izquierda: el Bridge rebota "001" como "1" y deben ser el mismo
// objeto (igual que objectKey() de SEDAM Móvil).
const objectPart = (value) => {
  const text = String(value ?? "").trim();
  return /^\d+$/.test(text) ? String(Number.parseInt(text, 10)) : text;
};

// Id de unidad tal como lo usa SEDAM: algunos radios lo mandan como "726.0".
const unitId = (value) => {
  const text = String(value ?? "").trim();
  return /^\d+(?:\.0+)?$/.test(text) ? String(Number.parseInt(text, 10)) : text;
};

// Como sanitize() de SEDAM Móvil: sin separadores de sesión ni comas (rompen la trama) ni saltos de línea.
const cleanMessageText = (value) => String(value ?? "")
  .replace(/\[:\]/g, "")
  .replace(/,/g, ";")
  .replace(/\s*[\r\n]+\s*/g, " ")
  .trim()
  .slice(0, MAX_MESSAGE_LENGTH);

const sameMessage = (a, b) =>
  a.type === "message" && a.from === b.from && a.to === b.to && a.text === b.text &&
  Math.abs((a.ts || 0) - (b.ts || 0)) < SAME_MESSAGE_WINDOW_MS;

/** Nombre corto del operador ("Juan Pérez") para firmar en SEDAM lo que escribe en el chat. */
function shortName(fullName) {
  const words = String(fullName || "").trim().split(/\s+/).filter(Boolean);
  return words.length > 2 ? `${words[0]} ${words[words.length - 2]}` : words.join(" ");
}

// Ids SEDAM de los chats de la operación (los mismos de SedamMovilChatIds en Android). El chat
// General es el canal general de SEDAM; los demás se ven en SEDAM como una unidad con su propio id.
const CHAT_BASE_IDS = {
  VEHICULO: { id: "722", label: "Vehículo" },
  FLOTILLA: { id: "723", label: "Flotilla" },
  GRUPO: { id: "724", label: "Grupo" },
  CETS: { id: "725", label: "Todos los CET" },
  CET: { id: "726", label: "CET" },
  CELL: { id: "727", label: "Cell" },
  CUT: { id: "728", label: "CUT" },
};
// Cada conversación concreta (un CET, un vehículo, una flotilla...) recibe un id propio de este rango.
const FIRST_CONVERSATION_ID = 729;
const LAST_CONVERSATION_ID = 799;

/** Tipo de chat de un mensaje de la operación: null = General; si no, { type, key, label }. */
function chatChannelOf(message) {
  const destinoTipo = String(message?.destino_tipo || "").trim().toUpperCase();
  const destinatario = String(message?.destinatario_rol || "GLOBAL").trim().toUpperCase();
  const destinoId = String(message?.destino_id ?? "").trim();
  const destinoLabel = String(message?.destino_label ?? "").trim();
  if (!destinoTipo || destinoTipo === "GLOBAL" || destinoTipo === "UBICACION") {
    if (destinatario === "CET") return { type: "CETS" };
    if (destinatario === "CUT") return { type: "CUT" };
    return null;
  }
  if (destinoTipo === "CETS") return { type: "CETS" };
  if (destinoTipo === "CUTS") return { type: "CUT" };
  // El chat de vehículo manda la lista de ocupantes: la conversación es el vehículo (su nombre).
  if (destinoTipo === "CELL_LIST") return { type: "VEHICULO", key: destinoLabel || destinoId, label: destinoLabel };
  if (CHAT_BASE_IDS[destinoTipo]) {
    const key = destinoId && destinoId !== "ALL" ? destinoId : "";
    return { type: destinoTipo, key, label: destinoLabel };
  }
  return null;
}

/** Convierte un mensaje útil (sin sesión) en un evento normalizado, o null si no interesa. */
export function parseBridgeMessage(session, message) {
  const fields = String(message).trim().split(",");
  switch (fields[0]?.trim()) {
    case "OWNPOS": {
      const id = fields[1]?.trim();
      const lat = num(fields[2]);
      const lon = num(fields[3]);
      if (!id || lat === null || lon === null) return null;
      return { type: "unit", session, id, lat, lon, course: num(fields[5]), speed: num(fields[6]) };
    }
    case "RADIOPOS": {
      const id = fields[1]?.trim();
      const lat = num(fields[2]);
      const lon = num(fields[3]);
      if (!id || lat === null || lon === null) return null;
      return { type: "unit", session, id: `R${id}`, name: `Radio ${id}`, lat, lon, course: num(fields[4]), speed: num(fields[5]) };
    }
    case "TRACKPOS": {
      const unit = objectPart(fields[1]);
      const serial = objectPart(fields[2]);
      if (!unit || !serial) return null;
      const key = `T${unit}-${serial}`;
      const lat = num(fields[5]) ?? 0;
      const lon = num(fields[6]) ?? 0;
      if (lat === 0 && lon === 0) return { type: "gone", session, id: key, owner: unit };
      return {
        type: "unit", session, id: key, owner: unit, sidc: fields[3]?.trim() || null, name: fields[4]?.trim() || null,
        lat, lon, course: num(fields[8]), speed: num(fields[9]),
      };
    }
    case "WAYPOINTPOS": {
      // Igual que SEDAM Móvil: primero el dueño y después el número del waypoint (como TRACKPOS).
      const owner = objectPart(fields[1]);
      const waypoint = objectPart(fields[2]);
      if (!waypoint || !owner) return null;
      const key = `W${owner}-${waypoint}`;
      if (fields[3]?.trim().toUpperCase() === "REMOVE") return { type: "gone", session, id: key, owner };
      const lat = num(fields[5]);
      const lon = num(fields[6]);
      if (lat === null || lon === null) return null;
      if (lat === 0 && lon === 0) return { type: "gone", session, id: key, owner };
      return { type: "unit", session, id: key, owner, sidc: fields[3]?.trim() || null, name: fields[4]?.trim() || null, lat, lon, course: null, speed: null };
    }
    case "ID_ALIAS": {
      const id = fields[1]?.trim();
      const alias = fields[2]?.trim();
      return id && alias ? { type: "alias", session, id, alias } : null;
    }
    case "MSGTXT": {
      const from = unitId(fields[1]);
      const to = unitId(fields[2]);
      const text = fields.slice(3).join(",").trim();
      // El hardware Bittium usa "0" para el canal general; los celulares y el web, "ALL".
      return from && text ? { type: "message", session, from, to: !to || to === "0" ? "ALL" : to, text } : null;
    }
    case "MSGGEOCHAT": {
      const from = fields[1]?.trim();
      const lat = num(fields[2]);
      const lon = num(fields[3]);
      // El emisor cambia las comas del texto por ";" para no romper la trama.
      const text = fields.slice(4).join(",").replace(/;/g, ",").trim();
      if (!from || lat === null || lon === null || !text) return null;
      return { type: "geochat", session, from, lat, lon, text };
    }
    case "MSGPANIC": {
      const id = fields[1]?.trim();
      const state = fields[2]?.trim().toUpperCase();
      if (!id || (state !== "ON" && state !== "OFF")) return null;
      return { type: "panic", session, id, active: state === "ON" };
    }
    case "SESSION_OUT": {
      const id = fields[1]?.trim();
      return id ? { type: "gone", session, id, grace: true } : null;
    }
    default:
      return null;
  }
}

/**
 * Separa una trama del Bridge en sesión y mensajes útiles, igual que parseMessageFromBridge() +
 * inFromServer() de util.js: la sesión es lo que va antes del primer "[:]" (sin contar uno inicial) y cada mensaje, lo que va
 * entre los siguientes "[:]". Una trama sin sesión o sin mensajes se descarta.
 */
export function splitBridgeFrame(frame) {
  const text = String(frame ?? "");
  if (!text.includes("[:]")) return null;
  // El servidor intermedio reenvía las tramas de los celulares como "[:]SESION[:]..." (igual que
  // escucha_upstream.py): el "[:]" inicial se quita para que la sesión no quede vacía.
  const body = text.startsWith("[:]") ? text.slice(3) : text;
  const session = body.split("[:]")[0];
  const useful = body.substring(session.length);
  if (session.length === 0 || useful.length === 0) return null;
  return { session, messages: useful.split("[:]").filter((part) => part.length !== 0) };
}

/** Margen para relojes un poco adelantados antes de tomar una fecha como "en el futuro". */
const FUTURE_TOLERANCE_MS = 10 * 60_000;

/**
 * Ubicación de un sistema externo, igual que handleVirgula() de services/locations.js de SEDAM Móvil:
 * llega por el mismo puerto del Bridge como una línea JSON (UTF-8), sin sesión ni "[:]":
 *   {"provider":"VIRGULA","numeral":"U-205","latitude":19.43,"longitude":-99.13,"trackDate":"2026-06-22T12:47:00"}
 * Se publica como una unidad más, con el mismo id que su RADIOPOS ("R" + numeral). Devuelve null si no sirve.
 */
export function parseLocationLine(session, line) {
  let msg;
  try {
    msg = JSON.parse(line);
  } catch {
    return null;
  }
  return parseLocation(session, msg);
}

/** Igual que parseLocationLine() pero con el objeto ya leído (lo usa también el RabbitMQ de VIRGULA). */
export function parseLocation(session, msg) {
  // numeral como texto para conservar los ceros a la izquierda ("00101289").
  const numeral = msg?.numeral != null ? String(msg.numeral).trim() : "";
  const lat = num(msg?.latitude);
  const lon = num(msg?.longitude);
  if (!numeral || lat === null || lon === null) return null;
  // Algunos equipos traen el reloj mal (p. ej. año 2060): una fecha ilegible o en el futuro se cambia
  // por la hora de llegada, si no bloquearía todas las posiciones siguientes de esa unidad.
  const time = Date.parse(msg.trackDate);
  const trackDate = Number.isFinite(time) && time <= Date.now() + FUTURE_TOLERANCE_MS ? msg.trackDate : new Date().toISOString();
  return {
    type: "unit", session, id: `R${numeral}`, name: numeral,
    provider: String(msg.provider || "EXTERNO").trim(), trackDate,
    lat, lon, course: num(msg.course), speed: num(msg.speed),
  };
}

/** Eventos de una línea completa del Bridge (para pruebas y diagnóstico). */
export function parseBridgeLine(line) {
  const events = [];
  String(line ?? "").split(/\r\n|\r|\n/).forEach((part) => {
    const frame = splitBridgeFrame(part.trim());
    frame?.messages.forEach((message) => {
      const event = parseBridgeMessage(frame.session, message);
      if (event) events.push(event);
    });
  });
  return events;
}

/**
 * Copia de lo que llega de SEDAM, para revisar después las tramas reales (la red del KU no tiene
 * internet y ahí no se puede depurar). Se deja de escribir al llegar al límite; borrar el archivo
 * para volver a capturar.
 */
function createCapture(file, maxBytes, log) {
  if (!file || !maxBytes) return () => {};
  let size = 0;
  try {
    fs.mkdirSync(path.dirname(file), { recursive: true });
    size = fs.existsSync(file) ? fs.statSync(file).size : 0;
  } catch (err) {
    log.warn(`[BRIDGE SEDAM] Sin captura (${file}): ${err.message}`);
    return () => {};
  }
  return (origin, text) => {
    if (size >= maxBytes) return;
    const line = `${new Date().toISOString()} ${origin} ${String(text).slice(0, 2000).replace(/\r?\n/g, "\\n")}\n`;
    size += Buffer.byteLength(line);
    fs.appendFile(file, line, () => {});
  };
}

/** Catálogo id → { sidc, name } de las unidades de la red (el mismo que usa la app). */
function loadUnitCatalog(file, log) {
  try {
    return JSON.parse(fs.readFileSync(file, "utf8"));
  } catch (err) {
    log.warn(`[BRIDGE SEDAM] Sin catálogo de unidades (${file}): ${err.message}`);
    return {};
  }
}

export function startSedamBridge({ io, env = process.env, log = console }) {
  const listenPort = Number(env.SEDAM_BRIDGE_PORT) || 0;
  const onlySession = (env.SEDAM_BRIDGE_SESSION || "").trim();
  const myId = unitId(env.SEDAM_BRIDGE_ID) || null;
  // Nombre fijo de nuestro id (dueño de los waypoints y blancos públicos). Los operadores escriben en
  // el General desde su propio id, así que este alias no cambia con cada mensaje.
  const myAlias = cleanMessageText(env.SEDAM_BRIDGE_ALIAS || "OPERACIONES").slice(0, 40);

  if (!listenPort) {
    log.log("[BRIDGE SEDAM] Deshabilitado (define SEDAM_BRIDGE_PORT).");
    return null;
  }
  if (!myId) log.warn("[BRIDGE SEDAM] Sin SEDAM_BRIDGE_ID: solo se recibe, no se transmite a SEDAM.");

  const catalog = loadUnitCatalog(path.resolve(API_DIR, env.SEDAM_UNITS_FILE || "data/sedam_units.json"), log);
  const capture = createCapture(
    path.resolve(API_DIR, env.SEDAM_CAPTURE_FILE ?? "storage/sedam/captura.log"),
    Number(env.SEDAM_CAPTURE_MAX_MB ?? 20) * 1024 * 1024,
    log,
  );

  // Último estado por id, para entregarlo completo a quien se suscribe después.
  const units = new Map();
  const aliases = new Map();
  const panics = new Set();
  const messages = [];
  const goneTimers = new Map();
  const hidden = new Set(); // ids de blancos/waypoints ajenos que el operador borró
  const chatIds = new Map(); // "TIPO:conversación" → id SEDAM (729–799), estable entre reinicios

  const stateSetting = env.SEDAM_STATE_FILE ?? "storage/sedam/estado.json";
  const stateFile = stateSetting ? path.resolve(API_DIR, stateSetting) : null;
  let stateDirty = false;
  let savedSession = ""; // última sesión de la red, para transmitir aunque aún no llegue nada tras reiniciar
  if (stateFile) {
    try {
      const saved = JSON.parse(fs.readFileSync(stateFile, "utf8"));
      // Las unidades y radios de un archivo anterior se ignoran: su posición ya no es actual.
      (saved.units || []).filter(isTrackedObject).forEach((unit) => units.set(unit.id, unit));
      Object.entries(saved.aliases || {}).forEach(([id, alias]) => aliases.set(id, alias));
      (saved.messages || []).slice(-MAX_MESSAGES).forEach((msg) => messages.push(msg));
      (saved.hidden || []).forEach((id) => hidden.add(id));
      Object.entries(saved.chatIds || {}).forEach(([key, id]) => chatIds.set(key, String(id)));
      savedSession = String(saved.session || "");
      hidden.forEach((id) => units.delete(id));
      log.log(`[BRIDGE SEDAM] Estado anterior cargado: ${units.size} unidades/objetos, ${aliases.size} alias.`);
    } catch (err) {
      if (err.code !== "ENOENT") log.warn(`[BRIDGE SEDAM] No se pudo leer ${stateFile}: ${err.message}`);
    }
  }
  const saveState = () => {
    if (!stateFile || !stateDirty) return;
    stateDirty = false;
    const data = JSON.stringify({ units: [...units.values()].filter(isTrackedObject), aliases: Object.fromEntries(aliases), messages, hidden: [...hidden], chatIds: Object.fromEntries(chatIds), session: lastSession });
    fs.mkdir(path.dirname(stateFile), { recursive: true }, () => {
      fs.writeFile(`${stateFile}.tmp`, data, (err) => {
        if (err) return log.warn(`[BRIDGE SEDAM] No se pudo guardar el estado: ${err.message}`);
        fs.rename(`${stateFile}.tmp`, stateFile, () => {});
      });
    });
  };
  const saveTimer = stateFile ? setInterval(saveState, STATE_SAVE_MS) : null;

  // Estado del Bridge, para que el dashboard muestre por qué no llegan unidades.
  const status = {
    listenPort,
    bridgeClients: 0,
    id: myId,
    session: onlySession || null,
    lastFrameAt: null,
  };
  const emitStatus = () => io.emit(SEDAM_BRIDGE_STATUS, status);

  // Historial en la base de datos (tracking_sedam), como máximo una posición cada N segundos por unidad.
  const positionSaveMs = Math.max(0, Number(env.SEDAM_POSITION_SAVE_S ?? 5) || 0) * 1000;
  ensureSedamTrackingSchema().catch((err) => log.warn(`[tracking_sedam] No se pudo crear la tabla: ${err.message}`));
  const lastPositionSave = new Map();
  const savePosition = (unit) => {
    const now = Date.now();
    if (positionSaveMs && now - (lastPositionSave.get(unit.id) || 0) < positionSaveMs) return;
    lastPositionSave.set(unit.id, now);
    saveSedamPosition(unit, log);
  };

  const forget = (id) => {
    clearTimeout(goneTimers.get(id));
    goneTimers.delete(id);
    units.delete(id);
    stateDirty = true;
  };

  const publish = (event) => {
    if (onlySession && event.session !== onlySession) return;
    // Con el Bridge conectado, SEDAM nos regresa nuestros propios waypoints y blancos: ya están en el mapa.
    if (event.owner && event.owner === myId) return;
    if (hidden.has(event.id)) return;
    status.lastFrameAt = Date.now();
    if (event.type !== "gone") stateDirty = true;
    if (event.type === "unit") {
      const entry = catalog[event.id];
      if (entry) {
        event.sidc = event.sidc || entry.sidc;
        event.name = event.name || entry.name;
      }
      clearTimeout(goneTimers.get(event.id));
      goneTimers.delete(event.id);
      units.set(event.id, { ...units.get(event.id), ...event, receivedAt: Date.now() });
      if (!isTrackedObject(event)) savePosition(units.get(event.id));
    } else if (event.type === "alias") {
      aliases.set(event.id, event.alias);
    } else if (event.type === "panic") {
      if (event.active) panics.add(event.id);
      else panics.delete(event.id);
    } else if (event.type === "message" || event.type === "geochat") {
      event.ts = event.ts || Date.now();
      // Lo que mandamos ya está en la lista: SEDAM puede regresarlo por el Bridge.
      if (event.type === "message" && messages.some((msg) => sameMessage(msg, event))) return;
      messages.push(event);
      if (messages.length > MAX_MESSAGES) messages.shift();
      if (event.type === "message") deliverToOperationChat(event);
    } else if (event.type === "gone") {
      if (event.grace) {
        // SESSION_OUT: se da un margen antes de olvidar la unidad, como hace el dashboard.
        clearTimeout(goneTimers.get(event.id));
        goneTimers.set(event.id, setTimeout(() => forget(event.id), SESSION_OUT_GRACE_MS));
      } else {
        forget(event.id);
      }
    }
    io.emit(SEDAM_BRIDGE_EVENT, event);
  };

  // Las ubicaciones externas (VIRGULA) no mandan SESSION_OUT. Por defecto se quedan en el mapa con su
  // última posición (y se guardan en el estado); con SEDAM_EXTERNAL_TIMEOUT_S > 0 se quitan si dejan
  // de reportar ese tiempo.
  const externalTimeoutMs = Math.max(0, Number(env.SEDAM_EXTERNAL_TIMEOUT_S) || 0) * 1000;
  const externalTimer = setInterval(() => {
    if (!externalTimeoutMs) return;
    const now = Date.now();
    units.forEach((unit, id) => {
      if (!unit.provider || now - (unit.receivedAt || 0) <= externalTimeoutMs) return;
      log.log(`[LOC] ${unit.provider} numeral=${unit.name} sin reportar en ${externalTimeoutMs / 1000} s: se quita del mapa`);
      forget(id);
      io.emit(SEDAM_BRIDGE_EVENT, { type: "gone", id });
    });
  }, EXTERNAL_CHECK_MS);

  io.on("connection", (client) => {
    client.on(SEDAM_BRIDGE_SUBSCRIBE, () => {
      client.emit(SEDAM_BRIDGE_SNAPSHOT, {
        units: [...units.values()],
        aliases: Object.fromEntries(aliases),
        panics: [...panics],
        messages,
        status,
      });
    });
    client.on(SEDAM_BRIDGE_HIDE, (payload) => {
      const id = String(payload?.id || "");
      // Solo blancos (T...) y waypoints (W...); las unidades se van solas con SESSION_OUT.
      if (!/^[TW]/.test(id)) return;
      hidden.add(id);
      if (hidden.size > MAX_HIDDEN) hidden.delete(hidden.values().next().value);
      forget(id);
      io.emit(SEDAM_BRIDGE_EVENT, { type: "gone", id });
    });
  });

  // ── Servidor TCP del Bridge (copia de servers/bridge.js de SEDAM Móvil) ─────

  const clientsTCP = [];
  let lastSession = savedSession;
  const currentSession = () => onlySession || lastSession;
  status.session = currentSession() || null;
  const announcedSession = new Map(); // socket → sesión en la que ya se mandó nuestro SESSION_IN

  // Igual que sendBridgeSEDAM() de SEDAM Móvil, pero terminada en "\n" (como escucha_upstream.py)
  // para que el receptor no pegue una trama con la siguiente.
  function sendBridgeSEDAM(msg) {
    if (clientsTCP.length > 0) {
      clientsTCP.forEach((socket) => socket.write(`${msg}\n`));
    } else {
      log.log("[BRIDGE] Sin clientes SEDAM activos, mensaje descartado");
    }
  }

  // Nos anunciamos en la sesión como lo hace SEDAM Móvil con cada dispositivo que entra.
  function announce(socket) {
    const session = currentSession();
    if (!myId || !session || socket.destroyed || socket.role === "location" || announcedSession.get(socket) === session) return;
    announcedSession.set(socket, session);
    const frame = `[:]${session}[:]SESSION_IN,${myId}`;
    socket.write(`${frame}\n`);
    log.log(frame);
    if (myAlias) {
      const alias = `[:]${session}[:]ID_ALIAS,${myId},${myAlias}`;
      socket.write(`${alias}\n`);
      log.log(alias);
    }
  }

  // Como routeLine() de SEDAM Móvil: el SEDAM usa el separador '[:]' y el sistema externo de
  // ubicaciones (VIRGULA) manda JSON, una línea = un objeto que empieza con '{'.
  function routeLine(socket, line) {
    if (line[0] === "{") {
      markLocationSocket(socket);
      const event = parseLocationLine(currentSession(), line);
      if (!event) {
        log.log(`[LOC] Ubicación inválida, se descarta: ${line}`);
        return;
      }
      publishLocation(event, "tcp");
      return;
    }
    if (!line.includes("[:]")) {
      log.log(`[BRIDGE][???] ${line}`);
      return;
    }
    const frame = splitBridgeFrame(line);
    if (!frame) return;
    if ((!onlySession || frame.session === onlySession) && frame.session !== lastSession) {
      lastSession = frame.session;
      stateDirty = true;
      status.session = currentSession();
      emitStatus();
      clientsTCP.forEach(announce);
    }
    frame.messages.forEach((message) => {
      // Como "RX IMPORTANT :" de SEDAM Móvil, con la sesión para que ver_bridge.py la muestre.
      log.log(`RX IMPORTANT [${frame.session}] :${message}`);
      const event = parseBridgeMessage(frame.session, message);
      if (event) publish(event);
    });
  }

  function publishLocation(event, origin) {
    // Una posición atrasada (de la cola acumulada) no reemplaza a una más reciente ya guardada.
    // (Una guardada con fecha en el futuro, de un reloj mal puesto, no cuenta.)
    const previous = Date.parse(units.get(event.id)?.trackDate);
    if (previous <= Date.now() + FUTURE_TOLERANCE_MS && Date.parse(event.trackDate) < previous) return;
    log.log(`[LOC:${origin}] ${event.provider} numeral=${event.name} ${event.lat},${event.lon} @ ${event.trackDate}`);
    publish(event);
  }

  // Un emisor de ubicaciones no es un Bridge SEDAM: no se le transmite nada ni cuenta como enlace.
  function markLocationSocket(socket) {
    if (socket.role === "location") return;
    socket.role = "location";
    removeSocket(socket);
  }

  function removeSocket(socket) {
    const index = clientsTCP.indexOf(socket);
    if (index > -1) clientsTCP.splice(index, 1);
    announcedSession.delete(socket);
    status.bridgeClients = clientsTCP.length;
    emitStatus();
  }

  const server = net.createServer((socket) => {
    const origin = `${socket.remoteAddress}:${socket.remotePort}`;
    log.log(`New client socket tcp ${origin}`);
    clientsTCP.push(socket);
    status.bridgeClients = clientsTCP.length;
    emitStatus();
    // Bridge nuevo: los alias de los chats se vuelven a anunciar con el siguiente mensaje.
    chatAliasSent.clear();

    // Detecta SEDAM caídos sin FIN (cable/red): sin esto el socket muerto se
    // queda en clientsTCP y se le sigue escribiendo.
    socket.setKeepAlive(true, KEEPALIVE_MS);
    setTimeout(() => announce(socket), SESSION_IN_DELAY_MS);

    // El bridge SEDAM separa mensajes con '\n' pero NO termina la ráfaga con
    // '\n'. Si se esperara la línea completa, el último mensaje de cada ráfaga
    // quedaría retenido y se pegaría al primero de la siguiente. Por eso, como
    // el server original, cada chunk se procesa completo al llegar.
    socket.on("data", (chunk) => {
      const text = chunk.toString("utf8");
      capture(`tcp:${socket.remoteAddress}`, text);
      text.split(/\r\n|\r|\n/).forEach((part) => {
        const line = part.trim();
        if (!line) return;
        try {
          routeLine(socket, line);
        } catch (err) {
          log.error(`[BRIDGE] Trama inválida: ${err.message}`);
        }
      });
    });

    socket.on("end", () => {
      log.log(`Closing connection with the client socket tcp ${origin}`);
    });
    socket.on("error", (err) => {
      log.log(`Error(client socket tcp): ${err}`);
    });
    // 'close' llega siempre (tras end, error o destroy): único punto de limpieza.
    socket.on("close", () => {
      removeSocket(socket);
      log.log(`Client socket tcp closed ${origin}`);
    });
  });
  server.on("error", (err) => log.error(`[BRIDGE] Error del servidor TCP: ${err.message}`));
  server.listen(listenPort, "0.0.0.0", () => log.log(`Socket Server *:${listenPort}`));

  // Consola para mandar tramas a mano hacia abajo, como en escucha_upstream.py. Solo escucha en
  // 127.0.0.1 DENTRO del contenedor (no se publica): se usa con scripts/consola-bridge.js.
  const consolePort = Number(env.SEDAM_BRIDGE_CONSOLE_PORT ?? 5911) || 0;
  let consoleServer = null;
  if (consolePort) {
    consoleServer = net.createServer((con) => {
      con.setEncoding("utf8");
      let pending = "";
      con.on("data", (chunk) => {
        const lines = (pending + chunk).split(/\r?\n/);
        pending = lines.pop() ?? "";
        lines.map((line) => line.trim()).filter(Boolean).forEach((line) => {
          if (!clientsTCP.length) {
            con.write("SIN_CLIENTES\n");
            return;
          }
          sendBridgeSEDAM(line);
          log.log(`TX [consola] ${line}`);
          con.write(`OK ${clientsTCP.length}\n`);
          // El servidor intermedio no nos regresa lo que mandamos: se procesa aquí también para que
          // aparezca en el dashboard y la app igual que lo ven los equipos SEDAM.
          const frame = splitBridgeFrame(line);
          frame?.messages.forEach((message) => {
            const event = parseBridgeMessage(frame.session, message);
            if (event) publish(event);
          });
        });
      });
      con.on("error", () => {});
    });
    consoleServer.on("error", (err) => log.error(`[BRIDGE] Consola: ${err.message}`));
    consoleServer.listen(consolePort, "127.0.0.1");
  }

  /** Transmisión a SEDAM por el Bridge (la usan sedamPublisher y el chat de la operación). */
  const sedam = {
    /** Nuestro id y la sesión, o null si no hay Bridge conectado, id configurado o sesión conocida. */
    identity() {
      const session = currentSession();
      return myId && session && clientsTCP.length > 0 ? { id: myId, session } : null;
    },
    send(_event, frame) {
      sendBridgeSEDAM(frame);
    },
  };
  setSedamChatHandler(forwardChat);

  // ── Chat de la operación ↔ chat SEDAM ──────────────────────────────────────

  // id SEDAM de un chat → alias ya anunciado en esta conexión
  const chatAliasSent = new Map();
  const sedamChatUsers = new Map(); // id SEDAM → { userId, name }

  // Igual que SEDAM Móvil: cada trama sale como "[:]SESION[:]TIPO,...".
  function sendFrame(identity, body) {
    const frame = `[:]${identity.session}[:]${body}`;
    sedam.send(body.slice(0, body.indexOf(",")), frame);
    log.log(`TX [auto] ${frame}`); // ver_bridge.py lo muestra como 📤
  }

  function unitName(id) {
    if (id === "HQ") return "Puesto de Mando";
    return aliases.get(id) || catalog[id]?.name || units.get(id)?.name || id;
  }

  /**
   * Id SEDAM estable (729–799) para una clave ("CET:12", "AUTOR:u5"...), guardado entre reinicios.
   * No reutiliza ids ya asignados ni los de unidades SEDAM vistas. null si ya no hay libres.
   */
  function allocateChatId(key) {
    let id = chatIds.get(key);
    if (id) return id;
    const used = new Set([...chatIds.values(), ...units.keys(), String(myId ?? "")]);
    for (let n = FIRST_CONVERSATION_ID; n <= LAST_CONVERSATION_ID && !id; n += 1) {
      if (!used.has(String(n))) id = String(n);
    }
    if (!id) return null;
    chatIds.set(key, id);
    stateDirty = true;
    return id;
  }

  /** Id SEDAM de un chat y el alias con el que se ve en SEDAM. */
  function sedamChatIdFor(channel) {
    const base = CHAT_BASE_IDS[channel.type];
    if (!channel.key) return { id: base.id, alias: base.label };
    // Sin ids libres la conversación sale con el id de su tipo.
    const id = allocateChatId(`${channel.type}:${channel.key}`);
    if (!id) return { id: base.id, alias: base.label };
    return { id, alias: `${base.label} ${channel.label || channel.key}` };
  }

  /**
   * Id SEDAM propio de cada operador para el canal general: SEDAM guarda un solo nombre por id, así
   * que si todos escribieran con nuestro id, el último alias renombraría los mensajes anteriores.
   */
  function authorSedamId(message) {
    const key = message.id_usuario ? `AUTOR:u${message.id_usuario}`
      : message.id_personal ? `AUTOR:p${message.id_personal}` : null;
    const id = key ? allocateChatId(key) : null;
    // Si en ese id ya transmite una unidad real, no se usa (sería hacerse pasar por ella).
    return id && !units.has(id) ? id : null;
  }

  /**
   * Mensaje nuevo del chat de la operación. El General sale al canal general de SEDAM desde nuestra
   * serie; cualquier otro chat sale como privado desde su propio id a cada unidad SEDAM de la sesión,
   * que lo ve como una conversación aparte con ese alias. Va firmado con el nombre del operador.
   */
  function forwardChat(message) {
    const identity = sedam.identity();
    if (!identity) {
      log.warn(`[CHAT SEDAM] Sin Bridge conectado (o sin SEDAM_BRIDGE_ID): el mensaje ${message.id_mensaje} no se transmitió.`);
      return;
    }
    const content = String(message.contenido || "").trim() ||
      (message.attachment_kind ? "📎 Archivo adjunto (ver en Operaciones)" : "");
    if (!content) return;
    const author = cleanMessageText(shortName(message.autor_nombre)).slice(0, 40);
    const channel = chatChannelOf(message);

    if (!channel) {
      // En el General cada operador escribe desde su propio id SEDAM, con su nombre como alias:
      // SEDAM muestra "Daniela Hernandez" como remitente y el texto sale limpio. Sin id propio
      // (sin ids libres) sale desde el nuestro.
      const text = cleanMessageText(content);
      const from = authorSedamId(message) || identity.id;
      // Se anuncia antes de cada mensaje (es una trama corta): así lo ven también los celulares que
      // se conectaron después. Va también como "727.0" porque SEDAM Móvil recibe así los remitentes
      // del historial y con "727" no encuentra el alias.
      if (author) {
        sendFrame(identity, `ID_ALIAS,${from},${author}`);
        if (/^\d+$/.test(from)) sendFrame(identity, `ID_ALIAS,${from}.0,${author}`);
      }
      // El canal general de SEDAM es el destinatario "0" (como los Bittium); al recibir, "0" y "ALL"
      // se tratan igual.
      sendFrame(identity, `MSGTXT,${from},0,${text}`);
      log.log(`[CHAT SEDAM] General: ${author || "?"} (id ${from})`);
      // Queda en la lista de mensajes SEDAM (y evita repetirlo si SEDAM lo regresa por el Bridge).
      publish({ type: "message", session: identity.session, from, to: "ALL", text, ts: Date.now() });
      return;
    }

    // Los demás chats salen con el alias de la conversación ("CET Alfa"): ahí el nombre del
    // operador va dentro del texto para saber quién escribió.
    const text = cleanMessageText(author ? `${author}: ${content}` : content);
    const { id, alias } = sedamChatIdFor(channel);
    // Ese id lo trae una unidad real (o nuestra serie): mandar con él sería hacerse pasar por ella.
    if (id === identity.id || units.has(id)) {
      log.warn(`[CHAT SEDAM] No se transmitió el chat ${alias}: su id ${id} es de una unidad SEDAM real.`);
      return;
    }
    const cleanAlias = cleanMessageText(alias).slice(0, 40);
    if (chatAliasSent.get(id) !== cleanAlias) {
      sendFrame(identity, `ID_ALIAS,${id},${cleanAlias}`);
      chatAliasSent.set(id, cleanAlias);
    }
    const recipients = [...units.keys()].filter((key) => /^\d+$/.test(key) && key !== identity.id && key !== id);
    recipients.forEach((to) => sendFrame(identity, `MSGTXT,${id},${to},${text}`));
    log.log(`[CHAT SEDAM] ${cleanAlias} (id ${id}) → ${recipients.length} unidades SEDAM`);
  }

  /**
   * Autor en el chat de la operación de lo que manda una unidad SEDAM: un usuario de sistema
   * inactivo por unidad, con su alias como nombre (se actualiza si cambia el alias).
   */
  async function sedamChatAuthor(from) {
    const name = String(unitName(from)).trim().slice(0, 50) || String(from);
    const cached = sedamChatUsers.get(from);
    if (cached && cached.name === name) return cached.userId;
    // autor_nombre es nombre || ' ' || apellido: el alias completo va en nombre.
    const { rows } = await pool.query(
      `INSERT INTO usuario (rol, nombre, apellido, username, password_hash, activo)
       VALUES ('ADMIN', $1, '', $2, '!', FALSE)
       ON CONFLICT (username) DO UPDATE SET nombre = EXCLUDED.nombre, apellido = ''
       RETURNING id_usuario`,
      [name, `${SEDAM_CHAT_USERNAME_PREFIX}${from}`]
    );
    const userId = rows[0]?.id_usuario ?? null;
    if (userId) sedamChatUsers.set(from, { userId, name });
    return userId;
  }

  /** Lo que SEDAM manda al canal general (o en privado a nuestra serie) entra al chat General. */
  async function deliverToOperationChat(event) {
    const self = myId;
    const from = String(event.from);
    // Lo que mandamos nosotros (desde nuestro id o el de un operador o chat) ya está en el chat.
    if (!event.text || !self || from === String(self)) return;
    if ([...chatIds.values()].includes(from)) return;
    const general = event.to === "ALL";
    if (!general && String(event.to) !== String(self)) return;
    const contenido = general ? event.text : `🔒 Privado: ${event.text}`;
    try {
      const authorId = await sedamChatAuthor(from);
      if (!authorId) return;
      const { rows: chats } = await pool.query(
        `SELECT co.id_chat, co.id_operacion
           FROM chat_operacion co
           JOIN operacion o ON o.id_operacion = co.id_operacion
          WHERE co.activo = TRUE AND o.estado = 'ACTIVA'`
      );
      for (const chat of chats) {
        const { rows: participant } = await pool.query(
          `INSERT INTO participante_chat (id_chat, tipo, id_usuario) VALUES ($1, 'USUARIO', $2)
           ON CONFLICT (id_chat, id_usuario) DO UPDATE SET id_usuario = EXCLUDED.id_usuario
           RETURNING id_participante`,
          [chat.id_chat, authorId]
        );
        const { rows: inserted } = await pool.query(
          `INSERT INTO mensaje_chat (id_chat, id_participante, contenido, tipo_mensaje, destinatario_rol)
           VALUES ($1, $2, $3, 'NORMAL', 'GLOBAL') RETURNING id_mensaje`,
          [chat.id_chat, participant[0].id_participante, contenido]
        );
        const { rows: feed } = await pool.query("SELECT * FROM v_chat_feed WHERE id_mensaje = $1", [inserted[0].id_mensaje]);
        if (feed[0]) await emitChatMessage(io, chat.id_operacion, { ...feed[0], autor_rol: "ADMIN" });
      }
    } catch (err) {
      log.warn(`[CHAT SEDAM] No se pudo guardar en el chat un mensaje de ${from}: ${err.message}`);
    }
  }

  return {
    /** Transmisión a SEDAM por el Bridge TCP (identity() es null si no se puede transmitir). */
    sedam,
    /** Ubicación externa ya leída ({ provider, numeral, latitude, longitude, trackDate }). false si no sirve. */
    ingestLocation(msg, origin = "ext") {
      const event = parseLocation(currentSession(), msg);
      if (!event) {
        log.log(`[LOC:${origin}] Ubicación inválida, se descarta: ${JSON.stringify(msg).slice(0, 300)}`);
        return false;
      }
      publishLocation(event, origin);
      return true;
    },
    stop() {
      setSedamChatHandler(null);
      goneTimers.forEach(clearTimeout);
      clearInterval(saveTimer);
      clearInterval(externalTimer);
      saveState();
      // Igual que SEDAM Móvil al desconectarse un dispositivo.
      const identity = sedam.identity();
      if (identity) sendBridgeSEDAM(`${identity.session}[:]SESSION_OUT,${identity.id}`);
      clientsTCP.forEach((socket) => socket.end());
      server.close();
      consoleServer?.close();
    },
  };
}
