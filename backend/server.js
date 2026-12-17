import fs from "fs";
import https from "https";
import os from "os";
import { app } from "./app.js";
import { initSocket } from "./sockets/index.js";
import { PORT, TLS_CERT_FILE, TLS_KEY_FILE } from "./config/env.js";
import { startOperacionAutoActivator } from "./services/operacionesScheduler.service.js";
import { ensureTrackingSchemas } from "./utils/trackingSchema.js";
import { startSedamBridge } from "./services/sedamBridge.service.js";
import { startSedamPublisher } from "./services/sedamPublisher.service.js";
import { startVirgulaAmqp } from "./services/virgulaAmqp.service.js";

const getLocalIp = () => {
  const interfaces = os.networkInterfaces();

  for (const networkInterface of Object.values(interfaces)) {
    const networkAddress = networkInterface?.find(
      ({ family, internal, address }) =>
        (family === "IPv4" || family === 4) &&
        !internal &&
        !address.startsWith("169.254.")
    );

    if (networkAddress) {
      return networkAddress.address;
    }
  }

  return "localhost";
};

// Sin certificado no se arranca: no se permite servir la API ni los sockets en texto plano.
function loadTlsOptions() {
  try {
    return {
      cert: fs.readFileSync(TLS_CERT_FILE),
      key: fs.readFileSync(TLS_KEY_FILE),
      minVersion: "TLSv1.2",
    };
  } catch (err) {
    console.error(
      `[TLS] No se pudo leer el certificado (${TLS_CERT_FILE}) o la llave (${TLS_KEY_FILE}): ${err.message}\n` +
      "[TLS] Generalos con: node backend/scripts/generar-certificados.js <IP-del-servidor> ..."
    );
    process.exit(1);
  }
}

const server = https.createServer(loadTlsOptions(), app);
const io = initSocket(server);

app.set("io", io);

function startServer() {
  server.listen(PORT, "0.0.0.0", () => {
    const localIp = getLocalIp();
    console.log(`API + WSS (TLS) en https://${localIp}:${PORT}`);
    startOperacionAutoActivator({ io });
    const sedamBridge = startSedamBridge({ io });
    startSedamPublisher({ sedam: sedamBridge?.sedam });
    // Posiciones reales de VIRGULA (RabbitMQ): entran al mapa como las ubicaciones externas del Bridge.
    startVirgulaAmqp({ bridge: sedamBridge });

    // El login, los catálogos y el menú no dependen del esquema de tracking.
    // Prepararlo después de escuchar evita bloquear todo el sistema al arrancar.
    ensureTrackingSchemas().catch((err) => {
      console.error("[DB SCHEMA] Error preparando tracking en segundo plano:", err);
    });
  });
}

startServer();
