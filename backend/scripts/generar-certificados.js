/**
 * Genera la CA propia del sistema Operaciones y el certificado TLS del servidor.
 *
 *   node backend/scripts/generar-certificados.js [IP o nombre] [IP o nombre] ...
 *
 * - certs/ca.key + certs/ca.crt: CA del sistema. Se crea una sola vez y se reutiliza;
 *   si se cambia, hay que volver a compilar la app Android y reinstalar la CA en los equipos.
 *   ca.key NUNCA sale de este equipo ni se sube al repositorio.
 * - certs/servidor.key + certs/servidor.crt: certificado de la API, firmado por la CA. Incluye
 *   localhost, todas las IPv4 de este equipo y las IP/nombres pasados como argumento o en
 *   TLS_HOSTS (separados por coma). Vuelve a ejecutar el script si el servidor cambia de IP.
 * - certs/postgres.key + certs/postgres.crt: certificado de PostgreSQL en Docker (nombre "db").
 * - Copia ca.crt a res/raw/operaciones_ca.pem de la app Android y del reloj para que confíen
 *   en el servidor sin aceptar certificados de nadie más.
 *
 * Requiere openssl (viene con Git para Windows).
 */
import { execFileSync } from "node:child_process";
import fs from "node:fs";
import net from "node:net";
import os from "node:os";
import path from "node:path";
import { fileURLToPath } from "node:url";

const scriptDir = path.dirname(fileURLToPath(import.meta.url));
const repoRoot = path.resolve(scriptDir, "..", "..");
const certsDir = path.join(repoRoot, "certs");

const CA_KEY = path.join(certsDir, "ca.key");
const CA_CRT = path.join(certsDir, "ca.crt");
const SRV_KEY = path.join(certsDir, "servidor.key");
const SRV_CSR = path.join(certsDir, "servidor.csr");
const SRV_CRT = path.join(certsDir, "servidor.crt");
const SRV_EXT = path.join(certsDir, "servidor.ext");

const ANDROID_RAW_DIRS = [
  path.join(repoRoot, "app-movil", "src", "main", "res", "raw"),
  path.join(repoRoot, "smartwatch", "src", "main", "res", "raw"),
];

function findOpenssl() {
  const candidates = [
    process.env.OPENSSL,
    "openssl",
    "C:\\Program Files\\Git\\usr\\bin\\openssl.exe",
    "C:\\Program Files\\Git\\mingw64\\bin\\openssl.exe",
  ].filter(Boolean);
  for (const candidate of candidates) {
    try {
      execFileSync(candidate, ["version"], { stdio: "ignore" });
      return candidate;
    } catch {
      // Se prueba el siguiente.
    }
  }
  throw new Error("No se encontró openssl. Instala Git para Windows o define OPENSSL=<ruta>.");
}

const openssl = findOpenssl();
const run = (...args) => execFileSync(openssl, args, { stdio: ["ignore", "ignore", "inherit"] });

function localIpv4s() {
  return Object.values(os.networkInterfaces())
    .flat()
    .filter((it) => it && (it.family === "IPv4" || it.family === 4) && !it.address.startsWith("169.254."))
    .map((it) => it.address);
}

const extraHosts = [
  ...process.argv.slice(2),
  ...String(process.env.TLS_HOSTS || "").split(","),
].map((value) => value.trim()).filter(Boolean);

const hosts = [...new Set(["localhost", "127.0.0.1", ...localIpv4s(), ...extraHosts])];

fs.mkdirSync(certsDir, { recursive: true });

if (!fs.existsSync(CA_KEY) || !fs.existsSync(CA_CRT)) {
  console.log("Creando la CA del sistema (certs/ca.crt)...");
  run("genpkey", "-algorithm", "EC", "-pkeyopt", "ec_paramgen_curve:P-256", "-out", CA_KEY);
  run(
    "req", "-x509", "-new", "-key", CA_KEY, "-sha256", "-days", "3650",
    "-subj", "/O=Operaciones/CN=Operaciones CA",
    "-addext", "basicConstraints=critical,CA:TRUE,pathlen:0",
    "-addext", "keyUsage=critical,keyCertSign,cRLSign",
    "-out", CA_CRT
  );
} else {
  console.log("Usando la CA existente (certs/ca.crt).");
}

const altNames = hosts.map((host, index) =>
  net.isIP(host) ? `IP.${index + 1} = ${host}` : `DNS.${index + 1} = ${host}`
);
fs.writeFileSync(SRV_EXT, [
  "basicConstraints = critical, CA:FALSE",
  "keyUsage = critical, digitalSignature, keyEncipherment",
  "extendedKeyUsage = serverAuth",
  "subjectAltName = @alt_names",
  "",
  "[alt_names]",
  ...altNames,
  "",
].join("\n"));

run("genpkey", "-algorithm", "EC", "-pkeyopt", "ec_paramgen_curve:P-256", "-out", SRV_KEY);
run("req", "-new", "-key", SRV_KEY, "-subj", "/O=Operaciones/CN=Operaciones API", "-out", SRV_CSR);
// 825 días: el máximo que aceptan los navegadores para certificados de servidor.
run(
  "x509", "-req", "-in", SRV_CSR, "-CA", CA_CRT, "-CAkey", CA_KEY, "-CAcreateserial",
  "-days", "825", "-sha256", "-extfile", SRV_EXT, "-out", SRV_CRT
);
fs.rmSync(SRV_CSR, { force: true });
fs.rmSync(SRV_EXT, { force: true });

// Certificado de PostgreSQL (contenedor "db"): la API se conecta a la base solo por TLS y
// verifica que lo firmó la CA del sistema y que corresponde al nombre "db".
const DB_KEY = path.join(certsDir, "postgres.key");
const DB_CSR = path.join(certsDir, "postgres.csr");
const DB_CRT = path.join(certsDir, "postgres.crt");
const DB_EXT = path.join(certsDir, "postgres.ext");
fs.writeFileSync(DB_EXT, [
  "basicConstraints = critical, CA:FALSE",
  "keyUsage = critical, digitalSignature, keyEncipherment",
  "extendedKeyUsage = serverAuth",
  "subjectAltName = DNS:db, DNS:localhost, IP:127.0.0.1",
  "",
].join("\n"));
run("genpkey", "-algorithm", "EC", "-pkeyopt", "ec_paramgen_curve:P-256", "-out", DB_KEY);
run("req", "-new", "-key", DB_KEY, "-subj", "/O=Operaciones/CN=db", "-out", DB_CSR);
run(
  "x509", "-req", "-in", DB_CSR, "-CA", CA_CRT, "-CAkey", CA_KEY, "-CAcreateserial",
  "-days", "825", "-sha256", "-extfile", DB_EXT, "-out", DB_CRT
);
fs.rmSync(DB_CSR, { force: true });
fs.rmSync(DB_EXT, { force: true });

for (const dir of ANDROID_RAW_DIRS) {
  if (!fs.existsSync(path.dirname(dir))) continue;
  fs.mkdirSync(dir, { recursive: true });
  fs.copyFileSync(CA_CRT, path.join(dir, "operaciones_ca.pem"));
  console.log(`CA copiada a ${path.relative(repoRoot, path.join(dir, "operaciones_ca.pem"))}`);
}

console.log(`Certificado del servidor válido para: ${hosts.join(", ")}`);
console.log("Instala certs/ca.crt como entidad de certificación raíz de confianza en cada PC que abra la web.");
