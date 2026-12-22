#!/bin/sh
set -eu

[ "${#DB_BACKUP_PASSWORD}" -ge 32 ] || exit 1
psql -X -v ON_ERROR_STOP=1 -d postgres <<'SQL'
\getenv backup DB_BACKUP_PASSWORD
SET log_min_error_statement='panic';
SET password_encryption='scram-sha-256';
SELECT 'CREATE ROLE pera_backup' WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname='pera_backup') \gexec
ALTER ROLE pera_backup LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS PASSWORD :'backup';
GRANT pg_read_all_data TO pera_backup;
SQL

for service in identity master_data sales finance operations activity licensing; do
  database="pera_$service"
  role="svc_$service"
  variable="DB_$(printf '%s' "$service" | tr '[:lower:]' '[:upper:]')_PASSWORD"
  ROLE_PASSWORD="$(printenv "$variable")"
  export ROLE_PASSWORD
  [ "${#ROLE_PASSWORD}" -ge 32 ] || exit 1
  if [ "$(psql -XAt -d postgres -c "SELECT 1 FROM pg_database WHERE datname='$database'")" != 1 ]; then
    createdb "$database"
  fi
  psql -X -v ON_ERROR_STOP=1 -v role="$role" -v db="$database" -d "$database" <<'SQL'
\getenv pass ROLE_PASSWORD
BEGIN;
SET LOCAL log_min_error_statement='panic';
SET LOCAL password_encryption='scram-sha-256';
SELECT format('CREATE ROLE %I', :'role') WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname=:'role') \gexec
ALTER ROLE :"role" LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS PASSWORD :'pass';
REVOKE ALL ON DATABASE :"db" FROM PUBLIC;
GRANT CONNECT ON DATABASE :"db" TO pera_backup;
GRANT CONNECT,TEMPORARY ON DATABASE :"db" TO :"role";
REVOKE CREATE ON SCHEMA public FROM PUBLIC;
GRANT USAGE,CREATE ON SCHEMA public TO :"role";
-- Upgrade only PERA objects owned by the former provisioning account, never shared cluster objects.
SELECT format('ALTER TABLE %I.%I OWNER TO %I',schemaname,tablename,:'role')
FROM pg_tables WHERE schemaname='public' AND tableowner=current_user \gexec
SELECT format('ALTER SEQUENCE %I.%I OWNER TO %I',schemaname,sequencename,:'role')
FROM pg_sequences WHERE schemaname='public' AND sequenceowner=current_user \gexec
SELECT format('ALTER FUNCTION %s OWNER TO %I',p.oid::regprocedure,:'role')
FROM pg_proc p WHERE pronamespace='public'::regnamespace AND proowner=current_user::regrole AND prokind='f'
AND NOT EXISTS (SELECT FROM pg_depend d WHERE d.classid='pg_proc'::regclass AND d.objid=p.oid AND d.deptype='e') \gexec
COMMIT;
SQL
done
