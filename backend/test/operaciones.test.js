import { test, mock } from "node:test";
import assert from "node:assert/strict";
import { apiModule, createFakePool, mockDb, mockEnv } from "./helpers.js";

// Error que lanza PostgreSQL cuando el nombre ya lo usa otra operación.
const errorNombreDuplicado = () => Object.assign(new Error("duplicate key"), {
  code: "23505",
  constraint: "uq_operacion_nombre_ci",
  detail: "Key (lower(btrim(nombre)))=(op 02) already exists.",
});

const pool = createFakePool((sql) => {
  if (/INSERT INTO operacion|UPDATE operacion/.test(sql)) throw errorNombreDuplicado();
  if (/SELECT id_operacion, estado/.test(sql)) {
    return { rows: [{ id_operacion: 1, estado: "PLANIFICADA", fecha_fin: null }] };
  }
  return { rows: [] };
});
pool.connect = async () => ({ query: pool.query, release() {} });
mockDb(pool);
mockEnv();
mock.module(apiModule("middlewares/auth.js"), {
  namedExports: {
    requireAuth: (req, _res, next) => {
      req.user = { sub: 1, tabla: "usuario", rol: "ADMIN" };
      next();
    },
  },
});

const { default: express } = await import("express");
const { default: router } = await import("../routes/operaciones/operaciones.crud.routes.js");

for (const [method, path] of [["POST", "/ops"], ["PUT", "/ops/1"]]) {
  test(`${method} ${path} avisa que el nombre ya existe sin exponer el error de la base`, async (t) => {
    const server = express().use(express.json(), router).listen(0);
    t.after(() => server.close());
    const res = await fetch(`http://127.0.0.1:${server.address().port}${path}`, {
      method,
      headers: { "Content-Type": "application/json", Connection: "close" },
      body: JSON.stringify({ nombre: " Op 02 " }),
    });
    assert.equal(res.status, 409);
    assert.deepEqual(await res.json(), {
      ok: false,
      codigo: "OPERACION_NOMBRE_DUPLICADO",
      mensaje: 'Ya existe una operación llamada "Op 02". Elige un nombre diferente para continuar.',
    });
  });
}
