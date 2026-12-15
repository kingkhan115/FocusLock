#!/usr/bin/env bash
# Focus — second-phone fixer for the OpenCode (musl arm64) install on Termux.
#
# Fixes, in order:
#   1. interrupted dpkg state  (dpkg --configure -a)
#   2. missing python3/curl/tar/git (pkg install)
#   3. missing musl loader ld-musl-aarch64.so.1 (fetched from Alpine's
#      official minirootfs tarball — the file the binary needs to start)
#   4. verifies the opencode binary actually runs afterwards
#
# Run on the second phone (Termux):
#   curl -fsSL https://raw.githubusercontent.com/kingkhan115/FocusLock/main/scripts/fix-termux-opencode.sh | bash
# ...or after cloning this repo:  bash scripts/fix-termux-opencode.sh
set -u

echo "== Focus second-phone fixer =="

# 1) Repair interrupted dpkg (Termux/Debian only)
if command -v dpkg >/dev/null 2>&1; then
  echo "dpkg state fix kar raha hoon (dpkg --configure -a)..."
  dpkg --configure -a >/dev/null 2>&1 || true
fi

# 2) Base tools
if [ -n "${TERMUX_VERSION:-}" ] || [ -d /data/data/com.termux ]; then
  echo "Termux detected: python/curl/tar/git/openssl install kar raha hoon..."
  pkg update -y >/dev/null 2>&1 || true
  pkg install -y python curl tar git openssl >/dev/null 2>&1 || true
elif command -v apt-get >/dev/null 2>&1; then
  echo "Debian/Ubuntu detected: tools install kar raha hoon..."
  sudo apt-get update -qq >/dev/null 2>&1 || true
  sudo apt-get install -y -qq python3 curl tar git openssl >/dev/null 2>&1 || true
fi

# 3) Verify tools
for c in python3 curl tar git; do
  command -v "$c" >/dev/null 2>&1 || {
    echo "ERROR: $c nahi mila — manually chalao: pkg install $c"
    exit 1
  }
done
echo "Tools OK: python3, curl, tar, git mil gaye"

# 4) musl loader (Alpine official minirootfs, latest-stable listing se)
LIB_DIR="$HOME/.opencode/lib"
mkdir -p "$LIB_DIR"
LOADER="$LIB_DIR/ld-musl-aarch64.so.1"
if [ ! -x "$LOADER" ]; then
  echo "musl loader missing hai — Alpine se la raha hoon..."
  INDEX="https://dl-cdn.alpinelinux.org/alpine/latest-stable/releases/aarch64/"
  FILE="$(curl -fsSL "$INDEX" | grep -o 'alpine-minirootfs-[^"]*-aarch64.tar.gz' | sort -V | tail -n 1)"
  [ -n "$FILE" ] || { echo "ERROR: Alpine listing se file nahi mili (network check karo)"; exit 1; }
  TMP="$(mktemp -d)"
  curl -fsSL "$INDEX$FILE" -o "$TMP/rootfs.tar.gz" || {
    echo "ERROR: download fail — network check karke dobara chalao"
    exit 1
  }
  tar -xzf "$TMP/rootfs.tar.gz" -C "$TMP" ./lib/ld-musl-aarch64.so.1 || {
    echo "ERROR: tarball me loader nahi mila"
    exit 1
  }
  install -m 0755 "$TMP/lib/ld-musl-aarch64.so.1" "$LOADER"
  rm -rf "$TMP"
  echo "Loader lag gaya: $LOADER"
else
  echo "Loader pehle se hai: $LOADER"
fi

# 5) Verify the binary runs
BIN="$HOME/.opencode/bin/opencode"
if [ -x "$BIN" ]; then
  echo "Binary verify kar raha hoon..."
  "$LOADER" "$BIN" --version || {
    echo "note: upar error dekho; detail ke liye ~/.opencode/serve.log dekho"
  }
else
  echo "Binary nahi mili ($BIN)."
  echo "Ab aura_opencode.sh dobara chalao — python3 aur loader dono ready hain."
fi

echo "Done. Ab chalao: opencode"
