import { test } from "node:test";
import assert from "node:assert/strict";
import { slug, generateUniqueUsername, usernameExists } from "../utils/usernames.js";
import { createFakePool } from "./helpers.js";

test("slug quita acentos, pasa a minúsculas y une con puntos", () => {
  assert.equal(slug("José Ñúñez  García"), "jose.nunez.garcia");
  assert.equal(slug("  --Cap. Pérez--  "), "cap.perez");
});

test("slug limita la longitud a 30 caracteres", () => {
  assert.equal(slug("a".repeat(50)).length, 30);
});

test("slug tolera null y undefined", () => {
  assert.equal(slug(), "");
  assert.equal(slug(null), "");
});

test("usernameExists no consulta la base con un username vacío", async () => {
  const client = createFakePool();
  assert.equal(await usernameExists("   ", client), false);
  assert.equal(client.calls.length, 0);
});

test("generateUniqueUsername agrega un contador si ya existe", async () => {
  const tomados = new Set(["juan.perez", "juan.perez1"]);
  const client = createFakePool((_sql, [username]) => ({ rowCount: tomados.has(username) ? 1 : 0 }));
  assert.equal(await generateUniqueUsername("Juan.Perez", client), "juan.perez2");
});
