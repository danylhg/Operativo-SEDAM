"""
Gateway de prueba: radio → texto → chat de Operaciones.

Escucha el micrófono (o, más adelante, el cable AIOC/Digirig conectado a la
radio fija), detecta cada transmisión por nivel de audio, la transcribe con
Whisper en español sin internet y la publica en el chat de una operación.

Uso:
  python radio_chat.py --listar           # muestra micrófonos disponibles
  python radio_chat.py --calibrar         # muestra el nivel de audio en vivo
  python radio_chat.py --sin-chat         # solo transcribe en consola
  python radio_chat.py                    # transcribe y publica en el chat

La configuración (usuario, operación, umbral, etc.) se lee de .env en esta
misma carpeta; ver .env.example.
"""

import argparse
import os
import re
import queue
import sys
import threading
import time
import wave
from collections import deque
from datetime import datetime
from pathlib import Path

import numpy as np
import requests
import sounddevice as sd

BASE = Path(__file__).resolve().parent
GRABACIONES = BASE / "grabaciones"

FRECUENCIA = 16000          # Whisper trabaja a 16 kHz
BLOQUE_MS = 30              # tamaño de cada bloque de análisis
PREVIO_S = 0.4              # audio que se conserva antes de detectar voz
SILENCIO_FIN_S = 1.0        # silencio que marca el fin de la transmisión
DURACION_MIN_S = 0.6        # transmisiones más cortas se descartan
DURACION_MAX_S = 30.0       # corte de seguridad

# Frases que Whisper inventa cuando solo hay ruido.
ALUCINACIONES = (
    "amara.org", "subtítulos", "subtitulos", "gracias por ver", "suscríbete",
    "suscribete", "¡gracias!", "gracias.",
)


def cargar_env():
    archivo = BASE / ".env"
    if not archivo.exists():
        return
    for linea in archivo.read_text(encoding="utf-8").splitlines():
        linea = linea.strip()
        if not linea or linea.startswith("#") or "=" not in linea:
            continue
        clave, valor = linea.split("=", 1)
        os.environ.setdefault(clave.strip(), valor.strip())


def cfg(nombre, defecto=None):
    valor = os.environ.get(nombre, "")
    return valor if valor != "" else defecto


# ---------------------------------------------------------------- API / chat
class ChatOperaciones:
    def __init__(self, url, usuario, password, id_operacion):
        # Solo se habla con la API por HTTPS, verificando su certificado con la CA del sistema.
        self.url = re.sub(r"^http://", "https://", url.rstrip("/"), flags=re.I)
        if not self.url.lower().startswith("https://"):
            raise RuntimeError("API_URL debe empezar con https://")
        ca = cfg("API_CA", str(Path(__file__).resolve().parents[2] / "certs" / "ca.crt"))
        if not Path(ca).is_file():
            raise RuntimeError(f"No se encontró la CA del sistema ({ca}); define API_CA en .env")
        self.sesion = requests.Session()
        self.sesion.verify = ca
        self.usuario = usuario
        self.password = password
        self.id_operacion = id_operacion
        self.token = None

    def login(self):
        r = self.sesion.post(f"{self.url}/auth/login",
                             json={"username": self.usuario, "password": self.password},
                             timeout=10)
        datos = r.json() if r.content else {}
        if r.status_code != 200 or not datos.get("token"):
            raise RuntimeError(f"No se pudo iniciar sesión: {datos.get('mensaje', r.status_code)}")
        self.token = datos["token"]

    def enviar(self, texto):
        if not self.token:
            self.login()
        for intento in range(2):
            r = self.sesion.post(
                f"{self.url}/ops/{self.id_operacion}/chat/messages",
                json={"contenido": texto, "tipo_mensaje": "NORMAL", "destinatario_rol": "GLOBAL"},
                headers={"Authorization": f"Bearer {self.token}"},
                timeout=10,
            )
            if r.status_code == 401 and intento == 0:
                self.login()          # el token venció: se renueva una vez
                continue
            if r.status_code >= 300:
                datos = r.json() if r.content else {}
                raise RuntimeError(f"El chat rechazó el mensaje: {datos.get('mensaje', r.status_code)}")
            return


# ------------------------------------------------------------ utilidades audio
def nivel(bloque):
    """Nivel RMS en escala 0–1000 para que el umbral sea fácil de ajustar."""
    return float(np.sqrt(np.mean(np.square(bloque, dtype=np.float64)))) * 1000


