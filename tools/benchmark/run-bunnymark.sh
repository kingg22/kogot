#!/usr/bin/env bash
# Runs one Bunnymark benchmark in mi-juego-prueba and prints the bunny count it ends with. It never builds: build the
# release library first (see docs/benchmarking.md).
# Usage: tools/benchmark/run-bunnymark.sh <BunnymarkSceneTree|Sprites|DrawTexture|Scripts|Computation> <gd|kogot> [godot args]
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/../.."
BENCH="${1:?benchmark name}"
LANGUAGE="${2:?gd or kogot}"
shift 2
GODOT="${GODOT_BIN:?set GODOT_BIN to the Godot executable}"
PROJECT=mi-juego-prueba
[[ -d "$PROJECT/.godot" ]] || "$GODOT" --headless --path "$PROJECT" --import >/dev/null 2>&1 || true

# Same manifest swap as run-bench.sh: the official binary loads the `macos.debug` entry, point it at the release one.
MANIFEST="$PROJECT/godot_kotlin_sample.gdextension"
LIB="${KOGOT_LIB:-bin/macosArm64/release/libgodot_kotlin_sample.dylib}"
[[ -f "$PROJECT/$LIB" ]] || { echo "missing $PROJECT/$LIB: build the release library first" >&2; exit 3; }
BACKUP="$(mktemp)"; cp "$MANIFEST" "$BACKUP"
trap 'cp "$BACKUP" "$MANIFEST"; rm -f "$BACKUP"' EXIT
printf '[configuration]\nentry_symbol = "godot_kotlin_init"\ncompatibility_minimum = "4.7.1"\n\n[libraries]\nmacos.debug.arm64 = "res://%s"\nmacos.release.arm64 = "res://%s"\n' "$LIB" "$LIB" >"$MANIFEST"

"$GODOT" --path "$PROJECT" "$@" res://bunnymark/Benchmarker.tscn -- --bench="$BENCH" --lang="$LANGUAGE" 2>&1
