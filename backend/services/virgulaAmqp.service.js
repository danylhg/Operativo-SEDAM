import amqp from "amqplib";

/**
 * Posiciones reales de VIRGULA desde su RabbitMQ (reemplaza al simulador simular.ps1).
 *
 * Cada mensaje de la cola se convierte en una ubicación externa y entra al mapa por el mismo camino
 * que el JSON que llega al puerto del Bridge (sedamBridge.ingestLocation): misma unidad "R<numeral>",
 * mismo retiro si deja de reportar SEDAM_EXTERNAL_TIMEOUT_S segundos.
 *
 * Variables de entorno:
 *   VIRGULA_AMQP_URL       amqp://usuario:clave@host:5672/vhost   (vacío = deshabilitado)
 *   VIRGULA_AMQP_EXCHANGE  si se define, se crea una cola propia (temporal) enlazada a ese exchange:
 *                          se recibe copia de todo sin quitarle mensajes a nadie. Recomendado.
 *   VIRGULA_AMQP_ROUTING_KEY  clave de enlace con el exchange (por defecto "#", todo).
 *   VIRGULA_AMQP_QUEUE     si no hay exchange, se consumen estas colas existentes (separadas por coma,
 *                          p. ej. "virgula.gps,lora.gps"; LoRa llega como proveedor LORA). OJO: los mensajes se
 *                          confirman (ack) y salen de la cola; si otro sistema la lee, se los quitamos.
 *   VIRGULA_PROVIDER       proveedor por defecto si el mensaje no trae "provider" (VIRGULA).
 *
 * En el RabbitMQ de VIRGULA el usuario "siccam" no puede crear colas (sin permiso configure), así que
 * se usa la cola virgula.gps (enlazada al fanout virgula.telemetry, sin otros consumidores).
 * Cada unidad se queda en el mapa con su última posición conocida (también tras reiniciar la API).
 */

const RECONNECT_MS = 5_000;
const PREFETCH = 50;

const first = (obj, keys) => {
  for (const key of keys) {
    if (obj[key] !== undefined && obj[key] !== null && obj[key] !== "") return obj[key];
  }
  return undefined;
};

/**
 * Normaliza un mensaje al esquema VIRGULA { provider, numeral, latitude, longitude, trackDate }.
 * Acepta también nombres en español (latitud/longitud, numero, fecha) y los anidados en
 * "data"/"payload"/"position". Un mensaje con una lista devuelve varias ubicaciones.
 */
export function normalizeVirgulaPayload(payload, defaultProvider = "VIRGULA") {
  if (Array.isArray(payload)) return payload.flatMap((item) => normalizeVirgulaPayload(item, defaultProvider));
  if (!payload || typeof payload !== "object") return [];
  for (const wrapper of ["data", "payload", "position", "posicion", "positions", "posiciones"]) {
    const inner = payload[wrapper];
    if (inner && typeof inner === "object") {
      const found = normalizeVirgulaPayload(Array.isArray(inner) ? inner : { ...payload, ...inner, [wrapper]: undefined }, defaultProvider);
      if (found.length) return found;
    }
  }
  const numeral = first(payload, ["numeral", "numero", "device_name", "deviceId", "device_id", "id", "unidad", "name", "nombre"]);
  const latitude = first(payload, ["latitude", "latitud", "lat"]);
  const longitude = first(payload, ["longitude", "longitud", "lon", "lng"]);
  if (numeral === undefined || latitude === undefined || longitude === undefined) return [];
  // Los nodos LoRa (cola lora.gps) mandan { tipo_conectividad: "lora", device_name, latitud, longitud, ts }.
  const lora = String(payload.tipo_conectividad || "").toLowerCase() === "lora";
  return [{
    provider: first(payload, ["provider", "proveedor"]) ?? (lora ? "LORA" : defaultProvider),
    numeral: String(numeral),
    latitude,
    longitude,
    trackDate: first(payload, ["trackDate", "fecha", "timestamp", "ts", "date"]),
    course: first(payload, ["course", "rumbo", "heading"]),
    speed: first(payload, ["speed", "velocidad"]),
  }];
}

/** Quita usuario y clave de la URL para los logs. */
const safeUrl = (url) => {
  try {
    const parsed = new URL(url);
    parsed.username = parsed.username ? "***" : "";
    parsed.password = "";
    return parsed.toString();
  } catch {
    return "(URL inválida)";
  }
};

