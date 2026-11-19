#!/bin/bash
# Creates the application and Keycloak databases, each owned by its own user.
# Runs once, on the first start of an empty data volume (docker-entrypoint-initdb.d).
set -euo pipefail

create_database() {
  local db="$1" user="$2" password="$3"
  psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres \
    -v db="$db" -v usr="$user" -v pwd="$password" <<'SQL'
CREATE ROLE :"usr" LOGIN PASSWORD :'pwd';
CREATE DATABASE :"db" OWNER :"usr";
REVOKE ALL ON DATABASE :"db" FROM PUBLIC;
SQL
}

create_database "$APP_DB_NAME" "$APP_DB_USER" "$APP_DB_PASSWORD"
create_database "$KC_DB_NAME" "$KC_DB_USER" "$KC_DB_PASSWORD"
