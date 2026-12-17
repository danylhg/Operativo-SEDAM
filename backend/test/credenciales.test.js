import { test } from "node:test";
import assert from "node:assert/strict";
import { mockDb } from "./helpers.js";

mockDb();
const {
  generarCodigoAcceso, codigoAccesoVencido, validarNuevaPassword, prepararCodigoAcceso, CODIGO_ACCESO_DIAS,
} = await import("../utils/credenciales.js");

test("generarCodigoAcceso usa el formato XXXX-XXXX sin caracteres ambiguos", () => {
  for (let i = 0; i < 200; i++) {
    assert.match(generarCodigoAcceso(), /^[A-HJKMNP-Z2-9]{4}-[A-HJKMNP-Z2-9]{4}$/);
  }
});

test("prepararCodigoAcceso devuelve un hash verificable y vence en 30 días", async () => {
  const { default: bcrypt } = await import("bcryptjs");
  const antes = Date.now();
  const { codigo, password_hash, expira } = await prepararCodigoAcceso();
  assert.ok(await bcrypt.compare(codigo, password_hash));
  const dias = (expira.getTime() - antes) / 86_400_000;
  assert.ok(Math.abs(dias - CODIGO_ACCESO_DIAS) < 0.01);
});

test("codigoAccesoVencido", () => {
  const now = Date.parse("2026-12-10T12:00:00Z");
  assert.equal(codigoAccesoVencido(null, now), false);
  assert.equal(codigoAccesoVencido({ debe_cambiar_password: false }, now), false);
  assert.equal(codigoAccesoVencido({ debe_cambiar_password: true }, now), true);
  assert.equal(codigoAccesoVencido({ debe_cambiar_password: true, password_temporal_expira: "2026-12-11T00:00:00Z" }, now), false);
  assert.equal(codigoAccesoVencido({ debe_cambiar_password: true, password_temporal_expira: "2026-12-10T12:00:00Z" }, now), true);
});

test("validarNuevaPassword acepta letras y números con longitud válida", () => {
  assert.equal(validarNuevaPassword("Clave2026"), "");
  assert.equal(validarNuevaPassword("contraseña1"), "");
});

test("validarNuevaPassword rechaza contraseñas cortas, sin números o sin letras", () => {
  assert.match(validarNuevaPassword("abc1"), /al menos 8/);
  assert.match(validarNuevaPassword("soloLetras"), /letras y números/);
  assert.match(validarNuevaPassword("12345678"), /letras y números/);
  assert.match(validarNuevaPassword(undefined), /al menos 8/);
});

test("validarNuevaPassword rechaza más de 72 bytes (bcrypt ignora el resto)", () => {
  // 40 "ñ" = 80 bytes en UTF-8 aunque sean solo 41 caracteres: bcrypt truncaría la contraseña.
  assert.match(validarNuevaPassword("ñ".repeat(40) + "1"), /demasiado larga/);
  assert.equal(validarNuevaPassword("a".repeat(71) + "1"), "");
  assert.match(validarNuevaPassword("a".repeat(72) + "1"), /demasiado larga/);
});