export function startVirgulaAmqp({ bridge, env = process.env, log = console }) {
  const url = (env.VIRGULA_AMQP_URL || "").trim();
  if (!url) {
    log.log("[VIRGULA] Deshabilitado (define VIRGULA_AMQP_URL).");
    return null;
  }
  if (!bridge?.ingestLocation) {
    log.warn("[VIRGULA] Sin Bridge SEDAM (SEDAM_BRIDGE_PORT): no hay dónde publicar las posiciones.");
    return null;
  }
  const exchange = (env.VIRGULA_AMQP_EXCHANGE || "").trim();
  const routingKey = (env.VIRGULA_AMQP_ROUTING_KEY || "#").trim();
  // Una o varias colas separadas por coma (p. ej. "virgula.gps,lora.gps").
  const queues = (env.VIRGULA_AMQP_QUEUE || "").split(",").map((name) => name.trim()).filter(Boolean);
  const defaultProvider = (env.VIRGULA_PROVIDER || "VIRGULA").trim();
  if (!exchange && !queues.length) {
    log.warn("[VIRGULA] Define VIRGULA_AMQP_EXCHANGE (recomendado) o VIRGULA_AMQP_QUEUE.");
    return null;
  }

  let connection = null;
  let stopped = false;
  let retryTimer = null;

  const scheduleReconnect = () => {
    if (stopped || retryTimer) return;
    retryTimer = setTimeout(() => {
      retryTimer = null;
      connect();
    }, RECONNECT_MS);
  };

  function handleMessage(channel, msg, queue = exchange) {
    if (!msg) return; // el servidor canceló el consumidor
    const text = msg.content.toString("utf8");
    let payload;
    try {
      payload = JSON.parse(text);
    } catch {
      payload = null;
    }
    const locations = payload ? normalizeVirgulaPayload(payload, defaultProvider) : [];
    if (!locations.length) {
      log.log(`[VIRGULA] Mensaje no reconocido (${msg.fields.routingKey || queue}): ${text.slice(0, 300)}`);
    }
    // También las acumuladas en la cola: quedan como última posición conocida de cada unidad.
    locations.forEach((location) => bridge.ingestLocation(location, "amqp"));
    // Se confirma siempre: un mensaje que no se entiende no se va a entender al reintentarlo.
    channel.ack(msg);
  }

  async function connect() {
    if (stopped) return;
    try {
      connection = await amqp.connect(url, { heartbeat: 30 });
      connection.on("error", (err) => log.warn(`[VIRGULA] Error de conexión: ${err.message}`));
      connection.on("close", () => {
        connection = null;
        if (!stopped) {
          log.warn(`[VIRGULA] Conexión cerrada; reintento en ${RECONNECT_MS / 1000} s.`);
          scheduleReconnect();
        }
      });
      const openChannel = async () => {
        const channel = await connection.createChannel();
        channel.on("error", (err) => log.warn(`[VIRGULA] Error del canal: ${err.message}`));
        await channel.prefetch(PREFETCH);
        return channel;
      };

      if (exchange) {
        const channel = await openChannel();
        await channel.checkExchange(exchange);
        // Cola propia, temporal y exclusiva: recibe una copia de lo que pasa por el exchange.
        const { queue: own } = await channel.assertQueue("", { exclusive: true, autoDelete: true });
        await channel.bindQueue(own, exchange, routingKey);
        await channel.consume(own, (msg) => handleMessage(channel, msg));
        log.log(`[VIRGULA] Conectado a ${safeUrl(url)}, leyendo exchange "${exchange}" (${routingKey}).`);
      } else {
        // Un canal por cola: si una no existe o no hay permiso, RabbitMQ cierra solo ese canal.
        const reading = [];
        for (const name of queues) {
          try {
            const channel = await openChannel();
            await channel.checkQueue(name);
            await channel.consume(name, (msg) => handleMessage(channel, msg, name));
            reading.push(`"${name}"`);
          } catch (err) {
            log.warn(`[VIRGULA] No se puede leer la cola "${name}": ${err.message}`);
          }
        }
        if (!reading.length) throw new Error("ninguna cola disponible");
        log.log(`[VIRGULA] Conectado a ${safeUrl(url)}, leyendo ${reading.length > 1 ? "colas" : "cola"} ${reading.join(", ")}.`);
      }
    } catch (err) {
      log.warn(`[VIRGULA] No se pudo conectar a ${safeUrl(url)}: ${err.message}. Reintento en ${RECONNECT_MS / 1000} s.`);
      const failed = connection;
      connection = null;
      failed?.close().catch(() => {});
      scheduleReconnect();
    }
  }

  connect();

  return {
    stop() {
      stopped = true;
      clearTimeout(retryTimer);
      connection?.close().catch(() => {});
    },
  };
}
