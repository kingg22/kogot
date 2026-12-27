#!/usr/bin/env bash
# Runs SpriteBench headless N times and prints mean/stddev across runs. It never builds: build the release library
# first (module by module, see docs/benchmarking.md).
# Usage: tools/benchmark/run-bench.sh <kotlin|gdscript> [full|empty|none] [runs]   (none: gdscript only)
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/../.."

ENGINE="${1:?kotlin or gdscript}"
MODE="${2:-full}"
RUNS="${3:-5}"
GODOT="${GODOT_BIN:?set GODOT_BIN to the Godot executable}"
case "$ENGINE" in
  kotlin) PROJECT=mi-juego-prueba; [[ "$MODE" != none ]] || { echo "mode none is gdscript only" >&2; exit 2; } ;;
  gdscript) PROJECT=tools/benchmark/gdscript ;;
  *) echo "unknown engine: $ENGINE" >&2; exit 2 ;;
esac
[[ -d "$PROJECT/.godot" ]] || "$GODOT" --headless --path "$PROJECT" --import >/dev/null 2>&1 || true

# The official Godot binary is a debug build: it loads the `macos.debug` entry. Point it at the release library for
# the run (and put the manifest back on exit), otherwise a stale debug library is measured and may never quit.
if [[ "$ENGINE" == kotlin ]]; then
  MANIFEST="$PROJECT/godot_kotlin_sample.gdextension"
  LIB=bin/macosArm64/release/libgodot_kotlin_sample.dylib
  [[ -f "$PROJECT/$LIB" ]] || { echo "missing $PROJECT/$LIB: build the release library first" >&2; exit 3; }
  BACKUP="$(mktemp)"; cp "$MANIFEST" "$BACKUP"
  trap 'cp "$BACKUP" "$MANIFEST"; rm -f "$BACKUP"' EXIT
  printf '[configuration]\nentry_symbol = "godot_kotlin_init"\ncompatibility_minimum = "4.7.1"\n\n[libraries]\nmacos.debug.arm64 = "res://%s"\nmacos.release.arm64 = "res://%s"\n' "$LIB" "$LIB" >"$MANIFEST"
fi

results=""
for i in $(seq 1 "$RUNS"); do
  line="$(KOGOT_BENCH=1 KOGOT_BENCH_MODE="$MODE" "$GODOT" --headless --path "$PROJECT" --quit-after 2000 2>&1 | grep -m1 '^KOGOT_BENCH ' || true)"
  [[ -n "$line" ]] || { echo "run $i: no KOGOT_BENCH line" >&2; exit 4; }
  results+="${line#KOGOT_BENCH }"$'\n'
done
printf '%s' "$results" | jq -rs --arg name "$ENGINE/$MODE" '
  def stat(f): [.[] | f] as $v | ($v | add / length) as $m
    | "\($m * 100 | round / 100) +-\(($v | map((. - $m) * (. - $m)) | add / length | sqrt) * 100 | round / 100)";
  "\($name): mean \(stat(.mean_ms)) | p50 \(stat(.p50_ms)) | p95 \(stat(.p95_ms)) | p99 \(stat(.p99_ms)) | gcs \(stat(.gcs))\(if .[0].wall_mean_ms then " | wall mean \(stat(.wall_mean_ms))" else "" end)"'
