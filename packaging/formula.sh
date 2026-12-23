#!/bin/sh
set -eu

version="${1#v}"
repo="nickzozulia/multiCLIA"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT INT TERM

gh release download "v$version" --repo "$repo" --pattern '*.sha256' --dir "$tmp"

sha() {
    file="$tmp/multiclia-$version-$1.tar.gz.sha256"
    [ -f "$file" ] || { echo "missing $file" >&2; exit 1; }
    cut -d ' ' -f 1 "$file"
}

url() {
    echo "https://github.com/$repo/releases/download/v$version/multiclia-$version-$1.tar.gz"
}

cat <<FORMULA
class Multiclia < Formula
  desc "Terminal tools with an AI assistant and a bench to compare AI models"
  homepage "https://github.com/$repo"
  version "$version"
  license "MIT"

  on_macos do
    on_arm do
      url "$(url macos-arm64)"
      sha256 "$(sha macos-arm64)"
    end
    on_intel do
      url "$(url macos-x64)"
      sha256 "$(sha macos-x64)"
    end
  end

  on_linux do
    on_arm do
      url "$(url linux-arm64)"
      sha256 "$(sha linux-arm64)"
    end
    on_intel do
      url "$(url linux-x64)"
      sha256 "$(sha linux-x64)"
    end
  end

  def install
    libexec.install Dir["*"]
    bin.install_symlink libexec/"bin/multiclia"
  end

  test do
    assert_match version.to_s, shell_output("#{bin}/multiclia --version")
  end
end
FORMULA
