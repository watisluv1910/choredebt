#!/usr/bin/env bash
set -euo pipefail

if (($# > 0)); then
  cat <<'EOF'
Usage:
  bash scripts/push/generate-keys.sh

Prints a new VAPID key pair for notifications; put both lines into .env (or
.env.local). Web and worker need the same pair. Keep it: devices are bound to
the keys, and after a change people receive nothing until they open the app.
EOF
  exit 2
fi

encode() {
  base64 | tr -d '=\n' | tr '/+' '_-'
}

key="$(mktemp)"
trap 'rm -f "$key"' EXIT
openssl ecparam -name prime256v1 -genkey -noout -outform DER -out "$key"

# The raw private key is 32 bytes after a 7-byte DER prefix; the raw public key ends the DER file.
echo "PUSH_PUBLIC_KEY=$(tail -c 65 "$key" | encode)"
echo "PUSH_PRIVATE_KEY=$(tail -c +8 "$key" | head -c 32 | encode)"
