#!/usr/bin/env bash
# Deliberately read-only: never builds, updates changelog, tags, pushes or publishes.
set -euo pipefail
ROOT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
exec python3 "$ROOT_DIR/scripts/release-preflight.py" "$@"
