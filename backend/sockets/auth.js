import jwt from "jsonwebtoken";
import { pool } from "../db.js";
import { JWT_SECRET } from "../config/env.js";

// Mensaje que recibe el cliente en "connect_error" cuando su sesión no sirve: debe volver a entrar.
export const SOCKET_NO_AUTORIZADO = "NO_AUTORIZADO";
// Evento previo a la desconexión cuando vence la sesión de un socket ya conectado.
export const SOCKET_SESION_VENCIDA = "sesion_vencida";
export const SOCKET_OPERACION_RECHAZADA = "operacion_rechazada";

const ROLES_TODAS_LAS_OPERACIONES = new Set(["ADMIN", "CUT"]);

// Identidad real de la cuenta: se lee de la base, no de lo que diga el cliente.
async function loadIdentity(claims) {
  const id = Number(claims?.sub);
  if (!Number.isInteger(id) || id <= 0) return null;
  const tabla = claims.tabla === "personal" ? "personal" : claims.tabla === "usuario" ? "usuario" : null;
  if (!tabla) return null;

  const { rows } = await pool.query(
    tabla === "personal"
      ? `SELECT rol, nombre, apellido, activo FROM personal WHERE id_personal = $1 LIMIT 1`
      : `SELECT rol, nombre, apellido, activo FROM usuario WHERE id_usuario = $1 LIMIT 1`,
    [id]
  );
  if (!rows[0]?.activo) return null;

  return {
    tabla,
    id_personal: tabla === "personal" ? id : null,
    id_usuario: tabla === "usuario" ? id : null,
    rol: String(rows[0].rol || "").toUpperCase(),
    author: [rows[0].nombre, rows[0].apellido].filter(Boolean).join(" ").trim(),
    exp: Number(claims.exp) || null,
  };
}

/** Middleware de Socket.IO: sin un token de sesión válido (handshake.auth.token) no hay conexión. */
export async function authenticateSocket(socket, next) {
  let claims;
  try {
    claims = jwt.verify(String(socket.handshake?.auth?.token || ""), JWT_SECRET);
  } catch {
    return next(new Error(SOCKET_NO_AUTORIZADO));
  }

  let identity;
  try {
    identity = await loadIdentity(claims);
  } catch (err) {
    console.error("[SOCKET] No se pudo validar la sesión:", err.message);
    // Falla pasajera de la base: se corta el transporte para que el cliente reintente solo. Un
    // rechazo aquí lo dejaría desconectado, porque Socket.IO no reintenta después de un rechazo.
    socket.conn.close();
    return undefined;
  }

  if (!identity) return next(new Error(SOCKET_NO_AUTORIZADO));
  socket.user = identity;
  return next();
}

/** Cierra el socket cuando vence el token con el que se conectó. */
export function disconnectOnExpiry(socket) {
  const exp = socket.user?.exp;
  if (!exp) return;
  const timer = setTimeout(() => {
    socket.emit(SOCKET_SESION_VENCIDA);
    socket.disconnect(true);
  }, Math.max(0, exp * 1000 - Date.now()));
  socket.on("disconnect", () => clearTimeout(timer));
}

export function readOperationId(payload) {
  const raw = payload !== null && typeof payload === "object" ? payload.id_operacion : payload;
  const id = Number(raw);
  return Number.isInteger(id) && id > 0 ? id : null;
}

/** ADMIN y CUT entran a cualquier operación; CET y CELL solo a las que tienen asignadas. */
export async function canJoinOperation(user, idOperacion) {
  const { rows } = ROLES_TODAS_LAS_OPERACIONES.has(user.rol)
    ? await pool.query(`SELECT 1 FROM operacion WHERE id_operacion = $1 LIMIT 1`, [idOperacion])
    : await pool.query(
      `SELECT 1
         FROM asignacion_operacion_personal
        WHERE id_operacion = $1 AND id_personal = $2 AND estado_asignacion NOT IN ('LIBERADO')
        LIMIT 1`,
      [idOperacion, user.id_personal]
    );
  return rows.length > 0;
}

/**
 * Middleware de paquetes: autoriza join_operacion antes de ejecutarlo. Los clientes mandan otros
 * eventos justo después de join_operacion sin esperar respuesta, así que esperan a que termine.
 */
export function operationGate(socket) {
  let pendingJoin = null;

  return async ([event, payload], next) => {
    if (payload === null) return; // los manejadores leen propiedades del payload

    if (event === "join_operacion") {
      const idOperacion = readOperationId(payload);
      pendingJoin = (async () => {
        try {
          if (idOperacion && (await canJoinOperation(socket.user, idOperacion))) return true;
        } catch (err) {
          console.error("[SOCKET] No se pudo autorizar join_operacion:", err.message);
          socket.conn.close(); // el cliente reconecta y lo vuelve a intentar
          return false;
        }
        console.warn(`[SOCKET] join_operacion rechazado: operación ${idOperacion} [${socket.user.rol}]`);
        socket.emit(SOCKET_OPERACION_RECHAZADA, { id_operacion: idOperacion });
        return false;
      })();
      if (await pendingJoin) next();
      return;
    }

    if (pendingJoin) await pendingJoin;
    next();
  };
}
