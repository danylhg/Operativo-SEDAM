import { dashboardState } from "./dashboard.state.js";
import { SEDAM_REMOTE_TARGET_STALE_MS, sedamBillboard, setSedamBillboardImage,sedamHasVector, sedamLabelOffset, sedamPreviewCanvas, sedamSymbolCanvas, sedamVectorMaterial, sedamVectorPositions } from "../sedam.symbols.js";

// Red SEDAM: la API reenvía lo que llega del servidor SEDAM Móvil (unidades OWNPOS,
// blancos TRACKPOS, waypoints WAYPOINTPOS, mensajes y pánico) por "sedam_bridge_event".

const DEFAULT_SIDC = "SFGPU----------";
const SYMBOL_SIZE = 26;
const SESSION_OUT_GRACE_MS = 10_000;
const MAX_GEO_MESSAGES = 50;
const MAX_LIST_MESSAGES = 200;
const OWN_POI_REFRESH_MS = 2_000;

const units = new Map();      // id → evento "unit" más reciente
const entities = new Map();   // id → entidad Cesium
const vectors = new Map();    // id de blanco → línea punteada de rumbo
const aliases = new Map();
const panics = new Set();
const goneTimers = new Map();
const geoEntities = [];
const messages = [];
const symbolCache = new Map();

let panel = null;
let activeTab = "unidades";
let linkStatus = null; // estado del Bridge SEDAM de la API: { listenPort, bridgeClients, id, session, lastFrameAt }
let unreadMessages = 0;
let bridgeSocket = null;

const isTarget = (id) => id.startsWith("T");
const isWaypoint = (id) => id.startsWith("W");
// Como SEDAM: un blanco ajeno que no se actualiza en 10 s deja de verse hasta que vuelva a llegar.
const isStale = (unit) => isTarget(unit.id) && Date.now() - (unit.seenAt || 0) > SEDAM_REMOTE_TARGET_STALE_MS;
// Sin enlace con SEDAM (KU desconectado) no se muestra nada de la red, aunque la API lo tenga guardado.
const linkUp = () => describeLink().ok;
// Ubicaciones de sistemas externos (VIRGULA): no vienen del Bridge SEDAM, se ven aunque no haya enlace.
const isExternal = (unit) => Boolean(unit?.provider);
const isVirgulaRadio = (unit) => String(unit?.provider || "").toUpperCase() === "VIRGULA";
const isVisible = (unit) => (linkUp() || isExternal(unit)) && !isStale(unit);

function displayName(id) {
  const unit = units.get(id);
  return aliases.get(id) || unit?.name || id;
}

// Símbolo de las unidades (los waypoints y blancos usan el estilo de sedam.symbols.js).
function symbolImage(sidc, course) {
  if (typeof ms === "undefined" || typeof ms.Symbol !== "function") return null;
  const heading = Number.isFinite(course) ? Math.round(course / 5) * 5 % 360 : null;
  const key = `${sidc}|${heading ?? ""}`;
  if (symbolCache.has(key)) return symbolCache.get(key);

  const options = { size: SYMBOL_SIZE, colorMode: "Light", fill: true };
  if (heading !== null) options.direction = heading;

  let image = null;
  try {
    const symbol = new ms.Symbol(sidc, options);
    image = symbol.isValid?.() === false ? null : symbol.asCanvas();
  } catch (err) {
    console.warn("[SEDAM] Símbolo inválido:", sidc, err);
  }
  if (!image && sidc !== DEFAULT_SIDC) image = symbolImage(DEFAULT_SIDC, course);
  symbolCache.set(key, image);
  return image;
}

function labelStyle(id) {
  const panic = panics.has(id);
  return {
    text: panic ? `⚠ ${displayName(id)}` : displayName(id),
    background: panic
      ? Cesium.Color.fromCssColorString("#b91c1c").withAlpha(0.9)
      : isTarget(id)
        ? Cesium.Color.fromCssColorString("#7f1d1d").withAlpha(0.75)
        : Cesium.Color.fromCssColorString("#1f2937").withAlpha(0.8),
  };
}

function upsertEntity(unit) {
  const viewer = dashboardState.viewer;
  if (!viewer) return;

  const sidc = unit.sidc && unit.sidc.length >= 10 ? unit.sidc : DEFAULT_SIDC;
  // Waypoints y blancos se dibujan como en SEDAM Móvil (flecha de milsymbol con su rumbo y velocidad).
  const sedamObject = isTarget(unit.id) || isWaypoint(unit.id);
  // En las unidades el rumbo solo se dibuja si se mueven (los puestos fijos reportan 0.1).
  const moving = Number.isFinite(unit.speed) && unit.speed > 0.5;
  const image = sedamObject
    ? sedamSymbolCanvas(sidc, isTarget(unit.id) ? unit.course : 0, isTarget(unit.id) ? unit.speed : 0) || symbolImage(DEFAULT_SIDC, null)
    : symbolImage(sidc, moving ? unit.course : null);
  const position = Cesium.Cartesian3.fromDegrees(unit.lon, unit.lat);
  const label = labelStyle(unit.id);
  syncVector(unit, sidc);

  let entity = entities.get(unit.id);
  if (!entity) {
    entity = viewer.entities.add({
      id: `sedam:${unit.id}`,
      position,
      billboard: sedamObject ? sedamBillboard(image || undefined) : {
        image: image || undefined,
        verticalOrigin: Cesium.VerticalOrigin.CENTER,
        heightReference: Cesium.HeightReference.CLAMP_TO_GROUND,
        disableDepthTestDistance: Number.POSITIVE_INFINITY,
      },
      label: {
        text: label.text,
        font: "bold 11px sans-serif",
        fillColor: Cesium.Color.fromCssColorString("#fde68a"),
        showBackground: true,
        backgroundColor: label.background,
        backgroundPadding: new Cesium.Cartesian2(6, 3),
        pixelOffset: sedamObject ? sedamLabelOffset(image) : new Cesium.Cartesian2(0, -(SYMBOL_SIZE + 6)),
        heightReference: Cesium.HeightReference.CLAMP_TO_GROUND,
        disableDepthTestDistance: Number.POSITIVE_INFINITY,
        distanceDisplayCondition: new Cesium.DistanceDisplayCondition(0, 6_000_000),
      },
    });
    entities.set(unit.id, entity);
  } else {
    entity.position = position;
    if (image && sedamObject) {
      setSedamBillboardImage(entity.billboard, image);
      entity.label.pixelOffset = sedamLabelOffset(image);
    }
    else if (image) entity.billboard.image = image;
    entity.label.text = label.text;
    entity.label.backgroundColor = label.background;
    entity.billboard.color = Cesium.Color.WHITE;
  }
  entity.show = isVisible(unit);
}

