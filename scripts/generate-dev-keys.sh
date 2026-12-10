#!/usr/bin/env bash
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
dir="$root/secrets"
private_key="$dir/jwt-private.pem"
public_key="$dir/jwt-public.pem"

if [ -e "$private_key" ] || [ -e "$public_key" ]; then
  echo "Keys already exist in $dir; delete them first to generate a new pair." >&2
  exit 1
fi

mkdir -p "$dir"
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out "$private_key"
openssl pkey -in "$private_key" -pubout -out "$public_key"
echo "Wrote $private_key and $public_key"
