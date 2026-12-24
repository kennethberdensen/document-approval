#!/bin/sh
# Optional: creates a local, self-signed key pair so that requests to QZ Tray are signed.
# The files stay in .qz/, which git ignores.
set -eu
cd "$(dirname "$0")/.."
[ -e .qz ] && { echo ".qz already exists" >&2; exit 1; }
umask 077
mkdir .qz
openssl req -x509 -newkey rsa:2048 -sha256 -nodes -days 365 -subj "/CN=localhost/O=Document approval demo" \
    -keyout .qz/private-key.pem -out .qz/certificate.pem
echo "Created .qz/certificate.pem and .qz/private-key.pem. Restart the application."