// Blancos con rumbo: línea punteada de 80 m hacia donde avanzan, como en SEDAM.
function syncVector(unit, sidc) {
  const viewer = dashboardState.viewer;
  const vector = vectors.get(unit.id);
  if (!isTarget(unit.id) || !sedamHasVector(sidc, unit.course)) {
    if (vector) viewer.entities.remove(vector);
    vectors.delete(unit.id);
    return;
  }
  const positions = sedamVectorPositions(unit.lat, unit.lon, unit.course);
  if (vector) {
    vector.polyline.positions = positions;
    vector.polyline.material = sedamVectorMaterial(sidc);
    vector.show = isVisible(unit);
    return;
  }
  vectors.set(unit.id, viewer.entities.add({
    id: `sedam:${unit.id}:rumbo`,
    show: isVisible(unit),
    polyline: { positions, width: 2, material: sedamVectorMaterial(sidc), clampToGround: true },
  }));
}

// Muestra u oculta lo de SEDAM según el enlace y si los blancos siguen llegando (se revisa cada segundo).
function refreshStaleTargets() {
  let changed = false;
  const up = linkUp();
  if (!up && popupId && !isExternal(units.get(popupId))) closePopup();
  geoEntities.forEach((entity) => { entity.show = up; });
  units.forEach((unit) => {
    const visible = isVisible(unit);
    const entity = entities.get(unit.id);
    if (entity && entity.show !== visible) {
      entity.show = visible;
      changed = true;
    }
    const vector = vectors.get(unit.id);
    if (vector) vector.show = visible;
  });
  if (changed) schedulePanelRender();
}

function removeUnit(id) {
  clearTimeout(goneTimers.get(id));
  goneTimers.delete(id);
  units.delete(id);
  const entity = entities.get(id);
  if (entity) dashboardState.viewer?.entities.remove(entity);
  entities.delete(id);
  const vector = vectors.get(id);
  if (vector) dashboardState.viewer?.entities.remove(vector);
  vectors.delete(id);
  if (popupId === id) closePopup();
  if (followId === id) followId = null;
}

// SESSION_OUT: la unidad se atenúa y se quita si no vuelve a reportar en el margen.
function markGone(id) {
  const entity = entities.get(id);
  if (entity) entity.billboard.color = Cesium.Color.WHITE.withAlpha(0.4);
  clearTimeout(goneTimers.get(id));
  goneTimers.set(id, setTimeout(() => {
    removeUnit(id);
    renderPanel();
  }, SESSION_OUT_GRACE_MS));
  if (popupId === id) renderPopup();
}

function refreshLabels(id) {
  const unit = units.get(id);
  if (unit) upsertEntity(unit);
}

function addGeoMessage(msg) {
  const viewer = dashboardState.viewer;
  if (!viewer) return;
  const entity = viewer.entities.add({
    show: linkUp(),
    position: Cesium.Cartesian3.fromDegrees(msg.lon, msg.lat),
    point: {
      pixelSize: 9,
      color: Cesium.Color.fromCssColorString("#38bdf8"),
      outlineColor: Cesium.Color.WHITE,
      outlineWidth: 2,
      heightReference: Cesium.HeightReference.CLAMP_TO_GROUND,
      disableDepthTestDistance: Number.POSITIVE_INFINITY,
    },
    label: {
      text: `💬 ${displayName(msg.from)}: ${msg.text}`,
      font: "12px sans-serif",
      fillColor: Cesium.Color.WHITE,
      showBackground: true,
      backgroundColor: Cesium.Color.fromCssColorString("#0c4a6e").withAlpha(0.85),
      backgroundPadding: new Cesium.Cartesian2(6, 3),
      pixelOffset: new Cesium.Cartesian2(0, -18),
      heightReference: Cesium.HeightReference.CLAMP_TO_GROUND,
      disableDepthTestDistance: Number.POSITIVE_INFINITY,
    },
  });
  geoEntities.push(entity);
  if (geoEntities.length > MAX_GEO_MESSAGES) viewer.entities.remove(geoEntities.shift());
}

