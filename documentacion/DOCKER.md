# Ejecutar Operaciones con Docker

> Los comandos `docker compose` se ejecutan dentro de la carpeta `docker/`.

Este entorno inicia PostgreSQL y la API. La API también sirve los archivos web, por lo que la pantalla de inicio queda disponible en `https://localhost:3001/login.html`.

## Producción (instalación vacía)

`compose.prod.yaml` levanta un entorno aparte del de desarrollo (proyecto `operaciones-prod`, con
sus propios volúmenes). La base nace con el esquema completo y **cero registros**; la imagen
(`backend/Dockerfile.prod`) no lleva datos de demostración, fotos, grabaciones, `.env` ni llaves.

```powershell
# 1. Certificados con la IP del servidor (ver 1.1) y configuración
node backend/scripts/generar-certificados.js <IP-del-servidor>
cd docker
Copy-Item .env.prod.example .env.prod      # y llena las claves

# 2. El puerto 3001 no puede estar ocupado: detén desarrollo en este equipo (sin -v, no borra datos)
docker compose --env-file .env.docker stop

# 3. Arrancar
docker compose --env-file .env.prod -f compose.prod.yaml up -d --build --wait

# 4. Primer administrador: muestra una sola vez un código; al entrar a la web se elige la contraseña
docker compose --env-file .env.prod -f compose.prod.yaml exec api node scripts/crear-admin.js admin "Nombre" "Apellido"
```

- Código perdido: `... exec api node scripts/crear-admin.js admin --restablecer`.
- En un servidor Linux, `certs/servidor.key` debe poder leerlo el usuario 1000 del contenedor.
- El esquema está en `docker/postgres/init/01-esquema.sql` y solo se aplica con el volumen vacío.
  Si cambian las tablas en desarrollo, regenéralo (desde Bash):
  `docker exec operaciones-db-1 pg_dump -U operaciones -d bdsedam --schema-only --no-owner --no-privileges > postgres/init/01-esquema.sql`
- Los mapas sin internet no van en la imagen; cópialos al volumen una vez:
  `docker run --rm -v operaciones_api_storage:/o:ro -v operaciones-prod_api_storage:/d postgres:18-alpine sh -c "cp -a /o/tiles/. /d/tiles/ && chown -R 1000:1000 /d/tiles"`
- Respaldo de la base (desde Bash, en PowerShell `>` daña el archivo):
  `docker exec operaciones-prod-db-1 pg_dump -U operaciones -d bdsedam -Fc > respaldo.dump`
- `radio-gateway` no se incluye: se ejecuta aparte.

## 1. Configurar secretos

Desde la carpeta `docker`, crea el archivo de configuración local:

```powershell
Copy-Item .env.docker.example .env.docker
```

Edita `.env.docker` y asigna valores reales a `POSTGRES_PASSWORD`, `JWT_SECRET` y `CESIUM_TOKEN`. No subas ese archivo al repositorio.

## 1.1 Certificados TLS (obligatorio)

Toda la comunicación (web, Socket.IO, app Android y reloj) va cifrada con HTTPS/WSS; la API no arranca sin certificado. Desde la raíz del proyecto:

```powershell
node backend/scripts/generar-certificados.js <IP-del-servidor> [otra IP o nombre] ...
```

- La primera vez crea la CA del sistema (`certs/ca.key`, `certs/ca.crt`) y la copia a `res/raw/operaciones_ca.pem` de la app y del reloj. Si la CA cambia, recompila e instala de nuevo las apps.
- `certs/ca.key` es la llave de la CA: no sale de este equipo ni se sube al repositorio (`certs/` está en `.gitignore` y `.dockerignore`).
- El certificado del servidor incluye localhost, las IP de este equipo y las que pases como argumento. Si el servidor cambia de IP, vuelve a ejecutar el script y reinicia la API. La app Android acepta igualmente cualquier certificado firmado por la CA del sistema, aunque la IP no aparezca.
- También genera `certs/postgres.crt` y `certs/postgres.key` para el contenedor `db`. PostgreSQL rechaza cualquier conexión por red sin TLS (`docker/postgres/pg_hba.conf`) y la API verifica su certificado con la CA (`PGSSLROOTCERT`). Los comandos `docker compose exec db psql` de esta guía usan el socket interno del contenedor y no cambian.
- En cada PC que abra la web, instala `certs/ca.crt` en "Entidades de certificación raíz de confianza" (doble clic → Instalar certificado → Equipo local).

## 2. Preparar la base de datos

El repositorio no contiene un esquema SQL completo para crear las tablas principales. Antes de iniciar un entorno nuevo, exporta la base de datos actual a un archivo SQL y guárdalo fuera del control de versiones:

```powershell
pg_dump -h localhost -p 5433 -U postgres -d bdsedam --no-owner --no-privileges -f .\bdsedam.sql
```

