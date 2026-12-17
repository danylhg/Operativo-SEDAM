import { pool } from "../db.js";

// Historial de posiciones de las unidades y radios que llegan por el Bridge SEDAM (OWNPOS, RADIOPOS)
// y de las ubicaciones externas (VIRGULA/LoRa por AMQP o TCP). El archivo de estado del Bridge ya no
// las guarda: solo vive aquí, para el historial.

let schemaReady = null;

export function ensureSedamTrackingSchema() {
  if (!schemaReady) {
    schemaReady = pool.query(`
      CREATE TABLE IF NOT EXISTS tracking_sedam (
        id_tracking BIGSERIAL PRIMARY KEY,
        id_unidad TEXT NOT NULL,
        nombre TEXT,
        proveedor TEXT NOT NULL DEFAULT 'SEDAM',
        sesion TEXT,
        latitud DOUBLE PRECISION NOT NULL,
        longitud DOUBLE PRECISION NOT NULL,
        rumbo_grados DOUBLE PRECISION,
        velocidad DOUBLE PRECISION,
        fecha_reporte TIMESTAMPTZ NOT NULL DEFAULT NOW(),
        fecha_recepcion TIMESTAMPTZ NOT NULL DEFAULT NOW(),
        CONSTRAINT chk_ts_latitud CHECK (latitud BETWEEN -90 AND 90),
        CONSTRAINT chk_ts_longitud CHECK (longitud BETWEEN -180 AND 180)
      );

      CREATE INDEX IF NOT EXISTS idx_tracking_sedam_unidad_fecha
        ON tracking_sedam(id_unidad, fecha_reporte DESC);

      CREATE INDEX IF NOT EXISTS idx_tracking_sedam_fecha
        ON tracking_sedam(fecha_reporte DESC);
    `).catch((error) => {
      schemaReady = null;
      throw error;
    });
  }
  return schemaReady;
}

const finiteOrNull = (value) => (Number.isFinite(value) ? value : null);

/**
 * Guarda una posición. Es "best effort": un fallo de BD no debe detener el Bridge.
 * event: { id, name, provider, session, lat, lon, course, speed, trackDate }
 */
export async function saveSedamPosition(event, log = console) {
  try {
    await ensureSedamTrackingSchema();
    const reportedAt = Date.parse(event.trackDate);
    await pool.query(
      `INSERT INTO tracking_sedam
         (id_unidad, nombre, proveedor, sesion, latitud, longitud, rumbo_grados, velocidad, fecha_reporte)
       VALUES ($1, $2, $3, $4, $5, $6, $7, $8, COALESCE($9::timestamptz, NOW()))`,
      [
        String(event.id),
        event.name || null,
        event.provider || "SEDAM",
        event.session || null,
        event.lat,
        event.lon,
        finiteOrNull(event.course),
        finiteOrNull(event.speed),
        Number.isFinite(reportedAt) ? new Date(reportedAt).toISOString() : null,
      ],
    );
  } catch (error) {
    log.warn(`[tracking_sedam] No se pudo guardar la posición de ${event.id}: ${error.message}`);
  }
}