function pushMessage(msg, { countUnread = true } = {}) {
  messages.push(msg);
  if (messages.length > MAX_LIST_MESSAGES) messages.shift();
  if (msg.type === "geochat") addGeoMessage(msg);
  // Cuenta como no leído si el operador no tiene la pestaña de mensajes a la vista.
  const reading = activeTab === "mensajes" && panel && !panel.classList.contains("collapsed");
  if (countUnread && !reading) unreadMessages += 1;
}

/** Historial completo que manda la API (al conectarse con SEDAM): reemplaza la lista. */
function replaceMessages(list) {
  messages.splice(0, messages.length, ...(list || []).slice(-MAX_LIST_MESSAGES));
}

function handleEvent(event) {
  if (!event?.type) return;
  switch (event.type) {
    case "unit":
      if (!Number.isFinite(event.lat) || !Number.isFinite(event.lon)) return;
      clearTimeout(goneTimers.get(event.id));
      goneTimers.delete(event.id);
      units.set(event.id, { ...units.get(event.id), ...event, seenAt: Date.now() });
      upsertEntity(units.get(event.id));
      if (popupId === event.id) renderPopup();
      if (followId === event.id) centerOn(event.lat, event.lon, false);
      break;
    case "alias":
      aliases.set(event.id, event.alias);
      if (units.has(event.id)) refreshLabels(event.id);
      break;
    case "panic":
      if (event.active) panics.add(event.id);
      else panics.delete(event.id);
      if (units.has(event.id)) refreshLabels(event.id);
      break;
    case "message":
    case "geochat":
      pushMessage(event);
      break;
    case "messages":
      replaceMessages(event.messages);
      break;
    case "gone":
      if (event.grace) markGone(event.id);
      else removeUnit(event.id);
      break;
    default:
      return;
  }
  schedulePanelRender();
}

function handleStatus(status) {
  linkStatus = status || null;
  refreshStaleTargets();
  schedulePanelRender();
}

// Texto para el operador cuando no llegan unidades: dice qué conexión falla.
function describeLink() {
  if (!linkStatus) return { ok: false, text: "La API no tiene configurada la red SEDAM." };
  const parts = [];
  if (linkStatus.listenPort) {
    parts.push(linkStatus.bridgeClients > 0
      ? `Bridge conectado al puerto ${linkStatus.listenPort}`
      : `Ningún Bridge conectado al puerto ${linkStatus.listenPort}`);
  }
  if (linkStatus.session) parts.push(`sesión ${linkStatus.session}`);
  parts.push(linkStatus.id ? `id ${linkStatus.id}` : "sin id SEDAM: solo recepción");
  const ok = linkStatus.bridgeClients > 0;
  return { ok, text: parts.join(" · ") };
}

function handleSnapshot(snapshot = {}) {
  if (snapshot.status) linkStatus = snapshot.status;
  Object.entries(snapshot.aliases || {}).forEach(([id, alias]) => aliases.set(id, alias));
  (snapshot.panics || []).forEach((id) => panics.add(id));
  (snapshot.units || []).forEach((unit) => handleEvent({ ...unit, type: "unit" }));
  // Al reconectar no se repiten los mensajes que ya se tienen (ni sus GEO-MSG en el mapa).
  if (!messages.length) (snapshot.messages || []).forEach((msg) => pushMessage(msg, { countUnread: false }));
  else replaceMessages(snapshot.messages);
  refreshStaleTargets();
  renderPanel();
}

// ── Cuadro al hacer clic (popup de MapMarkers.jsx de SEDAM Móvil) ─────────────

const POPUP_SYMBOL_PX = 60;
// Mismas etiquetas que SEDAM, con la paleta oscura de los cuadros del dashboard.
const IDENTITY_BADGES = {
  H: { text: "HOSTIL", background: "rgba(127,29,29,.45)", color: "#fecaca" },
  F: { text: "AMIGO", background: "rgba(30,64,175,.45)", color: "#bfdbfe" },
  N: { text: "NEUTRAL", background: "rgba(21,128,61,.4)", color: "#bbf7d0" },
  U: { text: "DESCONOCIDO", background: "rgba(71,85,105,.5)", color: "#e2e8f0" },
};

let popup = null;
let popupId = null;
let followId = null;

const esc = (value) => String(value ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[c]);

function fmt(value, digits = 6) {
  const n = Number(value);
  return Number.isFinite(n) ? n.toFixed(digits) : "-";
}

const fmtTime = (ts) => (Number(ts) > 0 ? new Date(Number(ts)).toLocaleTimeString() : "—");

function platformLabel(sidc) {
  return { A: "Aéreo", S: "Superficie", U: "Submarino", G: "Terrestre" }[String(sidc || "").toUpperCase().charAt(2)] || "—";
}

function identityBadge(sidc) {
  const badge = IDENTITY_BADGES[String(sidc || "").toUpperCase().charAt(1)] || IDENTITY_BADGES.U;
  return `<span class="sedamPopupBadge" style="background:${badge.background};color:${badge.color}">${badge.text}</span>`;
}

const popupRow = (label, value, numeric) => `<span class="k">${label}</span><span${numeric ? ' class="sedamPopupNum"' : ""}>${value}</span>`;

