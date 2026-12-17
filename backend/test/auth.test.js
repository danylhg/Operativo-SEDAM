import { test } from "node:test";
import assert from "node:assert/strict";
import jwt from "jsonwebtoken";
import { mockEnv } from "./helpers.js";

mockEnv({ JWT_SECRET: "secreto-de-prueba" });
const { requireAuth, requireRole } = await import("../middlewares/auth.js");

function fakeRes() {
  return {
    statusCode: 200, body: null,
    status(code) { this.statusCode = code; return this; },
    json(body) { this.body = body; return this; },
  };
}

function run(mw, req) {
  const res = fakeRes();
  let nextCalled = false;
  mw(req, res, () => { nextCalled = true; });
  return { res, nextCalled };
}

test("requireAuth rechaza sin token", () => {
  const { res, nextCalled } = run(requireAuth, { headers: {} });
  assert.equal(res.statusCode, 401);
  assert.equal(nextCalled, false);
});

test("requireAuth rechaza token con otra firma o vencido", () => {
  const ajeno = jwt.sign({ sub: 1 }, "otra-clave");
  assert.equal(run(requireAuth, { headers: { authorization: `Bearer ${ajeno}` } }).res.statusCode, 401);
  const vencido = jwt.sign({ sub: 1, exp: Math.floor(Date.now() / 1000) - 10 }, "secreto-de-prueba");
  assert.equal(run(requireAuth, { headers: { authorization: `Bearer ${vencido}` } }).res.statusCode, 401);
});

test("requireAuth acepta un token válido y guarda el payload", () => {
  const token = jwt.sign({ sub: 7, rol: "ADMIN" }, "secreto-de-prueba");
  const req = { headers: { authorization: `Bearer ${token}` } };
  const { nextCalled } = run(requireAuth, req);
  assert.equal(nextCalled, true);
  assert.equal(req.user.rol, "ADMIN");
});

test("requireRole compara sin distinguir mayúsculas", () => {
  assert.equal(run(requireRole("admin"), { user: { rol: "ADMIN" } }).nextCalled, true);
  assert.equal(run(requireRole("ADMIN"), { user: { rol: "OPERADOR" } }).res.statusCode, 403);
  assert.equal(run(requireRole("ADMIN"), {}).res.statusCode, 403);
});
