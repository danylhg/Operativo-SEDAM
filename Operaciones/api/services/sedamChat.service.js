/**
 * Enlace entre el chat de la operación y el chat de la red SEDAM.
 * sedamBridge registra aquí cómo transmitir; las rutas del chat avisan de cada mensaje nuevo.
 * Así las rutas no dependen de que la red SEDAM esté configurada.
 */

let handler = null;

export function setSedamChatHandler(fn) {
  handler = typeof fn === "function" ? fn : null;
}

/** Mensaje recién guardado en el chat de la operación (fila de mensaje_chat con autor_nombre). */
export function forwardChatMessageToSedam(message) {
  if (!handler || !message) return;
  try {
    handler(message);
  } catch (err) {
    console.warn(`[CHAT SEDAM] No se pudo transmitir el mensaje ${message.id_mensaje}: ${err.message}`);
  }
}
