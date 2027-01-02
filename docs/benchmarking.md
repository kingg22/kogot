# Benchmarking (SpriteBench)

20 000 sprites, 100 warm-up frames, 1 000 measured frames (Godot `delta`). `KOGOT_BENCH=1` prints one
`KOGOT_BENCH {json}` line and quits. `KOGOT_BENCH_MODE=empty` makes each sprite's `_process` do nothing.
The GDScript reference lives in `tools/benchmark/gdscript/` (extra mode `none`: sprites without script).

## Running

Build the release library first, one module at a time (the release link needs about 14 GB of heap):

```bash
./gradlew -Dorg.gradle.jvmargs=-Xmx14g :kotlin-native:api:generated:compileKotlinMacosArm64
```

```bash
./gradlew -Dorg.gradle.jvmargs=-Xmx14g :mi-juego-prueba:kotlin_native_game:compileKotlinMacosArm64
```

```bash
./gradlew -Dorg.gradle.jvmargs=-Xmx14g -Pkogot.exportLink=true -Pkogot.exportRelease=true :mi-juego-prueba:kotlin_native_game:export:copyKogotBinaryMacosArm64Release
```

Then, with `GODOT_BIN` set:

```bash
tools/benchmark/run-bench.sh kotlin full 5
```

The script never builds. For `kotlin` it temporarily points the `macos.debug` entry of the `.gdextension` at the
release library (the official Godot binary loads the debug entry) and restores the file on exit.

## Two traps

- A headless Godot pads every frame to `run/low_processor_mode_sleep_usec` (6 900 us). Both projects set it to 0.
  The 7.4 ms "dispatch floor" of #263 was measured with that padding.
- Without the manifest swap, a stale debug library is measured.

## Results

Apple M5, official Godot 4.7.2 headless, kogot release, `cms` GC, `main` at c4ef10ae, mean of 5 runs.

| Case | mean ms | p50 | p95 | p99 | GCs |
|---|---|---|---|---|---|
| no script (engine only) | 0.001 | 0.001 | 0.001 | 0.001 | 0 |
| GDScript, empty `_process` | 1.55 | 1.47 | 2.05 | 2.33 | 0 |
| kogot, empty `_process` | 1.13 | 1.07 | 1.67 | 1.72 | 0 |
| GDScript, movement | 3.58 | 3.53 | 3.90 | 4.70 | 0 |
| kogot, movement | 18.27 | 17.30 | 37.51 | 48.32 | 136 |
| kogot, movement, value-class vector prototype | 3.44 | 3.40 | 3.61 | 4.62 | 23 |
| kogot, movement, same prototype with a two-field full value class | 3.85 | 3.65 | 4.88 | 7.00 | 57 |

The two-field row replaces the `Long` of the prototype with `value class V2(val x: Float, val y: Float)`
(`-Xfull-value-classes`, experimental). The flag marks the klib as pre-release, so the generated export project also
needs `-Xskip-prerelease-check`. Its mean has a larger spread (+-0.38 against +-0.07) and its p99 is noisy (+-5 ms);
the higher GC count is the stable difference: some of these values are allocated on the heap.

The prototype is `Sprite.kt` / `SpriteBench.kt` from `experiment/spritebench-value-vector2` (6f346638): a
`value class` over a `Long` for the math and one reused engine `Vector2` per sprite to call the setter. It is
hand-written in the game, not a change to the generated API, and only covers a two-float vector.

Virtual call dispatch is not the bottleneck: kogot is cheaper than GDScript there (about 56 vs 78 ns per sprite).
The body of `_process` is: about 17 ms per frame in kogot against 2 ms in GDScript (about 860 vs 100 ns per sprite).
How that splits between allocations, call marshalling and GC is not measured here.

## `Vector2` generated as a value class

2026-12-27, same machine and Godot, `experiment/vector2-value-class`, mean of 5 runs. The generated `Vector2` is a
`value class` over a `Long` with its math in Kotlin; `Sprite.kt` is unchanged ordinary code
(`pos += Vector2(cos(angle), sin(angle)) * speed * delta; position = pos`).