function popupHtml(unit) {
  const sidc = unit.sidc && unit.sidc.length >= 10 ? unit.sidc : DEFAULT_SIDC;
  const name = esc(displayName(unit.id));
  const coords = popupRow("Lat:", fmt(unit.lat), true) + popupRow("Lng:", fmt(unit.lon), true);
  const updated = unit.ts || unit.seenAt;
  const center = '<button type="button" data-sedam-action="center" class="center">Centrar</button>';

  if (isWaypoint(unit.id)) {
    const code = sidc.toUpperCase();
    const type = code.includes("GPOW") ? "ROUTE PT" : code.includes("GPPW") ? "ACTION PT" : "REF PT";
    return `<div class="sedamPopupHeader"><span>📍 ${name}</span>${identityBadge(code)}</div>
      <div class="sedamPopupGrid">${coords}${popupRow("Actualizado:", fmtTime(updated), true)}</div>
      <div class="sedamPopupFooter"><span>${esc(sidc)}</span><span class="sedamPopupBadge type">${type}</span></div>
      <div class="sedamPopupActions">${center}</div>`;
  }

  if (isTarget(unit.id)) {
    const course = Number.isFinite(unit.course) ? unit.course : "-";
    return `<div class="sedamPopupHeader"><span>🎯 ${name}</span>${identityBadge(sidc)}</div>
      <div class="sedamPopupGrid">${coords}
        ${popupRow("Velocidad:", `${fmt(unit.speed ?? 0, 2)} km/h`, true)}
        ${popupRow("Rumbo:", `${esc(course)}°`, true)}
        ${popupRow("Actualizado:", fmtTime(updated), true)}
        ${popupRow("Plataforma:", platformLabel(sidc))}</div>
      <div class="sedamPopupFooter"><span>${esc(sidc)}</span><span class="sedamPopupBadge tx">● TX</span></div>
      <div class="sedamPopupActions">${center}</div>`;
  }

  const offline = goneTimers.has(unit.id);
  const following = followId === unit.id;
  return `<div class="sedamPopupHeader"><span>${name}</span></div>
    <div class="sedamPopupGrid">${coords}
      ${popupRow("Vel:", `${fmt(unit.speed ?? 0, 2)} km/h`, true)}
      ${popupRow("Curso:", Number.isFinite(unit.course) ? `${unit.course.toFixed(0)}°` : "-", true)}
      ${popupRow("Tipo:", platformLabel(sidc))}
      <span class="k">SIDC:</span><span class="sedamPopupNum" style="font-size:10px">${esc(sidc)}</span>
      ${popupRow("Actualizado:", fmtTime(updated), true)}</div>
    <div class="sedamPopupState">Estado <span class="${offline ? "off" : "on"}">${offline ? "OFFLINE" : "ACTIVO"}</span></div>
    <div class="sedamPopupActions">${center}<button type="button" data-sedam-action="follow" class="${following ? "unfollow" : "follow"}">${following ? "Dejar de seguir" : "Seguir"}</button></div>`;
}

function buildPopup() {
  popup = el("div", "sedamPopup");
  popup.setAttribute("role", "dialog");
  popup.innerHTML = '<button type="button" class="sedamPopupClose" aria-label="Cerrar">×</button><div class="sedamPopupContent"></div><div class="sedamPopupTip"></div>';
  popup.querySelector(".sedamPopupClose").onclick = closePopup;
  popup.querySelector(".sedamPopupContent").addEventListener("click", (event) => {
    const button = event.target.closest("[data-sedam-action]");
    const unit = units.get(popupId);
    if (!button || !unit) return;
    if (button.dataset.sedamAction === "center") {
      closePopup();
      centerOn(unit.lat, unit.lon, true);
    } else {
      followId = followId === unit.id ? null : unit.id;
      closePopup();
      if (followId) centerOn(unit.lat, unit.lon, false);
    }
  });
  document.body.appendChild(popup);
}

function renderPopup() {
  const unit = units.get(popupId);
  if (!popup || !unit) {
    closePopup();
    return;
  }
  popup.querySelector(".sedamPopupContent").innerHTML = popupHtml(unit);
  positionPopup();
}

function openPopup(id) {
  if (!popup || !units.has(id)) return false;
  popupId = id;
  popup.style.display = "block";
  renderPopup();
  return true;
}

function closePopup() {
  popupId = null;
  if (popup) popup.style.display = "none";
}

// La punta apunta al centro del símbolo; si no cabe arriba, se abre debajo sin punta.
function positionPopup() {
  const viewer = dashboardState.viewer;
  const unit = units.get(popupId);
  if (!popup || !viewer || !unit || popup.style.display === "none") return;
  const pos = Cesium.SceneTransforms.worldToWindowCoordinates(viewer.scene, Cesium.Cartesian3.fromDegrees(unit.lon, unit.lat));
  if (!pos) return;
  const rect = viewer.canvas.getBoundingClientRect();
  const x = rect.left + pos.x;
  const y = rect.top + pos.y;
  const width = popup.offsetWidth || 220;
  const height = popup.offsetHeight || 200;
  let top = y - height - 12;
  const below = top < rect.top + 8;
  if (below) top = y + POPUP_SYMBOL_PX / 2 + 4;
  popup.classList.toggle("below", below);
  popup.style.left = `${Math.round(Math.max(rect.left + 8, Math.min(rect.right - width - 8, x - width / 2)))}px`;
  popup.style.top = `${Math.round(Math.max(rect.top + 8, Math.min(rect.bottom - height - 8, top)))}px`;
}

// "Centrar" de SEDAM acerca hasta zoom ~16; "Seguir" solo recentra sin cambiar la altura.
function centerOn(lat, lon, zoomIn) {
  const viewer = dashboardState.viewer;
  if (!viewer) return;
  const height = viewer.camera.positionCartographic.height;
  viewer.camera.flyTo({
    destination: Cesium.Cartesian3.fromDegrees(lon, lat, zoomIn ? Math.min(height, 2_500) : height),
    duration: zoomIn ? 1.2 : 0.4,
  });
}

