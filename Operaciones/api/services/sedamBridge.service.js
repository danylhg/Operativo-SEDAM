import fs from "fs";
import net from "net";
import path from "path";
import { fileURLToPath } from "url";
import { pool } from "../db.js";
import { emitChatMessage } from "../sockets/index.js";
import { setSedamChatHandler } from "./sedamChat.service.js";
import { connectSedamSocket } from "./sedamSocket.service.js";

/**
 * Bridge SEDAM: recibe las tramas de texto del sistema de enlace de datos (SEDAM) por TCP
 * o por el socket de SEDAM Móvil, las interpreta y las reparte por Socket.IO a la app móvil y al dashboard.
 * Por el Bridge TCP esta API solo escucha. Por el socket de SEDAM Móvil transmite los waypoints y
 * blancos públicos (sedamPublisher) y lo que se escribe en el chat de la operación (sedamChat.service):
 * el chat General va al canal general de SEDAM y cada otro chat sale con su propio id (722–799).
 * Lo que SEDAM manda al canal general (o en privado a nuestra serie) entra al chat General.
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
 * Modos (variables de entorno, todos opcionales y combinables):
 *   SEDAM_BRIDGE_PORT  escucha en ese puerto: el cliente Bridge SEDAM se conecta a esta API (5908 en sedam movil).
 *   SEDAM_BRIDGE_HOST + SEDAM_BRIDGE_REMOTE_PORT  esta API se conecta a ese puerto y reintenta si se cae.
 *     No usarlo contra el 5908 de un servidor SEDAM Móvil: ese puerto espera al Bridge, nos registra
 *     como tal y deja de reenviar entre celulares lo que transmiten.
 *   SEDAM_SOCKET_URL + SEDAM_SOCKET_SERIAL  esta API entra al Socket.IO cifrado de SEDAM Móvil (puerto 3000)
 *     como un dispositivo más y recibe lo mismo que los celulares, sin depender de que el Bridge apunte aquí.
 *     El servidor la anuncia con SESSION_IN de esa serie: usar una serie propia, no la de un celular.
 *     SEDAM_SOCKET_CA  certificado del servidor (por defecto data/sedam_ca.pem);
 *     SEDAM_SOCKET_INSECURE=1 acepta cualquier certificado.
 *   SEDAM_BRIDGE_SESSION  si se define, solo se aceptan tramas de esa sesión.
 *   SEDAM_UNITS_FILE  catálogo id → { sidc, name } (por defecto data/sedam_units.json).
 *   SEDAM_STATE_FILE  último estado recibido (por defecto storage/sedam/estado.json; vacío = no guardar).
 *     SEDAM no repite los waypoints: sin este archivo, al reiniciar la API se perderían hasta que
 *     su dueño los vuelva a mandar.
 */

export const SEDAM_BRIDGE_EVENT = "sedam_bridge_event";
export const SEDAM_BRIDGE_SNAPSHOT = "sedam_bridge_snapshot";
export const SEDAM_BRIDGE_SUBSCRIBE = "sedam_bridge_subscribe";
export const SEDAM_BRIDGE_STATUS = "sedam_bridge_status";
// El operador borra de su mapa un blanco/waypoint de otro equipo: se ignora aunque lo sigan mandando.
export const SEDAM_BRIDGE_HIDE = "sedam_bridge_hide";

const MAX_TOKEN_BYTES = 64 * 1024;
const RECONNECT_MS = 10_000;
const CONNECT_TIMEOUT_MS = 5_000;
const SESSION_OUT_GRACE_MS = 10_000;
const PARTIAL_FLUSH_MS = 300;
const STATE_SAVE_MS = 10_000;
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
const MAX_SESSION_LENGTH = 80;
const API_DIR = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");