| Case | mean ms | p50 | p95 | p99 | GCs |
|---|---|---|---|---|---|
| no script (engine only) | 0.00 | 0.00 | 0.00 | 0.00 | 0 |
| GDScript, empty `_process` | 1.41 | 1.39 | 1.49 | 1.49 | 0 |
| kogot, empty `_process` | 0.95 | 0.95 | 0.98 | 1.01 | 0 |
| GDScript, movement | 3.50 | 3.50 | 3.58 | 3.63 | 0 |
| kogot, movement, generated value class | 3.52 | 3.51 | 3.68 | 3.70 | 27 |

`main` was not rebuilt that day; its 18.27 ms above comes from the earlier run, with GDScript then at 3.58.

Only `Vector2` changed. Code that works with `Vector3`, `Color`, `Transform2D` or any other builtin still allocates.

## `Vector2i` and `RID` generated as value classes

2027-01-01, Apple M5, official Godot 4.7.2 headless, kogot **debug** test library (so only before/after compares),
one machine, 200 000 iterations, three runs each. The probes are not part of the repository.

| Loop body | Before | After |
|---|---|---|
| `acc = acc + Vector2i(i, 1); sum += acc.x` | ~2 050 ns | ~33 ns |
| `node.getCanvasItem().isValid()` (engine call returning a `RID`) | ~910 ns | ~99 ns |

## Bunnymark

The five benchmarks of `utopia-rise/godot-kotlin-jvm` (`harness/bunnymark`, MIT): GDScript originals in
`mi-juego-prueba/bunnymark/`, the kogot port in `Bunnymark.kt`. The score is the number of bunnies held at 60 fps.

```bash
GODOT_BIN=/path/to/Godot tools/benchmark/run-bunnymark.sh BunnymarkSprites kogot   # add --headless for no window
```

2026-12-27, Apple M5, official Godot 4.7.2 (editor binary, not an exported release as upstream uses), project settings
of `mi-juego-prueba`, no warm-up, mean of 3 runs. Includes the ptrcall width fix; kogot numbers measured before it are
invalid.

| Benchmark   | Window: GDScript | Window: kogot | Headless: GDScript | Headless: kogot |
|-------------|------------------|---------------|--------------------|-----------------|
| SceneTree   | 34 383           | 6 505         | 68 675             | 8 066           |
| Sprites     | 33 008           | 31 611        | 60 298             | 59 119          |
| DrawTexture | 55 746           | 32 805        | 85 283             | 45 929          |
| Scripts     | 33 038           | 23 069        | 66 401             | 42 064          |
| Computation | 21 895           | 30 116        | 32 051             | 44 859          |

`DrawTexture` again after the builtin default arguments were shared (window, 5 alternated runs, **median**; some runs
jumped about 1.5x in all three variants, so the mean is not representative): 32 669 before, 68 516 after, GDScript
55 363.

## Engine method calls (ptrcall)

2026-12-29, Apple M5, official Godot 4.7.2 headless, release libraries, median of 9 rounds of 1 000 000 calls, ns per
call. The probes are not part of the repository.

| Method | kogot, `memScoped` | kogot, `kogot_ptrcall_*` | GDScript | godot-rust | graphics.gd (Go) | Java FFM, arena per call / reused | C |
|---|---|---|---|---|---|---|---|
| `Node.get_child_count` (default argument) | 95 | 14 | 19 | 16 | 28 | 88 / 10 | 3.1 |
| `Node.get_process_priority` | 39 | 13 | 12 | 15 | 8.2 | 37 / 8.4 | 1.9 |
| `Node.set_process_priority` | 73 | 19 | 10 | 16 | 8.4 | 55 / 8.8 | 3.0 |
| `Node2D.set_position` | 87 | 30 | | | | | |
| `Node2D.get_position` | 48 | 17 | | | | | |

- GDScript includes about 2.5 ns of its own loop.
- godot-rust: release, default safeguards (`balanced`), `api-4-7`.
- Go: `go build -buildmode=c-shared` with and without the runtime overlay `gd` applies; both gave the same figures.
- Java FFM: JDK 25 started inside Godot by a small C extension; it is not the paused `jvm-ffm` module.
- C: a plain ptrcall with stack slots, the floor.

What is left in kogot, measured by adding one read at a time to the bare C call (2.5 ns): the `lazy` with the address
of `ptrcall` adds about 4 ns, the `lazy` of the method bind about 3 ns and `rawPtr` about 0.5 ns.
