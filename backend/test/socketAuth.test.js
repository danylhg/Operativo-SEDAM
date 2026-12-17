import { test } from "node:test";
import assert from "node:assert/strict";
import jwt from "jsonwebtoken";
import { createFakePool, mockDb, mockEnv } from "./helpers.js";

const SECRET = "secreto-de-prueba";
let cuenta = { rol: "CELL", nombre: "Ana", apellido: "Ruiz", activo: true };
let asignado = false;
mockEnv({ JWT_SECRET: SECRET });
mockDb(createFakePool((sql) => {
  if (/FROM (personal|usuario)/.test(sql)) return { rows: cuenta ? [cuenta] : [] };
  if (/FROM asignacion_operacion_personal/.test(sql)) return { rows: asignado ? [{}] : [] };
  return { rows: [{}] };
}));
const { authenticateSocket, operationGate, readOperationId } = await import("../sockets/auth.js");

async function connect(token) {
  const socket = { handshake: { auth: { token } }, conn: { close() {} } };
  let error;
  await authenticateSocket(socket, (err) => { error = err ?? null; });
  return { socket, error };
}
const firmar = (claims) => jwt.sign(claims, SECRET);

test("el socket sin token, o firmado con otra clave, se rechaza", async () => {
  assert.equal((await connect(undefined)).error.message, "NO_AUTORIZADO");
  const ajeno = jwt.sign({ sub: 1, tabla: "usuario", rol: "ADMIN" }, "otra-clave");
  assert.equal((await connect(ajeno)).error.message, "NO_AUTORIZADO");
});

test("el rol sale de la base y no del token; cuenta inactiva se rechaza", async () => {
  const { socket, error } = await connect(firmar({ sub: 7, tabla: "personal", rol: "ADMIN" }));
  assert.equal(error, null);
  assert.deepEqual([socket.user.rol, socket.user.id_personal, socket.user.id_usuario], ["CELL", 7, null]);
  cuenta = { ...cuenta, activo: false };
  assert.equal((await connect(firmar({ sub: 7, tabla: "personal" }))).error.message, "NO_AUTORIZADO");
  cuenta = { ...cuenta, activo: true };
});

test("CELL solo entra a su operación y los eventos siguientes esperan la autorización", async () => {
  const emitted = [];
  const socket = { user: { rol: "CELL", id_personal: 7 }, emit: (e) => emitted.push(e), conn: { close() {} } };
  const orden = [];
  const enviar = (gate, evento, payload) => gate([evento, payload], () => orden.push(evento));

  asignado = false;
  await enviar(operationGate(socket), "join_operacion", { id_operacion: 3 });
  assert.deepEqual(orden, []);
  assert.deepEqual(emitted, ["operacion_rechazada"]);

  asignado = true;
  const gate = operationGate(socket);
  await Promise.all([enviar(gate, "join_operacion", { id_operacion: 3 }), enviar(gate, "stream_join", {})]);
  assert.deepEqual(orden, ["join_operacion", "stream_join"]);
});

test("readOperationId acepta número o { id_operacion } y descarta lo demás", () => {
  assert.equal(readOperationId(5), 5);
  assert.equal(readOperationId({ id_operacion: "5" }), 5);
  assert.equal(readOperationId(null), null);
  assert.equal(readOperationId({}), null);
});
