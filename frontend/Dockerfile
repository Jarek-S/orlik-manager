# syntax=docker/dockerfile:1
# Frontend image: the production build of Angular served by Caddy on :8080 (plain HTTP inside the Docker network;
# HTTPS is the edge Caddy's job, deploy/Caddyfile). Built from the repository root (`docker build -f
# frontend/Dockerfile .`): code generation reads the backend's GraphQL schema.

FROM node:24.22.3-alpine3.24 AS build
WORKDIR /build/frontend
COPY frontend/package.json frontend/package-lock.json ./
# Dependencies in their own layer: changing the code does not install them again
RUN --mount=type=cache,target=/root/.npm npm ci
COPY backend/src/main/resources/graphql /build/backend/src/main/resources/graphql
COPY frontend/ ./
RUN npm run build

FROM caddy:2.11.9-alpine
COPY frontend/Caddyfile /etc/caddy/Caddyfile
COPY --from=build /build/frontend/dist/orlik-web/browser /srv
EXPOSE 8080
