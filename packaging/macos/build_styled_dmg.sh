#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
APP_PATH="${1:-$ROOT_DIR/desktopApp/build/compose/binaries/main-release/app/HentaiChan.app}"
OUT_DMG="${2:-$ROOT_DIR/desktopApp/build/compose/binaries/main-release/dmg/HentaiChan-styled.dmg}"
VOLUME_NAME="${3:-HentaiChan}"
PYTHON_BIN="${PYTHON_BIN:-python3}"

if [ ! -d "$APP_PATH" ]; then
  echo "App bundle not found: $APP_PATH" >&2
  exit 1
fi

mkdir -p "$(dirname "$OUT_DMG")"
rm -f "$OUT_DMG"

VENV_DIR="${TMPDIR:-/tmp}/hentaichan-dmgbuild-venv"
if [ ! -x "$VENV_DIR/bin/dmgbuild" ]; then
  "$PYTHON_BIN" -m venv "$VENV_DIR"
  "$VENV_DIR/bin/pip" install --quiet --upgrade pip
  "$VENV_DIR/bin/pip" install --quiet "dmgbuild==1.6.7" "Pillow>=10.0.0"
fi

"$VENV_DIR/bin/dmgbuild" \
  -s "$ROOT_DIR/packaging/macos/dmg_settings.py" \
  -D "app=$APP_PATH" \
  -D "background=$ROOT_DIR/packaging/macos/dmg_background.png" \
  -D "icon=$ROOT_DIR/desktopApp/src/main/resources/icon.icns" \
  "$VOLUME_NAME" \
  "$OUT_DMG"

ls -lh "$OUT_DMG"
