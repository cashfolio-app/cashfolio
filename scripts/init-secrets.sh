#!/usr/bin/env bash
# Generates CashFolio's Android upload keystore & GitHub Actions secrets locally in ./secrets/
# (gitignored). Run this in your own terminal so secrets never pass through chat logs.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SECRETS_DIR="$ROOT/secrets"
KEYSTORE="$SECRETS_DIR/cashfolio-upload.jks"
ENV_FILE="$SECRETS_DIR/github-secrets.env"
KEY_ALIAS="cashfolio"

mkdir -p "$SECRETS_DIR"
chmod 700 "$SECRETS_DIR"

if [[ -f "$KEYSTORE" ]]; then
  echo "Keystore already exists at $KEYSTORE — reusing existing credentials."
  if [[ ! -f "$ENV_FILE" ]]; then
    echo "ERROR: $ENV_FILE not found alongside existing keystore." >&2
    exit 1
  fi
  # shellcheck disable=SC1090
  source "$ENV_FILE"
else
  STORE_PASS="$(openssl rand -base64 24 | tr -dc 'A-Za-z0-9' | head -c 24)"
  KEY_PASS="$STORE_PASS"

  echo "Generating Android upload keystore at $KEYSTORE ..."
  keytool -genkeypair -v \
    -keystore "$KEYSTORE" \
    -storetype PKCS12 \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -alias "$KEY_ALIAS" \
    -storepass "$STORE_PASS" \
    -keypass "$KEY_PASS" \
    -dname "CN=CashFolio, OU=Mobile, O=CashFolio, C=DE" >/dev/null 2>&1
  chmod 600 "$KEYSTORE"

  KEYSTORE_B64="$(base64 -w 0 "$KEYSTORE")"

  cat > "$ENV_FILE" <<EOF
CASHFOLIO_KEY_ALIAS=$KEY_ALIAS
CASHFOLIO_STORE_PASSWORD=$STORE_PASS
CASHFOLIO_KEY_PASSWORD=$KEY_PASS
ANDROID_KEYSTORE_BASE64=$KEYSTORE_B64
EOF
  chmod 600 "$ENV_FILE"

  cat > "$ROOT/android/keystore.properties" <<EOF
storeFile=$KEYSTORE
storePassword=$STORE_PASS
keyAlias=$KEY_ALIAS
keyPassword=$KEY_PASS
EOF
  chmod 600 "$ROOT/android/keystore.properties"

  echo "Created $KEYSTORE, $ENV_FILE, and android/keystore.properties"
fi

# shellcheck disable=SC1090
source "$ENV_FILE"

echo ""
echo "============================================================"
echo "  GitHub Actions Secrets (copy-paste or upload via gh)"
echo "============================================================"
cat "$ENV_FILE"
echo "============================================================"
echo ""
read -r -p "Push these 4 secrets directly to GitHub repo cashfolio-app/cashfolio via gh? [y/N] " ans
if [[ "${ans,,}" == "y" ]]; then
  gh secret set CASHFOLIO_KEY_ALIAS --repo cashfolio-app/cashfolio --body "$CASHFOLIO_KEY_ALIAS"
  gh secret set CASHFOLIO_STORE_PASSWORD --repo cashfolio-app/cashfolio --body "$CASHFOLIO_STORE_PASSWORD"
  gh secret set CASHFOLIO_KEY_PASSWORD --repo cashfolio-app/cashfolio --body "$CASHFOLIO_KEY_PASSWORD"
  gh secret set ANDROID_KEYSTORE_BASE64 --repo cashfolio-app/cashfolio --body "$ANDROID_KEYSTORE_BASE64"
  echo "Uploaded 4 keystore secrets to cashfolio-app/cashfolio!"
  echo ""
  read -r -s -p "Optional — paste your FINTS_PRODUCT_ID (hidden, Enter to skip): " fints_id
  echo ""
  if [[ -n "$fints_id" ]]; then
    gh secret set FINTS_PRODUCT_ID --repo cashfolio-app/cashfolio --body "$fints_id"
    echo "Uploaded FINTS_PRODUCT_ID to cashfolio-app/cashfolio!"
  fi
fi
echo "Done! Remember to back up $KEYSTORE safely offline."