def guardar_wav(audio, ruta):
    datos = np.clip(audio, -1, 1)
    with wave.open(str(ruta), "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(FRECUENCIA)
        w.writeframes((datos * 32767).astype(np.int16).tobytes())


def listar():
    print(sd.query_devices())
    print("\nUsa el número de la izquierda en DISPOSITIVO= dentro de .env "
          "(solo los que tienen entradas > 0).")


def calibrar(dispositivo):
    print("Nivel de audio en vivo (Ctrl+C para salir).")
    print("Anota el nivel en silencio y el nivel cuando suena la radio; "
          "pon UMBRAL= un poco arriba del silencio.\n")
    muestras = int(FRECUENCIA * BLOQUE_MS / 1000)
    with sd.InputStream(samplerate=FRECUENCIA, channels=1, dtype="float32",
                        blocksize=muestras, device=dispositivo) as flujo:
        while True:
            bloque, _ = flujo.read(muestras)
            n = nivel(bloque[:, 0])
            barra = "#" * min(60, int(n / 2))
            print(f"\r{n:7.1f} |{barra:<60}|", end="", flush=True)


# ------------------------------------------------------------- transcripción
def hilo_transcriptor(cola, modelo, vocabulario, chat):
    while True:
        audio, inicio = cola.get()
        if audio is None:
            return
        ruta = GRABACIONES / f"radio_{inicio:%Y%m%d_%H%M%S}.wav"
        guardar_wav(audio, ruta)
        t0 = time.time()
        segmentos, _ = modelo.transcribe(
            audio, language="es", beam_size=int(cfg("BEAM", "1")),
            # El filtro de voz de Whisper descarta el audio de radio (banda angosta);
            # la detección por nivel de escuchar() ya separa las transmisiones.
            vad_filter=cfg("FILTRO_VOZ", "0") == "1",
            initial_prompt=vocabulario or None,
        )
        texto = " ".join(s.text.strip() for s in segmentos).strip()
        demora = time.time() - t0
        if not texto or any(f in texto.lower() for f in ALUCINACIONES) and len(texto) < 60:
            print(f"[{inicio:%H:%M:%S}] (sin voz reconocible, {ruta.name})")
            continue
        print(f"[{inicio:%H:%M:%S}] {texto}   ({demora:.1f}s, {ruta.name})")
        if chat:
            try:
                chat.enviar(texto)
                print("            → enviado al chat")
            except Exception as e:  # noqa: BLE001 — se informa y se sigue escuchando
                print(f"            → ERROR al enviar: {e}")


def escuchar(dispositivo, umbral, cola):
    muestras = int(FRECUENCIA * BLOQUE_MS / 1000)
    previo = deque(maxlen=int(PREVIO_S * 1000 / BLOQUE_MS))
    bloques_fin = int(SILENCIO_FIN_S * 1000 / BLOQUE_MS)
    bloques_max = int(DURACION_MAX_S * 1000 / BLOQUE_MS)
    grabando, actual, silencio, activos, inicio = False, [], 0, 0, None

    print(f"Escuchando (umbral {umbral}). Habla por la otra radio. Ctrl+C para salir.\n")
    with sd.InputStream(samplerate=FRECUENCIA, channels=1, dtype="float32",
                        blocksize=muestras, device=dispositivo) as flujo:
        while True:
            bloque, _ = flujo.read(muestras)
            bloque = bloque[:, 0].copy()
            fuerte = nivel(bloque) >= umbral

            if not grabando:
                previo.append(bloque)
                activos = activos + 1 if fuerte else 0
                if activos >= 3:   # ~90 ms seguidos sobre el umbral
                    grabando, actual, silencio = True, list(previo), 0
                    inicio = datetime.now()
                    print(f"[{inicio:%H:%M:%S}] ● transmisión detectada...")
                continue

            actual.append(bloque)
            silencio = 0 if fuerte else silencio + 1
            if silencio >= bloques_fin or len(actual) >= bloques_max:
                audio = np.concatenate(actual)
                if len(audio) / FRECUENCIA >= DURACION_MIN_S:
                    cola.put((audio, inicio))
                grabando, activos = False, 0
                previo.clear()


def main():
    cargar_env()
    p = argparse.ArgumentParser(description="Radio → texto → chat de Operaciones")
    p.add_argument("--listar", action="store_true", help="muestra los micrófonos")
    p.add_argument("--calibrar", action="store_true", help="muestra el nivel de audio en vivo")
    p.add_argument("--sin-chat", action="store_true", help="solo transcribe en consola")
    a = p.parse_args()

    disp = cfg("DISPOSITIVO")
    dispositivo = int(disp) if disp and disp.isdigit() else disp

    if a.listar:
        return listar()
    if a.calibrar:
        try:
            return calibrar(dispositivo)
        except KeyboardInterrupt:
            return print()

    chat = None
    if not a.sin_chat:
        faltan = [n for n in ("API_URL", "USUARIO", "PASSWORD", "OPERACION") if not cfg(n)]
        if faltan:
            sys.exit(f"Faltan datos en .env: {', '.join(faltan)} (o usa --sin-chat)")
        chat = ChatOperaciones(cfg("API_URL"), cfg("USUARIO"), cfg("PASSWORD"), cfg("OPERACION"))
        chat.login()
        print(f"Sesión iniciada; los mensajes irán a la operación {cfg('OPERACION')}.")

    from faster_whisper import WhisperModel
    nombre_modelo = cfg("MODELO", "small")
    print(f"Cargando modelo Whisper '{nombre_modelo}' (la primera vez se descarga)...")
    modelo = WhisperModel(nombre_modelo, device="cpu", compute_type="int8")

    GRABACIONES.mkdir(exist_ok=True)
    cola = queue.Queue()
    threading.Thread(target=hilo_transcriptor, daemon=True,
                     args=(cola, modelo, cfg("VOCABULARIO", ""), chat)).start()
    try:
        escuchar(dispositivo, float(cfg("UMBRAL", "20")), cola)
    except KeyboardInterrupt:
        print("\nDetenido.")


if __name__ == "__main__":
    main()
