// Manda tramas a mano al servidor intermedio por el Bridge SEDAM de la API (como escribir en
// escucha_upstream.py). Corre DENTRO del contenedor; desde Windows se usa enviar_trama.py.
//   node scripts/consola-bridge.js                 → interactivo: una trama por línea, "salir" termina
//   node scripts/consola-bridge.js "<trama>"       → manda solo esa trama
import net from "net";
import readline from "readline";

const PORT = Number(process.env.SEDAM_BRIDGE_CONSOLE_PORT ?? 5911);
const ahora = () => new Date().toLocaleTimeString("es-MX", { hour12: false, timeZone: process.env.TZ_LOCAL || "America/Mexico_City" });

const socket = net.connect(PORT, "127.0.0.1");
const pendientes = [];
let unaSola = process.argv.slice(2).join(" ").trim();

socket.on("error", (err) => {
  console.log(`No se pudo hablar con el Bridge de la API (${err.message}). ¿Está levantada la API?`);
  process.exit(1);
});

let buffer = "";
socket.on("data", (chunk) => {
  buffer += chunk.toString("utf8");
  const lineas = buffer.split("\n");
  buffer = lineas.pop() ?? "";
  for (const respuesta of lineas) {
    const trama = pendientes.shift();
    if (respuesta.startsWith("OK")) {
      console.log(`[${ahora()}] 📤 Enviado hacia abajo: ${trama}`);
    } else {
      console.log("   (no hay servidor intermedio conectado, no se envió)");
    }
    if (unaSola) socket.end(() => process.exit(0));
  }
});

const enviar = (trama) => {
  pendientes.push(trama);
  socket.write(`${trama}\n`);
};

socket.on("connect", () => {
  if (unaSola) {
    enviar(unaSola);
    return;
  }
  console.log(`[${ahora()}] Conectada al Bridge de la API.`);
  console.log('Escriba una trama y Enter para mandarla hacia abajo, o "salir".\n');
  const rl = readline.createInterface({ input: process.stdin });
  rl.on("line", (linea) => {
    const trama = linea.trim();
    if (trama.toLowerCase() === "salir") {
      rl.close();
      return;
    }
    if (trama) enviar(trama);
  });
  rl.on("close", () => setTimeout(() => socket.end(() => process.exit(0)), 300));
});
