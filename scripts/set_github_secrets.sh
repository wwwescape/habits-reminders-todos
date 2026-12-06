#!/usr/bin/env bash
# Uploads the release signing secrets that .github/workflows/release.yml needs, straight from the
# local (gitignored) keystore.properties and keystore file. Values go to gh on stdin, so they never
# show up on screen, in the shell history or in a process list.
#
#   scripts/set_github_secrets.sh [owner/name]

set -euo pipefail

repo="${1:-wwwescape/habits-reminders-todos}"
root="$(cd "$(dirname "$0")/.." && pwd)"
props="$root/keystore.properties"
[ -f "$props" ] || { echo "keystore.properties not found in $root" >&2; exit 1; }

prop() {
  local value
  value="$(grep -E "^$1=" "$props" | head -n 1 | cut -d= -f2- | tr -d '\r')"
  [ -n "$value" ] || { echo "keystore.properties has no $1" >&2; exit 1; }
  printf '%s' "$value"
}

keystore="$root/$(prop storeFile)"
[ -f "$keystore" ] || { echo "Keystore not found: $keystore" >&2; exit 1; }

base64 -w 0 "$keystore" | gh secret set KEYSTORE_BASE64 --repo "$repo"
prop storePassword | gh secret set KEYSTORE_PASSWORD --repo "$repo"
prop keyAlias | gh secret set KEY_ALIAS --repo "$repo"
prop keyPassword | gh secret set KEY_PASSWORD --repo "$repo"

gh secret list --repo "$repo"
