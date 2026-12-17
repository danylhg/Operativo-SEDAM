# Operaciones

| Carpeta | Qué es |
|---|---|
| `pagina-web/` | Página web: login, dashboard, control, historial (HTML, CSS, JS, imágenes) |
| `backend/` | Servidor (API Node.js, Socket.IO, Bridge SEDAM). También sirve la página web |
| `app-movil/` | App Android (Kotlin) |
| `smartwatch/` | App del reloj (Wear OS) |
| `docker/` | Docker Compose de desarrollo y producción, configuración y esquema de la base |
| `certs/` | Certificados TLS (privados, no se suben a git) |
| `herramientas/` | Pruebas y diagnóstico del Bridge, hotspot y radio-gateway |
| `documentacion/` | Guía de Docker y endpoints |

Los archivos de Gradle de la raíz compilan juntas la app y el reloj; en Android Studio abre esta carpeta, no las de adentro.

```powershell
# Producción
cd docker
docker compose --env-file .env.prod -f compose.prod.yaml up -d --build --wait

# Apps (los APK quedan en app-movil/build y smartwatch/build, en outputs/apk/debug)
.\gradlew :app:assembleDebug :wear:assembleDebug

# Pruebas del backend
cd backend
npm test
```
