// Anuncio centrado en la pantalla; sustituye al alert() del navegador.
// Devuelve una promesa que se cumple cuando el usuario lo cierra.
export function mostrarAnuncio(mensaje, titulo = "Aviso") {
  return new Promise((resolve) => {
    const dialog = document.createElement("dialog");
    dialog.className = "anuncio";
    dialog.setAttribute("role", "alertdialog");
    dialog.setAttribute("aria-labelledby", "anuncioTitulo");
    dialog.setAttribute("aria-describedby", "anuncioMensaje");

    const h = document.createElement("h2");
    h.id = "anuncioTitulo";
    h.className = "anuncioTitulo";
    h.textContent = titulo;

    const p = document.createElement("p");
    p.id = "anuncioMensaje";
    p.className = "anuncioMensaje";
    p.textContent = mensaje;

    const btn = document.createElement("button");
    btn.type = "button";
    btn.className = "btnPrimary";
    btn.textContent = "Aceptar";
    btn.addEventListener("click", () => dialog.close());

    // "close" también se dispara con la tecla Escape.
    dialog.addEventListener("close", () => {
      dialog.remove();
      resolve();
    }, { once: true });

    dialog.append(h, p, btn);
    document.body.appendChild(dialog);
    dialog.showModal();
  });
}
