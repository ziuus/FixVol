#!/usr/bin/env bash
# Verify Makefile's Java selection without downloading Gradle or needing an SDK.
set -euo pipefail

repo=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)
fixture=$(mktemp -d)
trap 'rm -rf -- "$fixture"' EXIT
cp "$repo/Makefile" "$repo/gradlew" "$fixture/"
chmod +x "$fixture/gradlew"
cd "$fixture"

mkdir -p "$fixture/path-bin" "$fixture/custom jdk/bin"
cat > "$fixture/path-bin/java" <<'JAVA'
#!/bin/sh
printf 'PATH java: %s\n' "$*" > "$FIXVOL_JAVA_LOG"
JAVA
cat > "$fixture/custom jdk/bin/java" <<'JAVA'
#!/bin/sh
printf 'JAVA_HOME java: %s\n' "$*" > "$FIXVOL_JAVA_LOG"
JAVA
chmod +x "$fixture/path-bin/java" "$fixture/custom jdk/bin/java"

export PATH="$fixture/path-bin:$PATH"
export FIXVOL_JAVA_LOG="$fixture/java.log"

env -u JAVA_HOME make test
grep -q '^PATH java: .*:app:testDebugUnitTest' "$FIXVOL_JAVA_LOG"

JAVA_HOME="$fixture/custom jdk" make test
grep -q '^JAVA_HOME java: .*:app:testDebugUnitTest' "$FIXVOL_JAVA_LOG"

env -u JAVA_HOME make JAVA_HOME="$fixture/custom jdk" test
grep -q '^JAVA_HOME java: .*:app:testDebugUnitTest' "$FIXVOL_JAVA_LOG"

if JAVA_HOME="$fixture/nonexistent" make test; then
    echo 'Expected invalid explicit JAVA_HOME to fail' >&2
    exit 1
fi
printf 'Java selection: all 4 cases passed.\n'
