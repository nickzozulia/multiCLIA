#!/bin/sh
set -eu

repo="nickzozulia/multiCLIA"
base="${MULTICLIA_DOWNLOAD_URL:-https://github.com/$repo/releases/download}"
app_dir="${MULTICLIA_APP_DIR:-$HOME/.multiclia/app}"
bin_dir="${MULTICLIA_BIN_DIR:-$HOME/.local/bin}"

fail() {
    echo "multiclia: $*" >&2
    exit 1
}

fetch() {
    if command -v curl >/dev/null 2>&1; then
        curl -fsSL "$1" -o "$2"
    elif command -v wget >/dev/null 2>&1; then
        wget -q "$1" -O "$2"
    else
        fail "needs curl or wget"
    fi
}

case "$(uname -s)" in
    Darwin) os=macos ;;
    Linux) os=linux ;;
    *) fail "only macOS and Linux are supported. On Windows, run this inside WSL" ;;
esac
case "$(uname -m)" in
    arm64 | aarch64) arch=arm64 ;;
    x86_64 | amd64) arch=x64 ;;
    *) fail "no build for $(uname -m)" ;;
esac
if [ "$os" = macos ] && [ "$arch" = x64 ] && [ "$(sysctl -n sysctl.proc_translated 2>/dev/null || echo 0)" = 1 ]; then
    arch=arm64
fi

tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT INT TERM

version="${MULTICLIA_VERSION:-}"
if [ -z "$version" ]; then
    fetch "https://api.github.com/repos/$repo/releases/latest" "$tmp/latest.json"
    version=$(sed -n 's/.*"tag_name": *"v\{0,1\}\([^"]*\)".*/\1/p' "$tmp/latest.json" | head -n 1)
    [ -n "$version" ] || fail "could not find the latest release"
fi
version="${version#v}"

name="multiclia-$version-$os-$arch"
echo "Downloading MultiCLIA $version for $os-$arch"
fetch "$base/v$version/$name.tar.gz" "$tmp/$name.tar.gz" || fail "no download at $base/v$version/$name.tar.gz"
fetch "$base/v$version/$name.tar.gz.sha256" "$tmp/$name.tar.gz.sha256" || fail "no checksum for $name.tar.gz"

expected=$(cut -d ' ' -f 1 "$tmp/$name.tar.gz.sha256")
if command -v shasum >/dev/null 2>&1; then
    actual=$(shasum -a 256 "$tmp/$name.tar.gz" | cut -d ' ' -f 1)
else
    actual=$(sha256sum "$tmp/$name.tar.gz" | cut -d ' ' -f 1)
fi
[ "$expected" = "$actual" ] || fail "checksum does not match, the download is broken"

tar -xzf "$tmp/$name.tar.gz" -C "$tmp"
mkdir -p "$app_dir" "$bin_dir"
rm -rf "$app_dir/$name"
mv "$tmp/$name" "$app_dir/$name"
ln -sfn "$app_dir/$name" "$app_dir/current"
ln -sf "$app_dir/current/bin/multiclia" "$bin_dir/multiclia"
for old in "$app_dir"/multiclia-*; do
    [ "$old" = "$app_dir/$name" ] || rm -rf "$old"
done

echo "Installed MultiCLIA $version to $app_dir/$name"
case ":$PATH:" in
    *":$bin_dir:"*) echo "Run: multiclia" ;;
    *)
        echo "Add $bin_dir to your PATH, then run multiclia:"
        echo "  echo 'export PATH=\"$bin_dir:\$PATH\"' >> ~/.$(basename "${SHELL:-sh}")rc"
        ;;
esac
