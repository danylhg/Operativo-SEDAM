import { test } from "node:test";
import assert from "node:assert/strict";
import { mockDb } from "./helpers.js";

mockDb();
const { normalizeGridPayload } = await import("../utils/grid.js");
const { getActorFromRequest } = await import("../utils/timeline.js");
const { sendDbError } = await import("../utils/dbErrors.js");
const presence = await import("../services/asignacionPresence.service.js");

test("normalizeGridPayload: valores por omisión y nombres recortados", () => {
  const r = normalizeGridPayload({ size: "2X2", names: ["  Norte ", "x".repeat(100)] });
  assert.equal(r.ok, true);
  assert.equal(r.size, "2x2");
  assert.deepEqual(r.nombres, ["Norte", "x".repeat(80), "", ""]);
  assert.equal(normalizeGridPayload().size, "3x3");
});

test("normalizeGridPayload rechaza tamaños inválidos o mayores a 100", () => {
  assert.equal(normalizeGridPayload({ size: "0x3" }).ok, false);
  assert.equal(normalizeGridPayload({ size: "3por3" }).ok, false);
  assert.equal(normalizeGridPayload({ size: "11x10" }).ok, false);
  assert.equal(normalizeGridPayload({ size: "10x10" }).ok, true);
});

test("normalizeGridPayload tolera body null", () => {
  assert.equal(normalizeGridPayload(null).size, "3x3");
});

test("getActorFromRequest distingue personal y usuario", () => {
  assert.deepEqual(getActorFromRequest({ user: { id: 5, tabla: "personal" } }),
    { actor_tipo: "PERSONAL", id_usuario: null, id_personal: 5 });
  assert.deepEqual(getActorFromRequest({ user: { id: 3, tabla: "usuario" } }),
    { actor_tipo: "USUARIO", id_usuario: 3, id_personal: null });
  assert.deepEqual(getActorFromRequest({}), { actor_tipo: "USUARIO", id_usuario: null, id_personal: null });
});

function fakeRes() {
  return { status(c) { this.statusCode = c; return this; }, json(b) { this.body = b; return this; } };
}

test("sendDbError traduce códigos PostgreSQL conocidos", () => {
  const fk = sendDbError(fakeRes(), { code: "23503", message: "fk" });
  assert.equal(fk.statusCode, 409);
  const dup = sendDbError(fakeRes(), { code: "23505", detail: "Key (x)=(1)" });
  assert.equal(dup.statusCode, 422);
  assert.equal(dup.body.detalle, "Key (x)=(1)");
});

test("sendDbError responde 500 genérico con errores desconocidos", (t) => {
  t.mock.method(console, "error", () => {});
  const r = sendDbError(fakeRes(), { code: "XX000", message: "boom" }, "Fallo");
  assert.equal(r.statusCode, 500);
  assert.equal(r.body.mensaje, "Fallo");
});

test("asignacionPresence marca, expira y libera", (t) => {
  t.mock.timers.enable({ apis: ["Date"], now: 1_000_000 });
  assert.equal(presence.markOperacionEnAsignacion("abc"), false);
  assert.equal(presence.markOperacionEnAsignacion(9, null, 1000), true);
  assert.equal(presence.isOperacionEnAsignacion("9"), true);
  t.mock.timers.tick(1000);
  assert.equal(presence.isOperacionEnAsignacion(9), false);
  presence.markOperacionEnAsignacion(9);
  assert.equal(presence.releaseOperacionEnAsignacion(9), true);
  assert.equal(presence.isOperacionEnAsignacion(9), false);
});
