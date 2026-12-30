#!/usr/bin/env bash
# Compiles the pure Java engine (no Minecraft needed) and runs every test main().
set -u
cd "$(dirname "$0")"
OUT="${TMPDIR:-/tmp}/skfabric-engine-test-classes"
rm -rf "$OUT"
mkdir -p "$OUT"
JAVAC="${JAVA_HOME:+$JAVA_HOME/bin/}javac"
JAVA="${JAVA_HOME:+$JAVA_HOME/bin/}java"
"$JAVAC" -d "$OUT" $(find src/main/java/dev/skfabric/engine src/main/java/dev/skfabric/api -maxdepth 1 -name '*.java') $(find src/test/java/dev/skfabric -maxdepth 1 -name '*.java') || exit 1
pass=0
fail=0
failed=""
for f in src/test/java/dev/skfabric/*.java; do
    cls=$(basename "$f" .java)
    if timeout 120 "$JAVA" -cp "$OUT" "dev.skfabric.$cls" > "$OUT/$cls.log" 2>&1; then
        pass=$((pass + 1))
    else
        fail=$((fail + 1))
        failed="$failed $cls"
        echo "FAIL $cls"
        tail -20 "$OUT/$cls.log"
    fi
done
echo "Engine tests: $pass passed, $fail failed"
[ -n "$failed" ] && echo "Failed:$failed"
[ "$fail" -eq 0 ]