// Tipos de la red SEDAM (los que se interpretan y los que solo sirven para separar tramas pegadas).
const MESSAGE_TYPES = [
  "OWNPOS", "RADIOPOS", "TRACKPOS", "WAYPOINTPOS", "ID_ALIAS", "MSGTXT", "MSGGEOCHAT", "MSGPANIC",
  "SESSION_IN", "SESSION_OUT", "MSGAUDIO", "MSGIMAGE", "MSGMEDEVAC", "DRAWING", "OPGRID", "NAVROUTE",
];
const MESSAGE_TYPE_SET = new Set(MESSAGE_TYPES);
const TYPE_BOUNDARY = new RegExp(`(?=(?:${MESSAGE_TYPES.join("|")}),)`);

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
 * Lector de tramas por conexión. El Bridge manda una trama por línea ("SESION[:]MSG[:]MSG"), pero el
 * 5908 del servidor SEDAM Móvil reenvía las de los dispositivos pegadas y sin salto de línea
 * ("[:]SESION[:]OWNPOS,...[:]SESION[:]TRACKPOS,..."). Se corta en saltos de línea, en "[:]" y antes
 * de cada tipo conocido; lo que no es un mensaje se toma como la sesión de los que siguen.
 */
export function createFrameReader(onEvent) {
  let pending = "";
  let session = "";

  const handleToken = (raw) => {
    for (const piece of raw.split(TYPE_BOUNDARY)) {
      let token = piece.trim();
      // SEDAM manda algunas tramas sin el "[:]" inicial ("SESION[:]SESSION_OUT,id"): la sesión
      // queda pegada al final del mensaje anterior y se le quita.
      if (session && token.length > session.length && token.endsWith(session)) {
        token = token.slice(0, -session.length).trim();
      }
      if (!token) continue;
      if (MESSAGE_TYPE_SET.has(token.split(",")[0])) {
        const event = parseBridgeMessage(session, token);
        if (event) onEvent(event);
      } else if (token.length <= MAX_SESSION_LENGTH && !token.includes(",")) {
        session = token;
      }
    }
  };

  return {
    /** Procesa lo recibido; el último fragmento se guarda por si viene incompleto. */
    push(chunk) {
      const tokens = (pending + chunk).split(/\[:\]|\r\n|\r|\n/);
      pending = tokens.pop() ?? "";
      // Un fragmento enorme (audio o imagen en base64) no interesa: se descarta.
      if (Buffer.byteLength(pending) > MAX_TOKEN_BYTES) pending = "";
      tokens.forEach(handleToken);
      return pending.length > 0;
    },
    /** Procesa lo pendiente cuando ya no llega más (tramas sin terminador). */
    flush() {
      const token = pending;
      pending = "";
      handleToken(token);
    },
  };
}

