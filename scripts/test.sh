#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
OUT_DIR="$ROOT_DIR/out/classes"
mkdir -p "$OUT_DIR"

JAVA_FILES=()
while IFS= read -r file; do
  JAVA_FILES+=("$file")
done < <(find "$ROOT_DIR/src/main/java" "$ROOT_DIR/src/test/java" -name '*.java' | sort)

javac -d "$OUT_DIR" "${JAVA_FILES[@]}"
java -ea -cp "$OUT_DIR" com.meridian.BaseInvariantsTest
