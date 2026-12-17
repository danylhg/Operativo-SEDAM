FROM node:20-alpine

WORKDIR /app/api

COPY backend/package*.json ./
RUN npm ci --omit=dev

COPY backend /app/api
COPY pagina-web /app/pagina-web

EXPOSE 3001

CMD ["node", "server.js"]