function initPopup() {
  const viewer = dashboardState.viewer;
  buildPopup();
  viewer?.scene.postRender.addEventListener(() => {
    if (!popupId) return;
    // Un error aquí detendría el render de todo el mapa: se cierra el cuadro y se registra.
    try {
      positionPopup();
    } catch (err) {
      console.warn("[SEDAM] No se pudo ubicar el cuadro:", err);
      closePopup();
    }
  });
  // Como en SEDAM, "Seguir" se suelta solo si el operador arrastra el mapa.
  let dragStart = null;
  viewer?.canvas.addEventListener("pointerdown", (event) => { dragStart = { x: event.clientX, y: event.clientY }; });
  window.addEventListener("pointerup", () => { dragStart = null; });
  viewer?.canvas.addEventListener("pointermove", (event) => {
    if (dragStart && followId && Math.hypot(event.clientX - dragStart.x, event.clientY - dragStart.y) > 10) followId = null;
  });
  // dashboard.map.js resuelve los clics del mapa y entrega aquí las entidades "sedam:<id>".
  dashboardState.openSedamPopup = (entity) => {
    const id = String(entity?.id || "").replace(/^sedam:/, "").replace(/:rumbo$/, "");
    return String(entity?.id || "").startsWith("sedam:") && openPopup(id);
  };
  dashboardState.closeSedamPopup = closePopup;
}

// ── Panel ────────────────────────────────────────────────────

let renderQueued = false;
function schedulePanelRender() {
  if (renderQueued) return;
  renderQueued = true;
  requestAnimationFrame(() => {
    renderQueued = false;
    renderPanel();
  });
}

function el(tag, className, text) {
  const node = document.createElement(tag);
  if (className) node.className = className;
  if (text != null) node.textContent = text;
  return node;
}

function flyTo(lat, lon) {
  dashboardState.viewer?.camera.flyTo({
    destination: Cesium.Cartesian3.fromDegrees(lon, lat, 25_000),
    duration: 1.2,
  });
}

function formatTime(ts) {
  return ts ? new Date(ts).toLocaleTimeString("es-MX", { hour: "2-digit", minute: "2-digit" }) : "";
}

// Al abrir la pestaña de mensajes se baja al más reciente; después solo si el operador ya estaba abajo.
let stickToBottom = false;

function svgIcon(paths) {
  const ns = "http://www.w3.org/2000/svg";
  const svg = document.createElementNS(ns, "svg");
  svg.setAttribute("viewBox", "0 0 24 24");
  svg.setAttribute("aria-hidden", "true");
  svg.classList.add("sedamIcon");
  paths.forEach((d) => {
    const path = document.createElementNS(ns, "path");
    path.setAttribute("d", d);
    svg.appendChild(path);
  });
  return svg;
}

const ICONS = {
  unidades: ["M12 3l8 4v5c0 4.5-3.4 8.2-8 9-4.6-.8-8-4.5-8-9V7z"],
  blancos: ["M12 21s-6-5.4-6-11a6 6 0 0 1 12 0c0 5.6-6 11-6 11z", "M12 12.5a2.5 2.5 0 1 0 0-5 2.5 2.5 0 0 0 0 5z"],
  mensajes: ["M4 5h16v11H8l-4 4z"],
  radios: ["M7 9h10v12H7z", "M10 9V3", "M10 13h4", "M10 16h4"],
  voz: ["M12 3a3 3 0 0 0-3 3v6a3 3 0 0 0 6 0V6a3 3 0 0 0-3-3z", "M5 11a7 7 0 0 0 14 0", "M12 18v3"],
  chevron: ["M6 15l6-6 6 6"],
};

let toolButton = null;

function buildPanel() {
  panel = el("section", "sedamPanel collapsed");
  panel.setAttribute("aria-label", "Red SEDAM");

  const header = el("button", "sedamPanelHeader");
  header.type = "button";
  header.setAttribute("aria-expanded", "false");
  const heading = el("span", "sedamPanelHeading");
  heading.append(el("span", "sedamPanelTitle", "SEDAM"), el("small", "sedamPanelStatus"));
  const chevron = el("span", "sedamPanelChevron");
  chevron.appendChild(svgIcon(ICONS.chevron));
  header.append(el("span", "sedamPanelDot"), heading, el("span", "sedamPanelUnread"), chevron);
  // Se abre y se cierra con el botón SEDAM de la barra izquierda (abajo de Cámaras); el encabezado lo cierra.
  const toggle = (open = panel.classList.contains("collapsed")) => {
    panel.classList.toggle("collapsed", !open);
    header.setAttribute("aria-expanded", String(open));
    toolButton?.classList.toggle("active", open);
    if (open && activeTab === "mensajes") {
      unreadMessages = 0;
      stickToBottom = true;
    }
    renderPanel();
  };
  toolButton = document.getElementById("toggleSedamPanel");
  if (toolButton) {
    toolButton.onclick = () => toggle();
    panel.classList.add("withToolButton");
  }
  // Sin botón (otra página) el encabezado sigue abriendo y cerrando la píldora como antes.
  header.onclick = () => toggle(toolButton ? false : undefined);

  const tabs = el("div", "sedamPanelTabs");
  tabs.setAttribute("role", "tablist");
  [["unidades", "Unidades"], ["radios", "Radios"], ["blancos", "Blancos/WP"], ["mensajes", "Mensajes"]].forEach(([key, text]) => {
    const tab = el("button", "sedamPanelTab");
    tab.type = "button";
    tab.dataset.tab = key;
    tab.setAttribute("role", "tab");
    tab.append(svgIcon(ICONS[key]), el("span", "sedamTabLabel", text), el("span", "sedamTabCount"));
    tab.onclick = () => {
      activeTab = key;
      if (key === "mensajes") {
        unreadMessages = 0;
        stickToBottom = true;
      }
      renderPanel();
    };
    tabs.appendChild(tab);
  });

  panel.append(header, tabs, el("div", "sedamPanelBody"));
  document.body.appendChild(panel);
  avoidSidePanels();
}

