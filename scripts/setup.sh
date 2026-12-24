#!/bin/sh
# One-time setup: generates .env with random passwords, creates the private MySQL data
# directory, the database, its tables, reference data and the application user.
set -eu
cd "$(dirname "$0")/.."

if [ -e .env ] || [ -e .localdb ]; then
    echo ".env or .localdb already exists. To start over: scripts/db.sh stop && rm -rf .localdb .env" >&2
    exit 1
fi

umask 077
cat > .env <<ENV
DB_PORT=${DB_PORT:-3314}
DB_URL=jdbc:mysql://127.0.0.1:${DB_PORT:-3314}/docapproval
DB_USER=docapproval
DB_PASSWORD=$(openssl rand -hex 16)
MYSQL_ROOT_PASSWORD=$(openssl rand -hex 16)
DEMO_PASSWORD=$(openssl rand -hex 6)
ENV

. scripts/common.sh
mkdir -p .localdb
echo "Initialising the data directory (takes a moment)..."
mysqld --no-defaults --initialize-insecure --datadir="$DATA_DIR" --log-error="$PWD/.localdb/init.log"
scripts/db.sh start

mysql --no-defaults --socket="$SOCKET" -uroot <<SQL
ALTER USER 'root'@'localhost' IDENTIFIED BY '$MYSQL_ROOT_PASSWORD';
SQL
root_sql <<SQL
CREATE DATABASE docapproval CHARACTER SET utf8mb4;
CREATE USER '$DB_USER'@'127.0.0.1' IDENTIFIED BY '$DB_PASSWORD';
SQL
root_sql docapproval < db/schema.sql
root_sql docapproval < db/seed.sql
grant_app docapproval | root_sql

echo
echo "Done. Start the application with scripts/run.sh"
echo "Demo users: ana ben bea carlo dina fe gio admin. Their password is DEMO_PASSWORD in .env"
