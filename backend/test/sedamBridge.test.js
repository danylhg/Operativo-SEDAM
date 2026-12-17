import { test, mock } from "node:test";
import assert from "node:assert/strict";
import { mockDb, apiModule } from "./helpers.js";

mockDb();
mock.module(apiModule("sockets/index.js"), { namedExports: { emitChatMessage: () => {} } });
mock.module(apiModule("services/sedamChat.service.js"), { namedExports: { setSedamChatHandler: () => {} } });
const { splitBridgeFrame, parseBridgeMessage, parseBridgeLine, parseLocation, parseLocationLine } =
  await import("../services/sedamBridge.service.js");

const S = "801 SEDAMEMG1 SEDAMEMG1";

test("splitBridgeFrame separa sesión y mensajes", () => {
  assert.deepEqual(splitBridgeFrame(`${S}[:]OWNPOS,1,2,3[:]MSGPANIC,7,ON`), {
    session: S, messages: ["OWNPOS,1,2,3", "MSGPANIC,7,ON"],
  });
});

test("splitBridgeFrame quita el [:] inicial que agrega el servidor intermedio", () => {
  assert.equal(splitBridgeFrame(`[:]${S}[:]OWNPOS,1,2,3`).session, S);
});

test("splitBridgeFrame descarta tramas sin sesión", () => {
  assert.equal(splitBridgeFrame("OWNPOS,1,2,3"), null);
  assert.equal(splitBridgeFrame("[:]"), null);
  assert.equal(splitBridgeFrame("[:][:]OWNPOS,1,2,3"), null);
  assert.equal(splitBridgeFrame(null), null);
});

test("splitBridgeFrame: 'SESION[:]' deja la sesión sin mensajes (igual que util.js de SEDAM)", () => {
  assert.deepEqual(splitBridgeFrame(`${S}[:]`), { session: S, messages: [] });
});

test("OWNPOS", () => {
  assert.deepEqual(parseBridgeMessage(S, "OWNPOS,726,19.4,-99.1,2240,90,12.5"), {
    type: "unit", session: S, id: "726", lat: 19.4, lon: -99.1, course: 90, speed: 12.5,
  });
  assert.equal(parseBridgeMessage(S, "OWNPOS,726,abc,-99.1"), null);
});

test("RADIOPOS usa el prefijo R", () => {
  const ev = parseBridgeMessage(S, "RADIOPOS,205,19,-99,45,3,VIRGULA,2026-12-10");
  assert.equal(ev.id, "R205");
  assert.equal(ev.name, "Radio 205");
  assert.equal(ev.course, 45);
});

test("TRACKPOS normaliza ceros a la izquierda y lat/lon 0 borra el blanco", () => {
  const ev = parseBridgeMessage(S, "TRACKPOS,0726,001,SHSPCLFF---,Lancha,19,-99,0,180,20");
  assert.equal(ev.id, "T726-1");
  assert.equal(ev.owner, "726");
  assert.equal(ev.sidc, "SHSPCLFF---");
  assert.equal(ev.name, "Lancha");
  assert.deepEqual(parseBridgeMessage(S, "TRACKPOS,726,1,X,Y,0,0"), { type: "gone", session: S, id: "T726-1", owner: "726" });
});

test("WAYPOINTPOS: dueño primero, REMOVE o 0,0 borran", () => {
  assert.equal(parseBridgeMessage(S, "WAYPOINTPOS,726,3,GFGPGPP----,Punto,19,-99,0").id, "W726-3");
  assert.equal(parseBridgeMessage(S, "WAYPOINTPOS,726,3,remove").type, "gone");
  assert.equal(parseBridgeMessage(S, "WAYPOINTPOS,726,3,X,Y,0,0").type, "gone");
  assert.equal(parseBridgeMessage(S, "WAYPOINTPOS,726,3,X,Y"), null);
});

test("MSGTXT conserva las comas del texto y trata 0 como canal general", () => {
  assert.deepEqual(parseBridgeMessage(S, "MSGTXT,726.0,0,hola, cambio"), {
    type: "message", session: S, from: "726", to: "ALL", text: "hola, cambio",
  });
  assert.equal(parseBridgeMessage(S, "MSGTXT,726,730,privado").to, "730");
  assert.equal(parseBridgeMessage(S, "MSGTXT,726,ALL,"), null);
});

test("MSGGEOCHAT restaura las comas que el emisor cambió por ;", () => {
  assert.equal(parseBridgeMessage(S, "MSGGEOCHAT,726,19,-99,uno; dos").text, "uno, dos");
});

test("MSGPANIC solo acepta ON/OFF", () => {
  assert.equal(parseBridgeMessage(S, "MSGPANIC,726,on").active, true);
  assert.equal(parseBridgeMessage(S, "MSGPANIC,726,OFF").active, false);
  assert.equal(parseBridgeMessage(S, "MSGPANIC,726,QUIZA"), null);
});

test("ID_ALIAS y SESSION_OUT", () => {
  assert.deepEqual(parseBridgeMessage(S, "ID_ALIAS,726,Hanger"), { type: "alias", session: S, id: "726", alias: "Hanger" });
  assert.deepEqual(parseBridgeMessage(S, "SESSION_OUT,726"), { type: "gone", session: S, id: "726", grace: true });
});

test("tipos desconocidos se ignoran", () => {
  assert.equal(parseBridgeMessage(S, "SESSION_IN,726"), null);
  assert.equal(parseBridgeMessage(S, ""), null);
});

test("parseBridgeLine procesa varias líneas y descarta lo inválido", () => {
  const events = parseBridgeLine(`${S}[:]OWNPOS,1,19,-99\r\nbasura\n${S}[:]MSGPANIC,1,ON[:]FOO,1`);
  assert.deepEqual(events.map((e) => e.type), ["unit", "panic"]);
});

test("parseLocation conserva ceros del numeral y corrige fechas en el futuro", () => {
  const ok = parseLocation(S, { provider: "VIRGULA", numeral: "00101289", latitude: "19.43", longitude: -99.13, trackDate: "2026-01-01T00:00:00Z" });
  assert.equal(ok.id, "R00101289");
  assert.equal(ok.trackDate, "2026-01-01T00:00:00Z");
  const futuro = parseLocation(S, { numeral: 5, latitude: 1, longitude: 1, trackDate: "2060-01-01T00:00:00Z" });
  assert.ok(Date.parse(futuro.trackDate) <= Date.now());
  assert.equal(futuro.provider, "EXTERNO");
  assert.equal(parseLocation(S, { numeral: "", latitude: 1, longitude: 1 }), null);
  assert.equal(parseLocationLine(S, "{no es json"), null);
});