// El panel SEDAM no tapa los paneles laterales (operación, chat, rutas...): se recorre a la
// derecha del que esté abierto y regresa a su lugar al cerrarlo.
const SEDAM_PANEL_LEFT = 92;
function avoidSidePanels() {
  const sidePanels = [...document.querySelectorAll("aside.glassPanel")];
  let pending = 0;
  const place = () => {
    pending = 0;
    if (!panel) return;
    let left = SEDAM_PANEL_LEFT;
    sidePanels.forEach((side) => {
      const box = side.getBoundingClientRect();
      // Solo los paneles visibles del lado izquierdo del mapa.
      if (box.width === 0 || box.height === 0 || box.left > window.innerWidth / 2) return;
      left = Math.max(left, Math.round(box.right) + 12);
    });
    // Si no cabe a la derecha (pantalla angosta), se queda en su lugar.
    if (left + 220 > window.innerWidth) left = SEDAM_PANEL_LEFT;
    panel.style.left = `${left}px`;
    panel.style.width = `min(360px, calc(100vw - ${left + 16}px))`;
  };
  const schedule = () => {
    if (!pending) pending = requestAnimationFrame(place);
  };
  const observer = new MutationObserver(() => {
    schedule();
    setTimeout(schedule, 350); // por si el panel se abre con transición
  });
  sidePanels.forEach((side) => observer.observe(side, { attributes: true, attributeFilter: ["class", "style"] }));
  window.addEventListener("resize", schedule);
  schedule();
}

function unitRow(unit) {
  const row = el("button", `sedamRow${panics.has(unit.id) ? " panic" : ""}`);
  row.type = "button";
  row.onclick = () => flyTo(unit.lat, unit.lon);
  const sidc = unit.sidc && unit.sidc.length >= 10 ? unit.sidc : DEFAULT_SIDC;
  const icon = (isTarget(unit.id) || isWaypoint(unit.id) ? sedamPreviewCanvas(sidc) : null) || symbolImage(sidc, null);
  const iconBox = el("span", "sedamRowIcon");
  if (icon) iconBox.appendChild(Object.assign(document.createElement("img"), { src: icon.toDataURL(), alt: "" }));
  const info = el("span", "sedamRowInfo");
  info.append(
    el("strong", null, displayName(unit.id)),
    el("small", null, `${unit.lat.toFixed(5)} / ${unit.lon.toFixed(5)}${Number.isFinite(unit.speed) ? ` · ${unit.speed.toFixed(1)} km/h` : ""}`),
  );
  row.append(iconBox, info);
  if (isTarget(unit.id) || isWaypoint(unit.id)) {
    const owner = unit.id.slice(1).split("-")[0];
    info.appendChild(el("small", null, `De: ${displayName(owner)}`));
    // Lo borra solo de este sistema (los demás lo siguen viendo) y ya no regresa aunque lo reenvíen.
    const remove = el("span", "sedamRowDelete", "✕");
    remove.setAttribute("role", "button");
    remove.title = "Borrar de mi mapa";
    remove.onclick = (event) => {
      event.stopPropagation();
      if (!confirm(`¿Borrar "${displayName(unit.id)}" de tu mapa? Ya no volverá a aparecer.`)) return;
      bridgeSocket?.emit("sedam_bridge_hide", { id: unit.id });
      removeUnit(unit.id);
      renderPanel();
    };
    row.appendChild(remove);
  }
  return row;
}

// Waypoints y blancos propios del dashboard (entidades "poi_<id>"), públicos o privados.
function ownPoiObjects() {
  const viewer = dashboardState.viewer;
  if (!viewer) return [];
  const time = viewer.clock.currentTime;
  return viewer.entities.values
    .filter((entity) => String(entity.id).startsWith("poi_") && entity.show !== false)
    .map((entity) => {
      const position = entity.position?.getValue?.(time);
      if (!position) return null;
      const carto = Cesium.Cartographic.fromCartesian(position);
      const prop = (name) => entity.properties?.[name]?.getValue?.(time) ?? entity.properties?.[name];
      const image = entity.billboard?.image?.getValue?.(time);
      return {
        entity,
        name: entity.name || "Sin nombre",
        sidc: String(prop("sidc") || ""),
        isPublic: String(prop("visibilidad") || "PRIVADO").toUpperCase() === "PUBLICO",
        speed: Number(prop("velocidad_kmh")),
        image: typeof image === "string" ? image : image?.toDataURL?.() || null,
        lat: Cesium.Math.toDegrees(carto.latitude),
        lon: Cesium.Math.toDegrees(carto.longitude),
      };
    })
    .filter(Boolean);
}

