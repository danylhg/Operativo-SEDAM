/**
 * Revisa el RabbitMQ de VIRGULA sin consumir nada (para saber qué cola/exchange configurar).
 *
 *   node scripts/virgula-ver.js                 # lista colas y exchanges (API de administración)
 *   node scripts/virgula-ver.js <cola> [n]      # muestra hasta n mensajes (5) y los regresa a la cola
 *   node scripts/virgula-ver.js <cola> [n] --escuchar [s]   # para colas que otro sistema vacía al
 *                                               # instante: escucha s segundos (60) y regresa cada mensaje
 *
 * Toma VIRGULA_AMQP_URL de backend/.env (o del entorno). La API de administración se busca en el mismo
 * host, puerto VIRGULA_AMQP_ADMIN_PORT (15672).
 */
import { config } from "dotenv";
import { dirname, resolve } from "node:path";
import { fileURLToPath } from "node:url";
import amqp from "amqplib";

config({ path: resolve(dirname(fileURLToPath(import.meta.url)), "..", ".env") });

const url = (process.env.VIRGULA_AMQP_URL || "").trim();
if (!url) {
  console.error("Define VIRGULA_AMQP_URL en backend/.env (amqp://usuario:clave@host:5672/).");
  process.exit(1);
}
const [queue, maybeCount] = process.argv.slice(2);
const count = /^\d+$/.test(maybeCount ?? "") ? maybeCount : "5";

// Sin permiso (403) RabbitMQ cierra el canal: se muestra el motivo en una línea y se termina.
function failQuietly(err) {
  console.error(`Error: ${err.message}`);
  process.exit(1);
}

async function listViaAdmin() {
  const parsed = new URL(url);
  const port = process.env.VIRGULA_AMQP_ADMIN_PORT || 15672;
  const base = `http://${parsed.hostname}:${port}/api`;
  const auth = "Basic " + Buffer.from(`${decodeURIComponent(parsed.username)}:${decodeURIComponent(parsed.password)}`).toString("base64");
  const get = async (path) => {
    const res = await fetch(`${base}${path}`, { headers: { Authorization: auth } });
    if (!res.ok) throw new Error(`${path}: HTTP ${res.status}`);
    return res.json();
  };
  const queues = await get("/queues");
  console.log("COLAS (vhost | nombre | mensajes | consumidores)");
  queues.forEach((q) => console.log(`  ${q.vhost} | ${q.name} | ${q.messages ?? 0} | ${q.consumers ?? 0}`));
  const exchanges = await get("/exchanges");
  console.log("\nEXCHANGES (vhost | nombre | tipo)");
  exchanges.filter((e) => e.name && !e.name.startsWith("amq.")).forEach((e) => console.log(`  ${e.vhost} | ${e.name} | ${e.type}`));
  const bindings = await get("/bindings");
  console.log("\nENLACES (exchange -> cola [clave])");
  bindings.filter((b) => b.source).forEach((b) => console.log(`  ${b.source} -> ${b.destination} [${b.routing_key}]`));
}

/**
 * Para colas que otro sistema vacía al instante (Ready siempre en 0): nos suscribimos un momento
 * junto al otro consumidor, mostramos lo que nos toque y lo regresamos a la cola al instante
 * (nack con requeue), así que el otro sistema lo recibe igual, solo milisegundos después.
 */
async function sniff(seconds) {
  const connection = await amqp.connect(url);
  connection.on("error", failQuietly);
  const channel = await connection.createChannel();
  channel.on("error", failQuietly);
  await channel.prefetch(1);
  const info = await channel.checkQueue(queue);
  console.log(`Cola "${queue}": ${info.consumerCount} consumidores. Escuchando hasta ${seconds} s o ${count} mensajes...\n`);
  const seen = new Set();
  await new Promise((resolve) => {
    const timer = setTimeout(resolve, seconds * 1000);
    channel.consume(queue, (msg) => {
      if (!msg) return resolve();
      const key = msg.properties.messageId || msg.content.toString("base64");
      if (!seen.has(key)) {
        seen.add(key);
        console.log(`--- Mensaje ${seen.size} (exchange "${msg.fields.exchange}", clave "${msg.fields.routingKey}")`);
        console.log("properties:", JSON.stringify(msg.properties));
        console.log(msg.content.toString("utf8"), "\n");
      }
      channel.nack(msg, false, true);
      if (seen.size >= Number(count)) {
        clearTimeout(timer);
        resolve();
      }
    });
  });
  await channel.close();
  await connection.close();
  if (!seen.size) console.log("No llegó ningún mensaje en ese tiempo.");
}

async function peek() {
  const connection = await amqp.connect(url);
  connection.on("error", failQuietly);
  const channel = await connection.createChannel();
  channel.on("error", failQuietly);
  const info = await channel.checkQueue(queue);
  console.log(`Cola "${queue}": ${info.messageCount} mensajes, ${info.consumerCount} consumidores.\n`);
  const taken = [];
  for (let i = 0; i < Number(count); i++) {
    const msg = await channel.get(queue, { noAck: false });
    if (!msg) break;
    taken.push(msg);
    console.log(`--- Mensaje ${i + 1} (exchange "${msg.fields.exchange}", clave "${msg.fields.routingKey}")`);
    console.log("properties:", JSON.stringify(msg.properties));
    console.log(msg.content.toString("utf8"), "\n");
  }
  // Todos regresan a la cola: no se consume nada.
  taken.forEach((msg) => channel.nack(msg, false, true));
  await channel.close();
  await connection.close();
}

try {
  const waitIndex = process.argv.indexOf("--escuchar");
  if (queue && waitIndex > -1) await sniff(Number(process.argv[waitIndex + 1]) || 60);
  else if (queue) await peek();
  else await listViaAdmin();
} catch (err) {
  console.error(`Error: ${err.message}`);
  process.exit(1);
}