Después del primer arranque, restaúrala dentro del contenedor:

```powershell
docker compose --env-file .env.docker up -d
Get-Content .\bdsedam.sql | docker compose --env-file .env.docker exec -T db psql -U operaciones -d bdsedam
```

> Haz la exportación sólo desde una base de datos destinada a demostración. No distribuyas datos reales, contraseñas, ubicaciones ni grabaciones.

## 3. Iniciar y comprobar

### Inicializar una base Docker nueva desde el esquema local

Si la instancia local de desarrollo está disponible (en este proyecto usa
PostgreSQL 18), después de `up -d` importa solo su estructura y carga los
datos de demostración. No se transfieren datos operativos ni grabaciones:

```powershell
Get-Content ..\backend\.env | ForEach-Object {
  if ($_ -match '^([^#=]+)=(.*)$') {
    [Environment]::SetEnvironmentVariable($matches[1].Trim(), $matches[2].Trim(), 'Process')
  }
}
docker run --rm -e PGPASSWORD=$env:PGPASSWORD postgres:18-alpine `
  pg_dump -h host.docker.internal -p $env:PGPORT -U $env:PGUSER -d $env:PGDATABASE `
  --schema-only --no-owner --no-privileges |
  docker compose --env-file .env.docker exec -T db psql -v ON_ERROR_STOP=1 -U operaciones -d bdsedam

# Keep the database role aligned with the Compose secret after the import.
Get-Content .\.env.docker | ForEach-Object {
  if ($_ -match '^([^#=]+)=(.*)$') {
    [Environment]::SetEnvironmentVariable($matches[1].Trim(), $matches[2].Trim(), 'Process')
  }
}
docker compose --env-file .env.docker exec -T db psql -U operaciones -d bdsedam `
  -c "ALTER USER operaciones PASSWORD '$env:POSTGRES_PASSWORD';"
docker compose --env-file .env.docker exec api node scripts/crear-admin.js admin "Nombre" "Apellido"
```

Ejecuta esta inicialización una vez por volumen nuevo. Sin la instancia local,
solicita un respaldo de esquema autorizado; no importes una base con datos reales.

```powershell
docker compose --env-file .env.docker up -d --build
docker compose --env-file .env.docker ps
```

Abre `https://localhost:3001/login.html` y comprueba `https://localhost:3001/health`.

## Compartir fuera de la red local

Docker hace reproducible la instalación, pero no publica el servidor en Internet. Para una demo privada usa Tailscale y configura en la tablet la IP Tailscale del equipo con `:3001`. Para acceso público, despliega este Compose en un VPS y coloca HTTPS/reverse proxy delante de la API; no expongas PostgreSQL.

## Detener

```powershell
docker compose --env-file .env.docker down
```

Los datos quedan en los volúmenes. Para borrarlos intencionalmente junto con la base de datos, usa `docker compose --env-file .env.docker down -v`.

## Mapas sin internet

Web, app Android y reloj piden las teselas del mapa a la propia API
(`/tiles/<capa>/<z>/<x>/<y>.png`, carpeta `backend/storage/tiles/<capa>/...`).
Capas: `satellite` (imagen), `reference` (etiquetas) y `osm` (calles, opcional: sin ella "Normal" usa el satélite).
OpenStreetMap bloquea la descarga masiva de tile.openstreetmap.org (devuelve una imagen "Access blocked"); para `osm` usa tu propio servidor o paquete con `--url`.
Si falta una tesela de zoom alto, el servidor amplía la del nivel inferior (sharp), así nunca queda un hueco al acercarse; fuera de la cobertura se ve el mapa mundial local de Cesium.

Preparar el paquete UNA vez en una máquina con internet (respeta los términos del proveedor;
hay tope de 20 000 teselas por corrida, para áreas grandes usa un servidor/paquete propio):

```bash
cd backend
node scripts/download-tiles.js --bbox=-103.60,25.40,-103.30,25.65 --zoom=8-16 --layer=satellite
node scripts/download-tiles.js --bbox=-103.60,25.40,-103.30,25.65 --zoom=8-16 --layer=reference
```

(`--bbox=oeste,sur,este,norte`). Con Docker copia la carpeta al volumen:
`docker compose --env-file .env.docker cp ../backend/storage/tiles api:/app/api/storage/`. Comprobar: `GET /tiles/info`.

Rutas por calles: define `OSRM_URL` (p. ej. un OSRM propio en la red local) en el `.env`
de la API. Sin servicio de rutas, la web y la app trazan una línea directa.

Caché automático de mapas: si la API tiene internet, las teselas que se miran y no están en el
paquete (hasta zoom 17) se piden al proveedor y se guardan en `storage/tiles`; desde entonces
funcionan sin internet. Sin internet no se intenta (pausa de 60 s tras un fallo). Para
desactivarlo: `TILE_PROXY=0` en el `.env` de la API.