function ownPoiRow(poi) {
  const row = el("button", "sedamRow");
  row.type = "button";
  row.onclick = () => flyTo(poi.lat, poi.lon);
  const iconBox = el("span", "sedamRowIcon");
  const src = poi.image || (poi.sidc.length >= 10 ? sedamPreviewCanvas(poi.sidc)?.toDataURL() : null);
  if (src) iconBox.appendChild(Object.assign(document.createElement("img"), { src, alt: "" }));
  const info = el("span", "sedamRowInfo");
  info.append(
    el("strong", null, poi.name),
    el("small", null, `${poi.lat.toFixed(5)} / ${poi.lon.toFixed(5)}${poi.speed > 0 ? ` · ${poi.speed.toFixed(1)} km/h` : ""}`),
    el("small", null, poi.isPublic ? "Mío · Público (se ve en SEDAM)" : "Mío · Privado"),
  );
  row.append(iconBox, info);
  return row;
}

// ── Mensajes: estilo chat, agrupados por día y por remitente ──
const GROUP_WINDOW_MS = 5 * 60_000;
const VOICE_TEXT = "Mensaje de voz";

const dayKey = (ts) => new Date(ts || 0).toDateString();

function dayLabel(ts) {
  const date = new Date(ts || 0);
  const today = new Date();
  const yesterday = new Date(today);
  yesterday.setDate(today.getDate() - 1);
  if (date.toDateString() === today.toDateString()) return "Hoy";
  if (date.toDateString() === yesterday.toDateString()) return "Ayer";
  return date.toLocaleDateString("es-MX", { weekday: "short", day: "numeric", month: "short" });
}

// El canal General es lo normal: solo se marca lo que no lo es.
function channelLabel(msg) {
  if (msg.type === "geochat") return "GEO-MSG";
  if (!msg.to || msg.to === "ALL" || String(msg.to) === "0") return null;
  return `Privado → ${displayName(msg.to)}`;
}

function senderInitials(name) {
  const text = String(name || "?").trim();
  if (/^\d+$/.test(text)) return text.slice(-3);
  const words = text.split(/\s+/).filter(Boolean);
  return (words.length > 1 ? words[0][0] + words[1][0] : text.slice(0, 2)).toUpperCase();
}

// Color estable por remitente para distinguirlos de un vistazo.
function senderHue(id) {
  // FNV-1a + ángulo áureo: ids parecidos ("726", "732") quedan con colores bien distintos.
  let hash = 2166136261;
  for (const ch of String(id)) hash = Math.imul(hash ^ ch.charCodeAt(0), 16777619) >>> 0;
  // Se evitan los rojos (0–30° y 330–360°): ese color es para pánico/alertas.
  return Math.round(30 + (hash * 137.508) % 300);
}

function messageBubble(msg) {
  const isGeo = msg.type === "geochat";
  const bubble = el(isGeo ? "button" : "div", "sedamBubble");
  const text = el("span", "sedamBubbleText");
  if (msg.text === VOICE_TEXT) {
    bubble.classList.add("voice");
    text.append(svgIcon(ICONS.voz), document.createTextNode(VOICE_TEXT));
  } else {
    text.textContent = msg.text;
  }
  bubble.append(text, el("span", "sedamBubbleMeta"), el("time", "sedamBubbleTime", formatTime(msg.ts)));
  bubble.title = new Date(msg.ts || 0).toLocaleString("es-MX");
  if (isGeo) {
    bubble.type = "button";
    bubble.classList.add("geo");
    bubble.title += " · Ver en el mapa";
    bubble.onclick = () => flyTo(msg.lat, msg.lon);
  }
  return bubble;
}

function messageNodes() {
  if (!messages.length) return [el("div", "sedamPanelEmpty", "Sin mensajes de la red SEDAM.")];
  const nodes = [];
  let lastDay = null;
  let group = null;
  let prev = null;
  let prevBubble = null;
  let repeat = 1;

  for (const msg of messages) {
    const day = dayKey(msg.ts);
    if (day !== lastDay) {
      nodes.push(el("div", "sedamDay", dayLabel(msg.ts)));
      lastDay = day;
      prev = null;
    }
    const channel = channelLabel(msg);
    const sameSender = prev && prev.from === msg.from && channelLabel(prev) === channel
      && (msg.ts || 0) - (prev.ts || 0) < GROUP_WINDOW_MS;

    // El mismo texto repetido seguido ("Necesito apoyo") se muestra una vez con contador.
    if (sameSender && msg.type !== "geochat" && prev.type !== "geochat" && prev.text === msg.text) {
      repeat += 1;
      prevBubble.querySelector(".sedamBubbleMeta").textContent = `×${repeat}`;
      prevBubble.querySelector(".sedamBubbleTime").textContent = formatTime(msg.ts);
      prevBubble.title += `\n${new Date(msg.ts || 0).toLocaleString("es-MX")}`;
      prev = msg;
      continue;
    }

    if (!sameSender) {
      const name = displayName(msg.from);
      group = el("div", "sedamMsgGroup");
      group.style.setProperty("--sender-hue", String(senderHue(msg.from)));
      const avatar = el("span", "sedamAvatar", senderInitials(name));
      avatar.title = name;
      const column = el("div", "sedamMsgColumn");
      const head = el("div", "sedamMsgHead");
      head.appendChild(el("strong", null, name));
      if (channel) head.appendChild(el("span", `sedamChannel${msg.type === "geochat" ? " geo" : ""}`, channel));
      column.appendChild(head);
      group.append(avatar, column);
      nodes.push(group);
    }
    prevBubble = messageBubble(msg);
    repeat = 1;
    group.querySelector(".sedamMsgColumn").appendChild(prevBubble);
    prev = msg;
  }
  return nodes;
}