/** Atajo para una línea completa. */
export function parseBridgeLine(line) {
  const events = [];
  const reader = createFrameReader((event) => events.push(event));
  reader.push(line);
  reader.flush();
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
  const remoteHost = (env.SEDAM_BRIDGE_HOST || "").trim();
  const remotePort = Number(env.SEDAM_BRIDGE_REMOTE_PORT) || listenPort;
  const onlySession = (env.SEDAM_BRIDGE_SESSION || "").trim();
  const socketUrl = (env.SEDAM_SOCKET_URL || "").trim().replace(/\/+$/, "");
  // Igual que la app y el sistema web: la serie se envía en mayúsculas.
  const socketSerial = (env.SEDAM_SOCKET_SERIAL || "").trim().toUpperCase();

  if (!listenPort && !remoteHost && !(socketUrl && socketSerial)) {
    log.log("[BRIDGE SEDAM] Deshabilitado (define SEDAM_BRIDGE_PORT, SEDAM_BRIDGE_HOST o SEDAM_SOCKET_URL + SEDAM_SOCKET_SERIAL).");
    return null;
  }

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
  if (stateFile) {
    try {
      const saved = JSON.parse(fs.readFileSync(stateFile, "utf8"));
      (saved.units || []).forEach((unit) => units.set(unit.id, unit));
      Object.entries(saved.aliases || {}).forEach(([id, alias]) => aliases.set(id, alias));
      (saved.messages || []).slice(-MAX_MESSAGES).forEach((msg) => messages.push(msg));
      (saved.hidden || []).forEach((id) => hidden.add(id));
      Object.entries(saved.chatIds || {}).forEach(([key, id]) => chatIds.set(key, String(id)));
      hidden.forEach((id) => units.delete(id));
      log.log(`[BRIDGE SEDAM] Estado anterior cargado: ${units.size} unidades/objetos, ${aliases.size} alias.`);
    } catch (err) {
      if (err.code !== "ENOENT") log.warn(`[BRIDGE SEDAM] No se pudo leer ${stateFile}: ${err.message}`);
    }
  }
  const saveState = () => {
    if (!stateFile || !stateDirty) return;
    stateDirty = false;
    const data = JSON.stringify({ units: [...units.values()], aliases: Object.fromEntries(aliases), messages, hidden: [...hidden], chatIds: Object.fromEntries(chatIds) });
    fs.mkdir(path.dirname(stateFile), { recursive: true }, () => {
      fs.writeFile(`${stateFile}.tmp`, data, (err) => {
        if (err) return log.warn(`[BRIDGE SEDAM] No se pudo guardar el estado: ${err.message}`);
        fs.rename(`${stateFile}.tmp`, stateFile, () => {});
      });
    });
  };
  const saveTimer = stateFile ? setInterval(saveState, STATE_SAVE_MS) : null;

  // Estado de las conexiones, para que el dashboard muestre por qué no llegan unidades.
  const status = {
    remote: remoteHost ? { target: `${remoteHost}:${remotePort}`, connected: false, error: null } : null,
    socket: socketUrl && socketSerial ? { target: socketUrl, serial: socketSerial, connected: false, online: false, error: null } : null,
    listenPort: listenPort || null,
    bridgeClients: 0,
    lastFrameAt: null,
  };
  const emitStatus = () => io.emit(SEDAM_BRIDGE_STATUS, status);

  const forget = (id) => {
    clearTimeout(goneTimers.get(id));
    goneTimers.delete(id);
    units.delete(id);
    stateDirty = true;
  };

  const publish = (event) => {
    if (onlySession && event.session !== onlySession) return;
    // Con el Bridge conectado, SEDAM nos regresa nuestros propios waypoints y blancos: ya están en el mapa.
    if (event.owner && event.owner === sedamSocket?.identity()?.id) return;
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

  const attach = (socket, label) => {
    socket.setEncoding("utf8");
    const reader = createFrameReader(publish);
    let flushTimer = null;
    socket.on("data", (chunk) => {
      capture(`tcp:${label}`, chunk);
      clearTimeout(flushTimer);
      try {
        if (reader.push(chunk)) flushTimer = setTimeout(() => reader.flush(), PARTIAL_FLUSH_MS);
      } catch (err) {
        log.error("[BRIDGE SEDAM] Trama inválida:", err.message);
      }
    });
    socket.on("close", () => {
      clearTimeout(flushTimer);
      // Un intento que nunca conectó no tiene dirección remota: no se anuncia en cada reintento.
      if (socket.remoteAddress) log.log(`[BRIDGE SEDAM] ${label} desconectado`);
    });
  };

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

  let server = null;
  if (listenPort) {
    server = net.createServer((socket) => {
      log.log(`[BRIDGE SEDAM] Cliente conectado desde ${socket.remoteAddress}`);
      status.bridgeClients += 1;
      emitStatus();
      socket.on("error", (err) => log.error(`[BRIDGE SEDAM] ${socket.remoteAddress}: ${err.message}`));
      socket.on("close", () => {
        status.bridgeClients = Math.max(0, status.bridgeClients - 1);
        emitStatus();
      });
      attach(socket, socket.remoteAddress);
    });
    server.on("error", (err) => log.error("[BRIDGE SEDAM] Error del servidor TCP:", err.message));
    server.listen(listenPort, "0.0.0.0", () => log.log(`[BRIDGE SEDAM] Escuchando en *:${listenPort}`));
  }

  let stopped = false;
  let outbound = null;
  let lastError = "";
  const connectOut = () => {
    if (stopped) return;
    const target = `${remoteHost}:${remotePort}`;
    // Sin respuesta en este tiempo se aborta: si no, Windows deja el intento colgado ~20 s.
    outbound = net.connect({ host: remoteHost, port: remotePort, timeout: CONNECT_TIMEOUT_MS }, () => {
      outbound.setTimeout(0);
      lastError = "";
      status.remote = { target, connected: true, error: null };
      emitStatus();
      log.log(`[BRIDGE SEDAM] Conectado a ${target}`);
    });
    outbound.on("timeout", () => outbound.destroy(new Error("sin respuesta (host apagado, IP equivocada o puerto bloqueado)")));
    // Fuera de la red SEDAM el host no responde: se avisa una vez y se sigue reintentando en silencio.
    outbound.on("error", (err) => {
      if (err.message !== lastError) log.warn(`[BRIDGE SEDAM] Sin conexión con ${target} (${err.message}); reintentando cada ${RECONNECT_MS / 1000}s`);
      lastError = err.message;
      status.remote = { target, connected: false, error: err.message };
      emitStatus();
    });
    attach(outbound, target);
    outbound.on("close", () => {
      if (status.remote?.connected) {
        status.remote = { target, connected: false, error: "conexión cerrada por SEDAM" };
        emitStatus();
      }
      if (!stopped) setTimeout(connectOut, RECONNECT_MS);
    });
  };
  if (remoteHost) connectOut();

  let sedamSocket = null;
  if (status.socket) {
    const reader = createFrameReader(publish);
    let lastError = "";
    log.log(`[SOCKET SEDAM] Conectando a ${socketUrl} con la serie ${socketSerial}`);
    sedamSocket = connectSedamSocket({
      url: socketUrl,
      serial: socketSerial,
      caFile: path.resolve(API_DIR, env.SEDAM_SOCKET_CA || "data/sedam_ca.pem"),
      insecure: env.SEDAM_SOCKET_INSECURE === "1",
      log,
      onText: (text) => {
        capture("socket", text);
        reader.push(text);
        reader.flush();
      },
      // Nuestro id en SEDAM: los clientes lo usan para distinguir los mensajes propios y los privados.
      onIdentity: ({ id }) => {
        // Conexión nueva: los alias de los chats se vuelven a anunciar con el siguiente mensaje.
        chatAliasSent.clear();
        status.socket = { ...status.socket, id };
        emitStatus();
      },
      // Historial del servidor (general + privados con nosotros): se agrega lo que falte, en orden.
      onHistory: (history) => {
        const session = sedamSocket?.identity()?.session || "";
        let added = 0;
        history.forEach((raw) => {
          const to = unitId(raw?.to);
          const msg = {
            type: "message",
            session,
            // El historial trae los ids como "727.0".
            from: unitId(raw?.from),
            to: !to || to === "0" ? "ALL" : to,
            text: String(raw?.text ?? "").trim(),
            ts: Number(raw?.ts) || Date.now(),
          };
          if (!msg.from || !msg.text || messages.some((known) => sameMessage(known, msg))) return;
          messages.push(msg);
          added += 1;
        });
        if (!added) return;
        messages.sort((a, b) => a.ts - b.ts);
        messages.splice(0, Math.max(0, messages.length - MAX_MESSAGES));
        stateDirty = true;
        io.emit(SEDAM_BRIDGE_EVENT, { type: "messages", messages });
      },
      onStatus: ({ connected, online, error }) => {
        // Fuera de la red SEDAM falla cada reintento: se avisa una vez por cada error distinto.
        if (error && error !== lastError) {
          log.warn(`[SOCKET SEDAM] ${socketUrl}: ${error}`);
          capture("estado", error);
        }
        if (online && !status.socket.online) capture("estado", "en línea");
        if (online && !status.socket.online) log.log(`[SOCKET SEDAM] Cifrado listo con ${socketUrl}`);
        lastError = error || "";
        status.socket = { ...status.socket, connected, online, error };
        emitStatus();
      },
    });
    setSedamChatHandler(forwardChat);
  }

  // ── Chat de la operación ↔ chat SEDAM ──────────────────────────────────────

  // id SEDAM de un chat → alias ya anunciado en esta conexión
  const chatAliasSent = new Map();
  const sedamChatUsers = new Map(); // id SEDAM → { userId, name }

  function unitName(id) {
    if (id === "HQ") return "Puesto de Mando";
    return aliases.get(id) || catalog[id]?.name || units.get(id)?.name || id;
  }

  /** Id SEDAM de un chat y el alias con el que se ve en SEDAM. */
  function sedamChatIdFor(channel) {
    const base = CHAT_BASE_IDS[channel.type];
    if (!channel.key) return { id: base.id, alias: base.label };
    const key = `${channel.type}:${channel.key}`;
    let id = chatIds.get(key);
    if (!id) {
      const used = new Set([...chatIds.values(), ...units.keys(), String(sedamSocket?.identity()?.id ?? "")]);
      for (let n = FIRST_CONVERSATION_ID; n <= LAST_CONVERSATION_ID && !id; n += 1) {
        if (!used.has(String(n))) id = String(n);
      }
      // Sin ids libres la conversación sale con el id de su tipo.
      if (!id) return { id: base.id, alias: base.label };
      chatIds.set(key, id);
      stateDirty = true;
    }
    return { id, alias: `${base.label} ${channel.label || channel.key}` };
  }

  /**
   * Mensaje nuevo del chat de la operación. El General sale al canal general de SEDAM desde nuestra
   * serie; cualquier otro chat sale como privado desde su propio id a cada unidad SEDAM de la sesión,
   * que lo ve como una conversación aparte con ese alias. Va firmado con el nombre del operador.
   */
  function forwardChat(message) {
    const identity = sedamSocket?.identity();
    if (!identity) {
      log.warn(`[CHAT SEDAM] Sin conexión con SEDAM: el mensaje ${message.id_mensaje} no se transmitió.`);
      return;
    }
    const content = String(message.contenido || "").trim() ||
      (message.attachment_kind ? "📎 Archivo adjunto (ver en Operaciones)" : "");
    if (!content) return;
    const author = cleanMessageText(shortName(message.autor_nombre)).slice(0, 40);
    const channel = chatChannelOf(message);

    if (!channel) {
      // En el General el nombre del operador va como alias de nuestra serie: SEDAM muestra
      // "Daniela Hernandez" como remitente en lugar del id, y el texto sale limpio.
      const text = cleanMessageText(content);
      // Se anuncia antes de cada mensaje (es una trama corta): así lo ven también los celulares que
      // se conectaron después. Va también como "727.0" porque SEDAM Móvil recibe así los remitentes
      // del historial y con "727" no encuentra el alias.
      if (author) {
        sedamSocket.send("ID_ALIAS", `ID_ALIAS,${identity.id},${author}`);
        if (/^\d+$/.test(identity.id)) sedamSocket.send("ID_ALIAS", `ID_ALIAS,${identity.id}.0,${author}`);
      }
      sedamSocket.send("MSGTXT", `MSGTXT,${identity.id},ALL,${text}`);
      // Queda en la lista de mensajes SEDAM (y evita repetirlo si SEDAM lo regresa por el Bridge).
      publish({ type: "message", session: identity.session, from: identity.id, to: "ALL", text, ts: Date.now() });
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
      sedamSocket.send("ID_ALIAS", `ID_ALIAS,${id},${cleanAlias}`);
      chatAliasSent.set(id, cleanAlias);
    }
    const recipients = [...units.keys()].filter((key) => /^\d+$/.test(key) && key !== identity.id && key !== id);
    recipients.forEach((to) => sedamSocket.send("MSGTXT", `MSGTXT,${id},${to},${text}`));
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
    const self = sedamSocket?.identity()?.id ?? status.socket?.id;
    const from = String(event.from);
    // Lo que mandamos nosotros ya está en el chat.
    if (!event.text || !self || from === String(self)) return;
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
    /** Socket de SEDAM Móvil para transmitir (null si no está configurado). */
    sedam: sedamSocket,
    stop() {
      stopped = true;
      setSedamChatHandler(null);
      goneTimers.forEach(clearTimeout);
      clearInterval(saveTimer);
      saveState();
      server?.close();
      outbound?.destroy();
      sedamSocket?.stop();
    },
  };
}
