#!/bin/sh
# Usage: scripts/db.sh start|stop|status
set -eu
cd "$(dirname "$0")/.."
. scripts/common.sh

start() {
    if server_running; then echo "MySQL already running on 127.0.0.1:$DB_PORT"; return; fi
    [ -d "$DATA_DIR/mysql" ] || { echo "No database yet. Run scripts/setup.sh first." >&2; exit 1; }
    if mysqladmin --no-defaults -h127.0.0.1 -P"$DB_PORT" --protocol=tcp ping >/dev/null 2>&1; then
        echo "Port $DB_PORT is taken by another MySQL server. Set DB_PORT." >&2; exit 1
    fi
    nohup mysqld --no-defaults --datadir="$DATA_DIR" --port="$DB_PORT" --bind-address=127.0.0.1 \
        --socket="$SOCKET" --mysqlx=OFF --skip-log-bin --pid-file="$PID_FILE" \
        --log-error="$PWD/.localdb/mysqld.log" >/dev/null 2>&1 &
    i=0
    until [ -S "$SOCKET" ] && mysqladmin --no-defaults --socket="$SOCKET" ping >/dev/null 2>&1; do
        i=$((i + 1))
        [ $i -lt 60 ] || { echo "MySQL did not start; see .localdb/mysqld.log" >&2; exit 1; }
        sleep 1
    done
    echo "MySQL running on 127.0.0.1:$DB_PORT"
}

stop() {
    if ! server_running; then echo "MySQL is not running"; return; fi
    pid=$(cat "$PID_FILE")
    kill "$pid"
    while kill -0 "$pid" 2>/dev/null; do sleep 1; done
    echo "MySQL stopped"
}

case "${1:-}" in
    start) start ;;
    stop) stop ;;
    status) if server_running; then echo running; else echo stopped; fi ;;
    *) echo "Usage: $0 start|stop|status" >&2; exit 2 ;;
esac
