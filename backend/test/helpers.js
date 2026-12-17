import { mock } from "node:test";

// Ruta absoluta (file://) de un módulo de la API, para registrar mocks con mock.module().
export const apiModule = (relativePath) => new URL(`../${relativePath}`, import.meta.url).href;

// Pool falso de PostgreSQL: cada query se responde con la función `responder`.
// Así las pruebas no necesitan base de datos ni el archivo .env.
export function createFakePool(responder = () => ({ rows: [], rowCount: 0 })) {
  const calls = [];
  return {
    calls,
    query: async (sql, params) => {
      calls.push({ sql, params });
      return responder(sql, params);
    },
  };
}

// Sustituye db.js (y con él config/env.js) antes de importar el módulo bajo prueba.
export function mockDb(pool = createFakePool()) {
  mock.module(apiModule("db.js"), { namedExports: { pool } });
  return pool;
}

// Sustituye config/env.js con valores fijos de prueba.
export function mockEnv(values = {}) {
  mock.module(apiModule("config/env.js"), {
    namedExports: { JWT_SECRET: "secreto-de-prueba", ...values },
  });
}
