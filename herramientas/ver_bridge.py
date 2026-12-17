#!/usr/bin/env python3
"""
Muestra en vivo lo que recibe el Bridge SEDAM de la API (puerto 5910), con el mismo formato que
escucha_upstream.py. No abre el puerto (lo tiene la API): lee el log del contenedor de Docker.

Uso (desde la carpeta herramientas):
    py -X utf8 ver_bridge.py            # desde ahora
    py -X utf8 ver_bridge.py 30m        # incluye lo de los últimos 30 minutos
Ctrl+C para terminar (muestra el resumen).
"""
import os
import re
import subprocess
import sys
from collections import Counter
from datetime import datetime, timezone

DESDE = sys.argv[1] if len(sys.argv) > 1 else '1s'
CARPETA = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), 'docker')
COMANDO = ['docker', 'compose', '--env-file', '.env.docker', 'logs', '-f', '--timestamps',
           '--no-log-prefix', '--since', DESDE, 'api']

conteo = Counter()

# "2026-11-17T20:45:26.123456789Z texto"
LINEA = re.compile(r'^(\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d)\S*\s(.*)$')
PATRONES = [
    (re.compile(r'^Socket Server \*:(\d+)'), 'escuchando'),
    (re.compile(r'^New client socket tcp (.+)'), 'conectado'),
    (re.compile(r'^Client socket tcp closed (.+)'), 'desconectado'),
    (re.compile(r'^Error\(client socket tcp\): (.+)'), 'error'),
    (re.compile(r'^RX IMPORTANT \[(.*?)\] :(.*)'), 'rx'),
    (re.compile(r'^\[BRIDGE\]\[\?\?\?\] (.*)'), 'raro'),
    (re.compile(r'^TX \[(?:consola|auto)\] (?:\[:\])?(.*?)\[:\](.*)'), 'tx'),
    (re.compile(r'^\[:\](.*?)\[:\](.*)'), 'tx'),
    (re.compile(r'^\[BRIDGE SEDAM\] (.*)'), 'aviso'),
]


def hora(iso):
    utc = datetime.strptime(iso, '%Y-%m-%dT%H:%M:%S').replace(tzinfo=timezone.utc)
    return utc.astimezone().strftime('%H:%M:%S')


def detalle(mensaje):
    campos = mensaje.split(',')
    return campos[0], ', '.join(campos[1:7]) + (' …' if len(campos) > 7 else '')


def mostrar(t, linea):
    for patron, tipo in PATRONES:
        m = patron.match(linea)
        if not m:
            continue
        if tipo == 'escuchando':
            print(f'[{t}] La API escucha en el puerto {m[1]}. Esperando al servidor intermedio…')
        elif tipo == 'conectado':
            print(f'[{t}] ✅ CONECTADO el servidor intermedio desde {m[1]}')
        elif tipo == 'desconectado':
            print(f'[{t}] ❌ DESCONECTADO {m[1]}')
        elif tipo == 'error':
            print(f'[{t}] Error de conexión: {m[1]}')
        elif tipo == 'rx':
            nombre, resto = detalle(m[2])
            conteo[nombre] += 1
            print(f'[{t}] 📥 {nombre:<12} sesión={m[1]}  {resto}')
        elif tipo == 'raro':
            print(f'[{t}] ⚠️  Formato inesperado: {m[1]}')
        elif tipo == 'tx':
            nombre, resto = detalle(m[2])
            print(f'[{t}] 📤 {nombre:<12} sesión={m[1]}  {resto}')
        elif tipo == 'aviso':
            print(f'[{t}] ℹ️  {m[1]}')
        return


def resumen():
    if conteo:
        print('\nResumen de tramas recibidas:')
        for tipo, n in conteo.most_common():
            print(f'  {tipo:<12} {n}')
    else:
        print('\nNo llegó ninguna trama.')


def main():
    print(f'[{datetime.now():%H:%M:%S}] Leyendo el Bridge SEDAM de la API (Ctrl+C para terminar)…\n')
    try:
        proceso = subprocess.Popen(COMANDO, cwd=CARPETA, stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
                                   text=True, encoding='utf-8', errors='replace')
    except FileNotFoundError:
        print('No se encontró docker. ¿Está abierto Docker Desktop?')
        sys.exit(1)
    try:
        for linea in proceso.stdout:
            m = LINEA.match(linea.rstrip('\n'))
            if m:
                mostrar(hora(m[1]), m[2].strip())
            elif linea.strip():
                print(linea.rstrip())  # errores de docker (API apagada, etc.)
    except KeyboardInterrupt:
        pass
    finally:
        proceso.terminate()
        resumen()


if __name__ == '__main__':
    main()
