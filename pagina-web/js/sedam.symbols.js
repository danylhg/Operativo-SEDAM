// Waypoints y blancos con el mismo aspecto que SEDAM Móvil (sedam-web-system: milSymbolFactory.js
// y MapMarkers.jsx), para que en el dashboard y el historial se vean igual que en SEDAM:
//  - símbolo milsymbol de tamaño 60 dibujado en un cuadro de 60x60 px centrado en la posición;
//  - siempre con la flecha de dirección de milsymbol (el rumbo, o 0 si no tiene) y la velocidad;
//  - waypoints (SIDC "G...") en un solo color según su identidad;
//  - blancos con rumbo distinto de 0: línea punteada de 80 m hacia el rumbo, del color de su identidad.
// Los mapas de Android (map.html) repiten estas mismas reglas.

export const SEDAM_SYMBOL_PX = 60;
export const SEDAM_VECTOR_METERS = 80;
// SEDAM deja de mostrar un blanco ajeno si no se actualiza en este tiempo (sus dueños lo reenvían cada ~2 s).
export const SEDAM_REMOTE_TARGET_STALE_MS = 10_000;

const WAYPOINT_COLORS = { F: "#3b82f6", H: "#ef4444", N: "#22c55e", U: "#eab308" };
const VECTOR_COLORS = { F: "#3b82f6", H: "#ef4444", N: "#22c55e" };
const VECTOR_COLOR_OTHER = "#a855f7";
const EARTH_RADIUS_M = 6371000;

const symbolCache = new Map();

export const isSedamPointSidc = (sidc) => /^[SG]/i.test(String(sidc || ""));

/** Canvas del símbolo como lo dibuja SEDAM, o null si milsymbol no lo reconoce. */
export function sedamSymbolCanvas(sidc, heading, speed) {
  const code = String(sidc || "").toUpperCase();
  if (!code || typeof ms === "undefined" || typeof ms.Symbol !== "function") return null;
  const direction = Number.isFinite(Number(heading)) ? Number(heading) : 0;
  const velocity = Number.isFinite(Number(speed)) ? Number(speed) : 0;
  const key = `${code}|${direction}|${velocity}`;
  if (symbolCache.has(key)) return symbolCache.get(key);

  const options = { size: SEDAM_SYMBOL_PX, direction, speed: velocity, uniqueDesignation: "" };
  if (code.startsWith("G")) options.monoColor = WAYPOINT_COLORS[code.charAt(1)] || WAYPOINT_COLORS.U;
  let canvas = null;
  try {
    const symbol = new ms.Symbol(code, options);
    canvas = symbol.isValid?.() === false ? null : symbol.asCanvas();
    // Punto del símbolo que corresponde a la posición real, como fracción del lienzo.
    // La flecha de rumbo alarga el lienzo y lo descentra respecto a ese punto.
    const size = symbol.getSize?.();
    const anchor = symbol.getAnchor?.();
    if (canvas && size?.width && size?.height && anchor) {
      canvas.sedamAnchor = { x: anchor.x / size.width, y: anchor.y / size.height };
    }
  } catch (err) {
    console.warn("[SEDAM] Símbolo inválido:", code, err);
  }
  if (symbolCache.size > 500) symbolCache.clear();
  symbolCache.set(key, canvas);
  return canvas;
}

/** Vista previa del selector (createMilSymbolPreview de SEDAM): mismos colores, sin flecha. */
export function sedamPreviewCanvas(sidc, size = SEDAM_SYMBOL_PX) {
  const code = String(sidc || "").toUpperCase();
  if (!code || typeof ms === "undefined" || typeof ms.Symbol !== "function") return null;
  const options = { size };
  if (code.startsWith("G")) options.monoColor = WAYPOINT_COLORS[code.charAt(1)] || WAYPOINT_COLORS.U;
  try {
    return new ms.Symbol(code, options).asCanvas();
  } catch (err) {
    console.warn("[SEDAM] Símbolo inválido:", code, err);
    return null;
  }
}

/**
 * Opciones de billboard Cesium para el cuadro de 60x60 px. Como el <img> de SEDAM, el símbolo cabe
 * en el cuadro sin deformarse (milsymbol no lo hace cuadrado: la flecha lo alarga).
 */
