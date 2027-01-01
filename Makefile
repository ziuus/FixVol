.PHONY: build debug release clean test lint changelog tag push all

# FixVol — local build automation
# Honor an explicitly configured JAVA_HOME. Otherwise let gradlew find
# Java on PATH, rather than assuming one distribution's JDK directory.
export JAVA_HOME

GRADLE = ./gradlew --no-daemon

build: debug

debug:
	@echo "=== Building debug APK ==="
	$(GRADLE) :app:assembleDebug
	@ls -lh app/build/outputs/apk/debug/app-debug.apk

release:
	@echo "=== Building release APK (unsigned locally, signed in CI) ==="
	$(GRADLE) :app:assembleRelease
	@ls -lh app/build/outputs/apk/release/app-release-unsigned.apk

clean:
	@echo "=== Cleaning build artifacts ==="
	$(GRADLE) clean

test:
	@echo "=== Running unit tests ==="
	$(GRADLE) :app:testDebugUnitTest

lint:
	@echo "=== Running lint checks ==="
	$(GRADLE) :app:lintDebug

# Historical hardcoded tag/push/changelog recipes were unsafe and stale.
# No automated tag creation, push, or changelog mutation is provided here.
changelog tag push:
	@echo "Blocked stale release action; use bash release.sh --help for read-only preflight." >&2
	@exit 1

all: clean lint test release
	@echo "Local build/test complete. No release tag or publication was attempted."
