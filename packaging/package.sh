#!/bin/sh
set -eu

target="$1"
version="$2"
cd "$(dirname "$0")/.."

jar=target/MultiCLIA-jar-with-dependencies.jar
name="multiclia-$version-$target"
out="dist/$name"
modules=java.base,java.desktop,java.net.http,java.sql,jdk.management,jdk.crypto.ec,jdk.charsets,jdk.unsupported,jdk.localedata

rm -rf "$out" "dist/$name.tar.gz"
mkdir -p "$out/bin" "$out/lib"

jlink --add-modules "$modules" --include-locales=en,ru,uk,de,fr,es,pl \
    --strip-debug --no-man-pages --no-header-files --compress=zip-9 --generate-cds-archive \
    --output "$out/runtime"

cp "$jar" "$out/lib/multiclia.jar"
cp packaging/multiclia "$out/bin/multiclia"
chmod 755 "$out/bin/multiclia"
printf '%s\n' "$version" > "$out/VERSION"
cp LICENSE "$out/" 2>/dev/null || true

tar -C dist -czf "dist/$name.tar.gz" "$name"
( cd dist && shasum -a 256 "$name.tar.gz" > "$name.tar.gz.sha256" )
echo "dist/$name.tar.gz"
