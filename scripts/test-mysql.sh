#!/bin/sh
# Runs the whole test suite against MySQL, in a throwaway database on the project server.
set -eu
cd "$(dirname "$0")/.."
[ -f .env ] || { echo "Run scripts/setup.sh first." >&2; exit 1; }
. scripts/common.sh
scripts/db.sh start

TEST_DB_PASSWORD=$(openssl rand -hex 16)
root_sql <<SQL
DROP DATABASE IF EXISTS docapproval_test;
CREATE DATABASE docapproval_test CHARACTER SET utf8mb4;
DROP USER IF EXISTS 'docapproval_test'@'127.0.0.1';
CREATE USER 'docapproval_test'@'127.0.0.1' IDENTIFIED BY '$TEST_DB_PASSWORD';
GRANT ALL ON docapproval_test.* TO 'docapproval_test'@'127.0.0.1';
SQL
root_sql docapproval_test < db/schema.sql
root_sql docapproval_test < db/seed.sql
grant_app docapproval_test | root_sql

URL="jdbc:mysql://127.0.0.1:$DB_PORT/docapproval_test"
TEST_DB_URL="$URL" TEST_DB_USER=docapproval_test TEST_DB_PASSWORD="$TEST_DB_PASSWORD" \
TEST_APP_DB_USER="$DB_USER" TEST_APP_DB_PASSWORD="$DB_PASSWORD" ./mvnw test "$@"
