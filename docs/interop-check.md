# Interoperabilidad Kotlin ↔ GDScript y clases `*Extension` del motor

Medido en Godot 4.7.2 oficial (headless, Linux x86_64) con `InteropTest`
(`mi-juego-prueba/kotlin_native_game/src/nativeTest/kotlin/interop/`). El GDScript va dentro del test: llama a las
clases Kotlin de `InteropFixtures.kt` y comprueba, desde GDScript, cada valor que cruza la frontera en las dos
direcciones.

Resultado actual: **todos PASS**; los bugs abiertos se comprueban con `assertKnownBug`. No hay crash.

## Qué funciona

| Dirección | Mecanismo | Verificado |
|---|---|---|
| GDScript → Kotlin | `@ExportMethod` | Como parámetros: `Int`, `Long`, `Short`, `Float`, `Double`, `Boolean`, `String` (con texto no ASCII), `GodotString` y los builtins de Godot (vectores, rects, transforms, `Color`, `StringName`, `NodePath`, `RID`, `Callable`, `Signal`, `Array` con o sin tipo, `Dictionary`, los `Packed*Array`), cada uno con ida y vuelta. Un builtin nullable recibe `null`. Un parámetro con elementos tipados (`GodotArray<Long>`, `Dictionary<String, Long>`) solo acepta un contenedor tipado. Retornos, además, de `Variant`, con el tipo de Variant correcto (`typeof`). `Byte` no está admitido. |
| GDScript → Kotlin | parámetro `Variant` | Llegan `Color`, `Array` (con o sin tipo), `Dictionary`, `PackedInt32Array`, objetos y `null`, con su tipo y valor. Un `Array` se pasa por referencia: lo que Kotlin agrega, GDScript lo ve. |
| GDScript → Kotlin | objetos | Kotlin recibe **la misma instancia** (`===`) que ya conoce: identidad canónica a través de la frontera. |
| GDScript → Kotlin | llamada con tipos estáticos (`ptrcall`) | Los mismos tipos de parámetro y retorno devuelven los mismos valores que sin tipos, también desde una clase GDScript que hereda de Kotlin. |
| GDScript ↔ Kotlin | `@Export` | `Int`, `String` y `Float`: valor por defecto, set y get desde GDScript, también con tipos estáticos. |
| Kotlin → GDScript | `Object.call` | Kotlin llama a un método GDScript y recibe su retorno. |
| Kotlin → GDScript | `@RegisterSignal` | La señal emitida en Kotlin llega a un handler GDScript con sus argumentos. |
| Herencia cruzada | `class GdChild extends InteropTarget` | Una clase GDScript hereda de una clase Kotlin, llama a sus métodos y sigue siendo `InteropTarget` para el motor. |

## Clases `*Extension` del motor

No son GDExtension. Son clases del motor cuyos virtuales `_xxx` se implementan para reemplazar una pieza del motor. Hay
31 en 4.7.2. Probadas en vivo, desde GDScript:

| Clase | Prueba | Resultado |
|---|---|---|
| `ImageFormatLoaderExtension` | `add_format_loader()` y luego `Image.load_from_file("*.kimg")`. Kotlin lee el archivo con el `FileAccess` que le pasa el motor y escribe los píxeles en el `Image`. | Funciona: tamaño, píxeles y número de llamadas correctos. |
| `MultiplayerAPIExtension` | `get_tree().set_multiplayer(...)`. `multiplayer.get_unique_id()`, `get_peers()`, `get_remote_sender_id()`, `Node.rpc()` y `rpc_id()`. | Funciona. Kotlin recibe el RPC con sus argumentos y lo reenvía a GDScript (`callv`). El `Error` que devuelve Kotlin llega a GDScript, y el motor llama a `_poll` en cada frame. |
| `StreamPeerExtension` | `get_available_bytes()` y `get_data()` | `_get_available_bytes` funciona. **`_get_data` nunca se llama** (#249). Godot avisa `StreamPeerExtension::_get_data is unimplemented!`. |

Hay **37 virtuales** de las `*Extension` que kogot no despacha, porque reciben punteros crudos (`const uint8_t*`), structs
nativos (`PhysicsServer2DExtensionRayResult*`, `Glyph*`) o arrays tipados de builtins (`typedarray::RID`). Se generan
igual como `open fun`, así que sobrescribirlos compila pero no hace nada (#249). Por eso, hoy no se pueden usar:

- los datos de `StreamPeerExtension`, `PacketPeerExtension`, `MultiplayerPeerExtension` y `WebRTCDataChannelExtension`;
- las consultas de `PhysicsDirectSpaceState2D/3DExtension`;
- partes de `TextServerExtension`.

El resto de las `*Extension` se despacha por completo.

## Límites de las llamadas tipadas

- Un `ptrcall` no puede devolver un error: si Kotlin rechaza un argumento (p. ej. `null` en un parámetro no nullable), se
  imprime el error y el script sigue con el valor por defecto.
- Un objeto **ya liberado** llega como puntero sin validar y puede referirse a otro objeto. Godot hace lo mismo con sus
  propios métodos (`add_child`). Sin tipos, kogot lo rechaza.
- El retorno de un `ptrcall` ya tiene su tipo y no puede llevar `null`, así que el procesador rechaza los retornos
  anulables de valor (`Int?`, `String?`, `Vector2?`…, `KOGOT-106`). Para un valor que puede faltar se devuelve `Variant`.
  Los objetos (`Node?`) y los parámetros anulables sí reciben y entregan `null`.
- Sin tipos exactos no se convierte `int` a `float`: un `int` en un parámetro `Float` se rechaza.

## Bugs encontrados

| Issue | Severidad | Qué pasa |
|---|---|---|
| #248 | media | No se puede escribir un `@ExportMethod` que no devuelva nada (`Unit`), ni uno con parámetros o retorno de objeto. |
| #249 | media | Los 37 virtuales de `*Extension` que no se despachan, en silencio. |
| #250 | baja | `getValue<GodotArray<Long>>()` o `getValue<Dictionary<String, Long>>()` sobre un contenedor sin tipo lanza *"Expected class GodotArray but got class GodotArray"*, y GDScript lo reporta como *"Nonexistent function"*. |

## Cómo está escrita la prueba, por los bugs de arriba

- Las comprobaciones sin tipos usan variables **sin tipo** (van por `call_func`); las de `t_typed_*` declaran todos los
  tipos para que GDScript use `ptrcall`.
- En lugar de devolver objetos se compara la identidad del lado Kotlin (#248).
- Las clases `*ServerExtension` no se instancian aquí: instanciar una reemplaza el singleton del motor (ver
  `docs/inheritance-matrix.md`).

Cuando se corrijan #245–#248, esta escena debería pasar a usar tipos estáticos y los tipos directos.
