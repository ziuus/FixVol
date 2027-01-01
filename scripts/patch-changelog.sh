#!/usr/bin/env bash
# The historical helper inserted a hardcoded old version. Never edit changelog automatically.
set -euo pipefail
printf '%s\n' 'Obsolete changelog helper: add reviewed notes for the intended new version manually, then run bash release.sh --help.' >&2
exit 1
