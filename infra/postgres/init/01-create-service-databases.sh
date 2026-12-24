#!/bin/sh
# Creates one database and one dedicated user per service (database-per-service pattern).
# Runs only on the first start, when the Postgres data volume is empty.
# Passwords come from environment variables and are passed to psql as variables,
# never concatenated into the SQL text.
set -eu

create_service_database() {
  db_name="$1"
  db_user="$2"
  db_password="$3"

  psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres \
    -v db_name="$db_name" -v db_user="$db_user" -v db_password="$db_password" <<'SQL'
CREATE ROLE :"db_user" WITH LOGIN PASSWORD :'db_password';
CREATE DATABASE :"db_name" OWNER :"db_user";
REVOKE ALL ON DATABASE :"db_name" FROM PUBLIC;
SQL
  echo "Created database '$db_name' owned by '$db_user'"
}

create_service_database auth_db    auth_service    "$AUTH_DB_PASSWORD"
create_service_database event_db   event_service   "$EVENT_DB_PASSWORD"
create_service_database order_db   order_service   "$ORDER_DB_PASSWORD"
create_service_database payment_db payment_service "$PAYMENT_DB_PASSWORD"
