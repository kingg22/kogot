# Java FFM backend (spike)

A minimal, hand-written GDExtension backend on `java.lang.foreign`, built to measure it against Kotlin/Native before
investing in code generation. It is not a usable binding.

## Run it

Needs a JDK 25 toolchain and Godot 4.7.2. macOS is tested; Linux is wired but has not been run.

```bash
GODOT_BIN=/path/to/Godot ./gradlew :jvm-ffm:native-register:runSpike
```

The launcher (`native-register/`, C) embeds the JVM, `ffm/` generates the bindings with jextract, `runtime/` registers
`SpikeNode : Node`, and `sample/` is the Godot project with the benchmark scripts.

## Results

Measured on macOS arm64, Godot 4.7.2 headless, GraalVM CE 25.0.2, Kotlin/Native in release mode. The Kotlin/Native
node was a temporary class in `mi-juego-prueba`, built with the real kogot processor.

| Measure                                       | Kotlin/Native | Java FFM |
|-----------------------------------------------|---------------|----------|
| Startup of an empty scene (no extension: 136 ms) | 136 ms     | 236 ms   |
| Peak memory at startup (no extension: 109 MB) | 113 MB        | 218 MB   |
| Engine calls `_process`                       | 28 ns         | 47 ns    |
| Call to the engine, same hand-written code    | 8-9 ns        | 7-10 ns  |
| Call to the engine, kogot generated code      | 39-97 ns      | n/a      |
| `ClassDB.instantiate` + `free` (`Node`: 123 ns) | 1039 ns     | 277 ns   |
| `Node()` + destroy from Kotlin                | 597 ns        | 83 ns    |
| Extra memory per live object over `Node`      | ~1200 B       | ~190 B   |

**The last three rows are not like for like.** Kotlin/Native runs the complete binding: instance bindings, object
identity, wrappers, ownership and construction context. The spike keeps an instance table and nothing else, so its
numbers are a floor that a real JVM binding will not reach. Startup of the Kotlin/Native side used the small
`kotlin-native:sample` library.

## Not covered

Instance bindings and object identity, `RefCounted` lifetime, non-primitive arguments, signals, properties, exported
methods, threads, the editor, shipping a JRE, and Android (which needs JNI, as ART has no `java.lang.foreign`).
