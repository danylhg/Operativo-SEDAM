import { test } from "node:test";
import assert from "node:assert/strict";
import { calcularCentroide, calcularZoom } from "../utils/geo.js";

const cuadrado = {
  type: "Polygon",
  coordinates: [[[-99, 19], [-98, 19], [-98, 20], [-99, 20], [-99, 19]]],
};

test("calcularCentroide promedia los vértices sin repetir el de cierre", () => {
  assert.deepEqual(calcularCentroide(cuadrado), { lat: 19.5, lon: -98.5 });
});

test("calcularCentroide devuelve null con geometría inválida", () => {
  assert.equal(calcularCentroide(null), null);
  assert.equal(calcularCentroide({ coordinates: [] }), null);
});

test("calcularCentroide devuelve null con un anillo vacío o de un solo punto", () => {
  assert.equal(calcularCentroide({ coordinates: [[]] }), null);
  assert.equal(calcularCentroide({ coordinates: [[[-99, 19]]] }), null);
});

test("calcularZoom escala con el tamaño de la zona y respeta los límites", () => {
  assert.equal(calcularZoom(cuadrado), 166500);
  const diminuto = { coordinates: [[[0, 0], [0.0001, 0], [0.0001, 0.0001], [0, 0]]] };
  assert.equal(calcularZoom(diminuto), 500);
  const enorme = { coordinates: [[[0, 0], [50, 0], [50, 50], [0, 0]]] };
  assert.equal(calcularZoom(enorme), 500000);
});

test("calcularZoom usa 8000 si no puede calcular", () => {
  assert.equal(calcularZoom(null), 8000);
  assert.equal(calcularZoom({ coordinates: [[]] }), 8000);
});
