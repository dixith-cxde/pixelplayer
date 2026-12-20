#!/usr/bin/env bash
# Creates the fork's release signing key and stores it as GitHub Actions secrets.
#
#   bash .github/scripts/setup-signing-secrets.sh [owner/repo]
#
# Default repo: dixith-cxde/PixelPlayer. Needs `gh` (logged in) and `keytool` (comes with a JDK).
# The key and its passwords are also kept in ~/.pixelplayer-signing (readable only by you).
# Back that folder up: without this key, phones with the app can't install later updates.
# Nothing secret is printed.
set -euo pipefail

repo="${1:-dixith-cxde/PixelPlayer}"
dir="$HOME/.pixelplayer-signing"
jks="$dir/release.jks"
env_file="$dir/release.env"
alias_name="pixelplayer"

gh repo view "$repo" --json nameWithOwner -q .nameWithOwner >/dev/null \
  || { echo "Can't reach $repo with gh. Pass the right owner/repo, or run: gh auth login"; exit 1; }

mkdir -p "$dir" && chmod 700 "$dir"

if [[ -f "$jks" && -f "$env_file" ]]; then
  echo "Reusing the existing key in $dir"
  # shellcheck disable=SC1090
  source "$env_file"
else
  store_pass=$(openssl rand -base64 32 | tr -d '/+=' | cut -c1-32)
  key_pass="$store_pass"   # PKCS12 keystores use one password for both
  keytool -genkeypair -noprompt -keystore "$jks" -storetype PKCS12 \
    -alias "$alias_name" -keyalg RSA -keysize 4096 -validity 10000 \
    -dname "CN=dixith-cxde, O=PixelPlayer fork" \
    -storepass "$store_pass" -keypass "$key_pass" >/dev/null 2>&1
  umask 077
  printf 'store_pass=%q\nkey_pass=%q\nalias_name=%q\n' "$store_pass" "$key_pass" "$alias_name" > "$env_file"
  chmod 600 "$jks" "$env_file"
  echo "Created a new signing key in $dir"
fi

base64 -w0 "$jks" | gh secret set RELEASE_KEYSTORE_B64 --repo "$repo"
printf '%s' "$store_pass" | gh secret set RELEASE_STORE_PASSWORD --repo "$repo"
printf '%s' "$alias_name" | gh secret set RELEASE_KEY_ALIAS --repo "$repo"
printf '%s' "$key_pass" | gh secret set RELEASE_KEY_PASSWORD --repo "$repo"

echo "Secrets set on $repo:"
gh secret list --repo "$repo"
