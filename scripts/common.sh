# Shared by the other scripts. Source it from the project root.
MYSQL_HOME="${MYSQL_HOME:-/usr/local/mysql}"
if [ -x "$MYSQL_HOME/bin/mysqld" ]; then PATH="$MYSQL_HOME/bin:$PATH"; fi
for tool in mysqld mysql mysqladmin; do
    command -v "$tool" >/dev/null || { echo "$tool not found. Install MySQL 8 or set MYSQL_HOME." >&2; exit 1; }
done
if [ -f .env ]; then set -a; . ./.env; set +a; fi

# A private server for this project: its own data directory and port, no system configuration.
DB_PORT="${DB_PORT:-3314}"
DATA_DIR="$PWD/.localdb/data"
PID_FILE="$PWD/.localdb/mysqld.pid"
SOCKET="/tmp/docapproval-mysql-$DB_PORT.sock"

server_running() { [ -f "$PID_FILE" ] && kill -0 "$(cat "$PID_FILE")" 2>/dev/null; }

root_sql() { MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql --no-defaults --socket="$SOCKET" -uroot "$@"; }

# Table-level rights for the application user. Audit and print history cannot be changed.
grant_app() {
    database=$1
    for table in purchase_request request_item request_step; do
        echo "GRANT SELECT, INSERT, UPDATE, DELETE ON $database.$table TO '$DB_USER'@'127.0.0.1';"
    done
    for table in audit_event print_job; do
        echo "GRANT SELECT, INSERT ON $database.$table TO '$DB_USER'@'127.0.0.1';"
    done
    for table in department approval_rule; do
        echo "GRANT SELECT ON $database.$table TO '$DB_USER'@'127.0.0.1';"
    done
    echo "GRANT SELECT, UPDATE (password_hash) ON $database.app_user TO '$DB_USER'@'127.0.0.1';"
}