export function sedamBillboard(image) {
  const width = image?.width || SEDAM_SYMBOL_PX;
  const height = image?.height || SEDAM_SYMBOL_PX;
  const scale = SEDAM_SYMBOL_PX / Math.max(width, height, 1);
  return {
    image,
    width: width * scale,
    height: height * scale,
    pixelOffset: sedamAnchorOffset(image, width * scale, height * scale),
    verticalOrigin: Cesium.VerticalOrigin.CENTER,
    horizontalOrigin: Cesium.HorizontalOrigin.CENTER,
    heightReference: Cesium.HeightReference.CLAMP_TO_GROUND,
    disableDepthTestDistance: Number.POSITIVE_INFINITY,
  };
}

/**
 * Cambia el símbolo de un billboard ya creado. El ancho y alto se recalculan con la imagen nueva:
 * el lienzo de milsymbol cambia de proporción con el rumbo (la flecha lo alarga hacia un lado) y,
 * si se conserva el tamaño anterior, Cesium estira el símbolo.
 */
export function setSedamBillboardImage(billboard, image) {
  if (!billboard || !image) return;
  const { width, height, pixelOffset } = sedamBillboard(image);
  billboard.image = image;
  billboard.width = width;
  billboard.height = height;
  billboard.pixelOffset = pixelOffset;
}

/**
 * Desplaza el símbolo para que su punto de anclaje (no el centro del lienzo) quede sobre la
 * posición. Si no, al acercar o alejar el mapa el blanco parece deslizarse sobre el terreno.
 */
function sedamAnchorOffset(image, displayWidth, displayHeight) {
  const anchor = image?.sedamAnchor;
  if (!anchor) return Cesium.Cartesian2.ZERO;
  return new Cesium.Cartesian2((0.5 - anchor.x) * displayWidth, (0.5 - anchor.y) * displayHeight);
}

/** Desplazamiento del nombre: justo debajo del cuadro del símbolo. */
// Con la imagen se tiene en cuenta el desplazamiento de anclaje del símbolo.
export const sedamLabelOffset = (image) => {
  const shift = image && typeof image !== "string" ? sedamBillboard(image).pixelOffset.y : 0;
  return new Cesium.Cartesian2(0, SEDAM_SYMBOL_PX / 2 + 10 + shift);
};

/** El vector de rumbo solo se dibuja en blancos con rumbo distinto de 0, como en SEDAM. */
export function sedamHasVector(sidc, heading) {
  const value = Number(heading);
  return String(sidc || "").toUpperCase().startsWith("S") && Number.isFinite(value) && value !== 0;
}

/** Material punteado del vector (en SEDAM: grosor 2, opacidad 0.85, guiones "6 4"). */
export function sedamVectorMaterial(sidc) {
  const color = VECTOR_COLORS[String(sidc || "").toUpperCase().charAt(1)] || VECTOR_COLOR_OTHER;
  return new Cesium.PolylineDashMaterialProperty({
    color: Cesium.Color.fromCssColorString(color).withAlpha(0.85),
    dashLength: 10,
    dashPattern: 0xffc0,
  });
}

export function sedamDestinationPoint(lat, lng, bearingDeg, distanceMeters) {
  const brng = (bearingDeg * Math.PI) / 180;
  const lat1 = (lat * Math.PI) / 180;
  const lng1 = (lng * Math.PI) / 180;
  const d = distanceMeters / EARTH_RADIUS_M;
  const lat2 = Math.asin(Math.sin(lat1) * Math.cos(d) + Math.cos(lat1) * Math.sin(d) * Math.cos(brng));
  const lng2 = lng1 + Math.atan2(
    Math.sin(brng) * Math.sin(d) * Math.cos(lat1),
    Math.cos(d) - Math.sin(lat1) * Math.sin(lat2)
  );
  return { lat: (lat2 * 180) / Math.PI, lng: (lng2 * 180) / Math.PI };
}

/** Los dos extremos del vector de 80 m desde (lat, lng) hacia el rumbo. */
export function sedamVectorPositions(lat, lng, heading) {
  const end = sedamDestinationPoint(lat, lng, Number(heading), SEDAM_VECTOR_METERS);
  return Cesium.Cartesian3.fromDegreesArray([lng, lat, end.lng, end.lat]);
}
