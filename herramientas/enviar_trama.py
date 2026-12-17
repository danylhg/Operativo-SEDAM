#!/usr/bin/env python3
"""
Manda tramas a mano HACIA ABAJO (al servidor intermedio, que las entrega al SEDAM y a sus apps)
por el Bridge de la API, igual que escribir en escucha_upstream.py.

Uso (desde la carpeta herramientas, con la API levantada):
    py -X utf8 enviar_trama.py
        → escriba una trama por línea y Enter; "salir" para terminar.
    py -X utf8 enviar_trama.py "[:]481 SEDAMBRIGIM1 SEDAMBRIGIM1[:]MSGTXT,999,ALL,hola desde arriba"
        → manda solo esa trama.

La trama sale TAL CUAL (con el id que usted escriba). Para ver lo que llega de vuelta, use
ver_bridge.py en otra ventana.
"""
import os
import subprocess
import sys

CARPETA = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), 'docker')
comando = ['docker', 'compose', '--env-file', '.env.docker', 'exec']
if len(sys.argv) > 1:
    comando += ['-T', 'api', 'node', 'scripts/consola-bridge.js', ' '.join(sys.argv[1:])]
else:
    comando += ['api', 'node', 'scripts/consola-bridge.js']

try:
    sys.exit(subprocess.call(comando, cwd=CARPETA))
except FileNotFoundError:
    print('No se encontró docker. ¿Está abierto Docker Desktop?')
    sys.exit(1)
except KeyboardInterrupt:
    pass
