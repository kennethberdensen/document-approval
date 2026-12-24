#!/bin/sh
# Starts the database if needed, builds, and runs the application on http://127.0.0.1:8094
set -eu
cd "$(dirname "$0")/.."
[ -f .env ] || { echo "Run scripts/setup.sh first." >&2; exit 1; }
. scripts/common.sh
scripts/db.sh start
if [ -f .qz/certificate.pem ] && [ -f .qz/private-key.pem ]; then
    export QZ_CERTIFICATE="$PWD/.qz/certificate.pem" QZ_PRIVATE_KEY="$PWD/.qz/private-key.pem"
fi
./mvnw -q -DskipTests package
exec java -jar target/document-approval-1.0.0.jar