function renderPanel() {
  if (!panel) return;
  const link = describeLink();
  const all = link.ok ? [...units.values()] : [...units.values()].filter(isExternal);
  const tracked = all.filter((u) => !isTarget(u.id) && !isWaypoint(u.id));
  // Los radios VIRGULA van en su propia pestaña; "Unidades" queda con SEDAM (y otros externos, p. ej. LoRa).
  const radios = tracked.filter(isVirgulaRadio);
  const own = tracked.filter((u) => !isVirgulaRadio(u));
  const objects = all.filter((u) => (isTarget(u.id) || isWaypoint(u.id)) && !isStale(u));
  const ownPois = ownPoiObjects();

  const collapsed = panel.classList.contains("collapsed");
  const online = own.length + radios.length;
  panel.querySelector(".sedamPanelStatus").textContent = link.ok || online
    ? `${online} ${online === 1 ? "unidad" : "unidades"} en línea${link.ok ? "" : " · sin enlace SEDAM"}`
    : "Sin enlace";
  panel.querySelector(".sedamPanelHeader").title = link.text;
  const unread = panel.querySelector(".sedamPanelUnread");
  unread.textContent = unreadMessages > 99 ? "99+" : String(unreadMessages);
  unread.hidden = unreadMessages === 0;
  unread.title = `${unreadMessages} mensaje(s) sin leer`;
  panel.classList.toggle("offline", !link.ok);
  panel.classList.toggle("hasPanic", panics.size > 0);
  if (toolButton) {
    // Con el panel cerrado, el botón avisa de mensajes sin leer y de pánicos.
    const badge = toolButton.querySelector(".sedamToolBadge");
    badge.textContent = unreadMessages > 99 ? "99+" : String(unreadMessages);
    badge.hidden = unreadMessages === 0;
    toolButton.classList.toggle("hasPanic", panics.size > 0);
    toolButton.title = `SEDAM · ${panel.querySelector(".sedamPanelStatus").textContent}`;
  }
  const counts = { unidades: own.length, radios: radios.length, blancos: objects.length + ownPois.length, mensajes: unreadMessages };
  panel.querySelectorAll(".sedamPanelTab").forEach((tab) => {
    const active = tab.dataset.tab === activeTab;
    tab.classList.toggle("active", active);
    tab.setAttribute("aria-selected", String(active));
    const count = tab.querySelector(".sedamTabCount");
    const value = counts[tab.dataset.tab];
    count.textContent = value > 99 ? "99+" : String(value);
    count.hidden = tab.dataset.tab === "mensajes" ? value === 0 : false;
    count.classList.toggle("alert", tab.dataset.tab === "mensajes" && value > 0);
  });
  if (collapsed) return;

  const body = panel.querySelector(".sedamPanelBody");
  const wasAtBottom = body.scrollHeight - body.scrollTop - body.clientHeight < 24;
  const byName = (a, b) => displayName(a.id).localeCompare(displayName(b.id));
  let rows;
  if (activeTab === "unidades") {
    rows = link.ok || own.length ? own.sort(byName).map(unitRow) : [el("div", "sedamPanelEmpty", `Sin conexión con SEDAM. ${link.text}`)];
  }
  else if (activeTab === "radios") {
    rows = radios.sort(byName).map(unitRow);
  }
  else if (activeTab === "blancos") {
    rows = [
      ...ownPois.sort((a, b) => a.name.localeCompare(b.name)).map(ownPoiRow),
      ...objects.sort(byName).map(unitRow),
    ];
  }
  else rows = messageNodes();

  if (!rows.length) {
    const empty = { blancos: "Sin blancos ni waypoints.", radios: "Sin radios VIRGULA." };
    rows = [el("div", "sedamPanelEmpty", empty[activeTab] || "Sin unidades en línea.")];
  }
  // Al cambiar de pestaña se empieza arriba; en la misma pestaña se respeta donde estaba el operador.
  const scrollTop = body.dataset.tab === activeTab ? body.scrollTop : 0;
  body.dataset.tab = activeTab;
  body.replaceChildren(...rows);
  if (activeTab === "mensajes" && (stickToBottom || wasAtBottom)) body.scrollTop = body.scrollHeight;
  else body.scrollTop = scrollTop;
  stickToBottom = false;
}

export function initSedamLayer(socket) {
  if (!socket) return;
  bridgeSocket = socket;
  buildPanel();
  initPopup();
  renderPanel();
  // Los puntos propios cambian sin eventos de SEDAM (se crean, publican o se mueven): se refresca la lista.
  setInterval(() => {
    if (activeTab === "blancos" && !panel.classList.contains("collapsed")) renderPanel();
  }, OWN_POI_REFRESH_MS);
  setInterval(refreshStaleTargets, 1000);

  socket.on("sedam_bridge_snapshot", handleSnapshot);
  socket.on("sedam_bridge_event", handleEvent);
  socket.on("sedam_bridge_status", handleStatus);
  // Se pide el estado completo al conectar y en cada reconexión.
  socket.on("connect", () => socket.emit("sedam_bridge_subscribe"));
  if (socket.connected) socket.emit("sedam_bridge_subscribe");
}
