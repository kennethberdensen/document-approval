#!/bin/sh
# Minimal Maven wrapper: uses the Maven version pinned in .mvn/wrapper, downloading it once.
set -eu
root=$(cd "$(dirname "$0")" && pwd)
url=$(sed -n 's/^distributionUrl=//p' "$root/.mvn/wrapper/maven-wrapper.properties")
name=$(basename "$url" -bin.zip)
dists="${MAVEN_USER_HOME:-$HOME/.m2}/wrapper/dists"

for mvn in "$dists/$name"/bin/mvn "$dists/$name"/*/bin/mvn; do
    [ -x "$mvn" ] && exec "$mvn" -f "$root/pom.xml" "$@"
done

echo "Downloading $name from $url" >&2
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
curl -fsSL "$url" -o "$tmp/maven.zip"
unzip -q "$tmp/maven.zip" -d "$tmp"
mkdir -p "$dists/$name"
mv "$tmp/$name" "$dists/$name/dist"
"$dists/$name/dist/bin/mvn" -f "$root/pom.xml" "$@"
