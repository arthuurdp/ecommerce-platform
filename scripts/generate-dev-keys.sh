#!/usr/bin/env bash
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
dir="$root/secrets"
private_key="$dir/jwt-private.pem"
public_key="$dir/jwt-public.pem"

# The containers run as their own non-root user, which is not your user on a
# Linux host. OpenSSL saves the private key readable only by you, so make the
# folder and both keys readable by everyone: fine for local development keys,
# never for real ones. On Windows (Git Bash) chmod changes nothing and the
# keys are readable anyway.
make_readable() {
  chmod 755 "$dir"
  chmod 644 "$private_key" "$public_key"
}

if [ -e "$private_key" ] && [ -e "$public_key" ]; then
  make_readable
  echo "Keys already exist in $dir; made them readable by the containers."
  echo "To generate a new pair, delete them first."
  exit 0
fi

if [ -e "$private_key" ] || [ -e "$public_key" ]; then
  echo "Only one of the two keys exists in $dir; delete it and run this again." >&2
  exit 1
fi

mkdir -p "$dir"
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out "$private_key"
openssl pkey -in "$private_key" -pubout -out "$public_key"
make_readable
echo "Wrote $private_key and $public_key"
