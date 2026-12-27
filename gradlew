#!/usr/bin/env sh
# Lightweight Gradle 9.6 bootstrap wrapper. Standard Gradle wrapper files can replace this via `gradle wrapper`.
set -eu
VERSION=9.9.4
BASE="${GRADLE_USER_HOME:-$HOME/.gradle}/wrapper/dists/gradle-${VERSION}-bin/skfabric-bootstrap"
GRADLE="$BASE/gradle-${VERSION}/bin/gradle"
if [ ! -x "$GRADLE" ]; then
  mkdir -p "$BASE"
  ZIP="$BASE/gradle-${VERSION}-bin.zip"
  if [ ! -f "$ZIP" ]; then
    if command -v curl >/dev/null 2>&1; then curl -fL "https://services.gradle.org/distributions/gradle-${VERSION}-bin.zip" -o "$ZIP"
    elif command -v wget >/dev/null 2>&1; then wget -O "$ZIP" "https://services.gradle.org/distributions/gradle-${VERSION}-bin.zip"
    else echo "Install curl or wget to download Gradle ${VERSION}." >&2; exit 1; fi
  fi
  command -v unzip >/dev/null 2>&1 || { echo "Install unzip to extract Gradle ${VERSION}." >&2; exit 1; }
  unzip -q -o "$ZIP" -d "$BASE"
fi
exec "$GRADLE" "$@"
