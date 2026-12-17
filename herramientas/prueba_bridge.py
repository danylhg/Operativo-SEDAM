#!/usr/bin/env python3
"""
Prueba del Bridge SEDAM de la API de Operaciones (puerto 5910).

Es el espejo de escucha_upstream.py: aquel ESPERA al servidor intermedio; este SE HACE PASAR por
el servidor intermedio (o por el Bridge SEDAM), se conecta a la API y:
  - muestra cada trama que la API manda hacia abajo (SESSION_IN, WAYPOINTPOS, TRACKPOS, MSGTXT...).
  - manda a la API lo que se escriba (una trama por línea), como si llegara de la red SEDAM.
Solo usa la librería estándar de Python 3 (sin internet).

Uso:
    py -X utf8 prueba_bridge.py                     # API en esta PC, puerto 5910
    py -X utf8 prueba_bridge.py 10.10.45.40 5910    # API en otra PC

Mientras corre:
    481 SEDAMBRIGIM1 SEDAMBRIGIM1[:]OWNPOS,723,19.0451,-95.9722,3,0.0,0
    [:]481 SEDAMBRIGIM1 SEDAMBRIGIM1[:]MSGTXT,723,ALL,hola desde la red
    demo     manda una unidad y un blanco de prueba (id 999, no es de ningún equipo real)
    limpiar  quita del mapa lo que dejó "demo"
    salir    termina (o Ctrl+C)

Para ver lo que la API hizo con cada trama:
    (en la carpeta docker) docker compose --env-file .env.docker logs -f --since 1m api
"""
import socket
import sys
import threading
import time
from collections import Counter
from datetime import datetime

HOST = sys.argv[1] if len(sys.argv) > 1 else '127.0.0.1'
PORT = int(sys.argv[2]) if len(sys.argv) > 2 else 5910
SESION = '481 SEDAMBRIGIM1 SEDAMBRIGIM1'

# Id 999: no es de ningún equipo real, así la prueba no le cambia el nombre ni la posición a nadie.
DEMO = [
    f'{SESION}[:]OWNPOS,999,19.0451,-95.9722,3,0.0,0',
    f'{SESION}[:]ID_ALIAS,999,PRUEBA',
    f'{SESION}[:]TRACKPOS,999,001,SUGP-----------,BLANCO PRUEBA,19.0515,-95.9756,0,90.0,5.0',
]
# Quita del mapa lo que dejó "demo".
LIMPIAR = [
    f'{SESION}[:]TRACKPOS,999,001,SUGP-----------,BLANCO PRUEBA,0,0,0,0,0',
    f'{SESION}[:]SESSION_OUT,999',
]

conteo = Counter()
conexion = None
lock = threading.Lock()


def ahora():
    return datetime.now().strftime('%H:%M:%S')


def describir(linea):
    """'[:]SESION[:]OWNPOS,900,...[:]ID_ALIAS,900,X' -> ('SESION', [mensajes])."""
    partes = linea.split('[:]')
    if linea.startswith('[:]'):
        partes = partes[1:]
    if len(partes) < 2:
        return None, []
    return partes[0], [m for m in partes[1:] if m]


def mostrar(linea):
    sesion, mensajes = describir(linea)
    if sesion is None:
        print(f'[{ahora()}] ⚠️  Formato inesperado: {linea}')
        return
    for mensaje in mensajes:
        campos = mensaje.split(',')
        tipo = campos[0]
        conteo[tipo] += 1
        detalle = ', '.join(campos[1:7]) + (' …' if len(campos) > 7 else '')
        print(f'[{ahora()}] 📥 {tipo:<12} sesión={sesion}  {detalle}')


def recibir():
    """Se conecta a la API y muestra lo que manda; si se cae, reintenta cada 3 s."""
    global conexion
    while True:
        try:
            s = socket.create_connection((HOST, PORT), timeout=5)
        except OSError as e:
            print(f'[{ahora()}] ⏳ Sin conexión con {HOST}:{PORT} ({e}); reintentando en 3 s…')
            time.sleep(3)
            continue
        s.settimeout(None)
        with lock:
            conexion = s
        print(f'[{ahora()}] ✅ CONECTADO a la API {HOST}:{PORT}')
        pendiente = ''
        try:
            while True:
                datos = s.recv(65536)
                if not datos:
                    break
                pendiente += datos.decode('utf-8', 'replace')
                *lineas, pendiente = pendiente.split('\n')
                for linea in lineas:
                    if linea.strip():
                        mostrar(linea.strip())
        except OSError as e:
            print(f'[{ahora()}] Error de conexión: {e}')
        finally:
            with lock:
                conexion = None
            s.close()
            print(f'[{ahora()}] ❌ DESCONECTADO de la API; reintentando en 3 s…')
            time.sleep(3)


def enviar(linea):
    with lock:
        s = conexion
    if s is None:
        print('   (no hay conexión con la API, no se envió)')
        return
    s.sendall((linea + '\n').encode('utf-8'))
    print(f'[{ahora()}] 📤 Enviado a la API: {linea}')


def resumen():
    if conteo:
        print('\nResumen de tramas recibidas de la API:')
        for tipo, n in conteo.most_common():
            print(f'  {tipo:<12} {n}')
    else:
        print('\nLa API no mandó ninguna trama (¿SEDAM_BRIDGE_ID vacío?).')


def main():
    print(f'[{ahora()}] Conectando a la API {HOST}:{PORT} como si fuera el servidor intermedio…')
    print('Escriba una trama y Enter para mandarla a la API, "demo" para tramas de prueba, "limpiar" para quitarlas, o "salir".\n')
    threading.Thread(target=recibir, daemon=True).start()
    try:
        for linea in sys.stdin:
            linea = linea.strip()
            if linea.lower() == 'salir':
                break
            if linea.lower() in ('demo', 'limpiar'):
                for trama in DEMO if linea.lower() == 'demo' else LIMPIAR:
                    enviar(trama)
                    time.sleep(0.3)
                continue
            if linea:
                enviar(linea)
        else:
            # Sin teclado (stdin cerrado): seguir mostrando hasta Ctrl+C.
            threading.Event().wait()
    except KeyboardInterrupt:
        pass
    finally:
        resumen()


if __name__ == '__main__':
    main()
