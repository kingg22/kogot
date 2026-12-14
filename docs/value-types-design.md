# Diseño: built-ins de datos planos como valores de Kotlin

Estado: propuesta, sin implementar. Basado en lectura de `extension_api.json` 4.7.2, del generador y del código de Godot
4.7.2. Sobre tiempos, ver `docs/benchmarking.md`.

## Alcance

17 tipos: `Vector2/2i/3/3i/4/4i`, `Rect2/2i`, `AABB`, `Basis`, `Transform2D/3D`, `Projection`, `Plane`, `Quaternion`,
`Color` y `RID`. No tienen destructor ni recursos propios, y ninguno tiene métodos de instancia que se modifiquen a sí
mismos. `String`, `Array`, `Dictionary`, `Callable`, `Signal` y `Packed*Array` quedan como están: poseen memoria nativa.

## Qué hace el motor con la memoria

- En `ptrcall` hace `reinterpret_cast` directo (`core/variant/method_ptrcall.h`). No hay marcas, cabeceras ni
  comprobación de tamaño o alineación.
- No se encontró que retenga punteros a tipos de valor después de la llamada.
- Por tanto, un buffer temporal propio es válido si tiene el tamaño, orden, precisión y alineación exactos y vive hasta
  que la llamada termina. Si no, no hay error: hay datos basura o lectura y escritura fuera de rango.

| Trampa | Detalle |
|---|---|
| `Basis` es por filas | `Vector3 rows[3]`. `x`, `y`, `z` de la API son **columnas**. |
| `float` suelto en `ptrcall` | Viaja como `double` de 8 bytes, aunque el miembro sea `float`. |
| `Color` | Siempre 4 `float`, también en builds `double`. |
| Precisión | `real_t` cambia tamaños y offsets (`float_*` frente a `double_*`). |

## Representación

| Tipo | Representación | Motivo |
|---|---|---|
| `Vector2` (precisión simple), `Vector2i` | `value class` sobre `Long` | 8 bytes: sin asignaciones en uso directo |
| `RID` | `value class` sobre `Long` | Es un `uint64_t` |
| `Vector2` (precisión doble) | clase inmutable | 16 bytes, no cabe en `Long` |
| Resto, incluido `AABB` | clase final, solo `val` | 12 a 128 bytes |

El generador elige por tamaño y precisión. La API fuente es la misma en ambos casos; las librerías ya son distintas por
precisión, porque `x` es `Float` o `Double`.

Las clases inmutables tienen la misma representación en memoria que una full value class de hoy (un objeto en el heap).
Se escriben sin `var`, sin depender de identidad y con `equals`/`hashCode`/`toString` generados, para poder añadir
`value` cuando la función sea estable. No se promete compatibilidad binaria en ese cambio.

`-Xfull-value-classes` hoy no se recomienda en la API pública: marca la librería como pre-release y obliga a cada
consumidor a usar `-Xskip-prerelease-check`. Puede ser una opción experimental del generador.

Los compuestos guardan sus partes (`AABB(position: Vector3, size: Vector3)`), así que leer uno del motor crea hasta 3
objetos. La alternativa (campos planos) se evalúa solo si la medición lo pide.

```kotlin
value class Vector2 private constructor(private val bits: Long) {
    constructor(x: Float, y: Float)
    val x: Float
    val y: Float
    fun copy(x: Float = this.x, y: Float = this.y): Vector2
}

class AABB(val position: Vector3, val size: Vector3) {
    val end: Vector3
    fun copy(position: Vector3 = this.position, size: Vector3 = this.size): AABB
}
```

## Frontera con el motor

Un único códec generado por tipo, con los offsets y el tamaño del JSON, es el **único** código que toca memoria:

```kotlin
internal fun AABB.writeTo(ptr: CPointer<ByteVar>)
internal fun readAABB(ptr: CPointer<ByteVar>): AABB
```

- Argumentos: reservar, `writeTo`, llamar. Retornos: reservar, llamar, `read`.
- Primera versión con `memScoped`. Después, un buffer por hilo con disciplina de pila (seguro ante reentrada). Que
  `memScoped` explique los GC restantes del prototipo es una hipótesis sin medir.
- Argumentos de métodos virtuales: se copian al entrar. Hoy son vistas sobre memoria del motor que el usuario puede
  guardar.
- Comprobación al iniciar: la precisión del motor debe coincidir con la de la librería. No se encontró ninguna en
  `binding/` ni `runtime/`.

## Cambios de comportamiento

- Desaparecen los setters (`v.x = 1` pasa a `v = v.copy(x = 1f)`). Los de miembros calculados (`Color.h`, `r8`) pasan a
  funciones `withH()`.
- Las constantes (`Vector2.ZERO`) dejan de ser una instancia mutable compartida.
- `==` compara como `Float.equals` de Kotlin (`-0f != 0f`, `NaN == NaN`), distinto del operador de Godot. Una
  `value class` estable no permite redefinir `equals` ("reserved for future releases", comprobado con el compilador).
- Hay boxing al usar el tipo como nullable, genérico o interfaz (arrays tipados, `Variant`).

## Fallos previos encontrados (corregidos en `fix/basis-columns-real-t`)

1. `Basis.x/y/z` leían y escribían **filas** donde Godot usa columnas. Ahora usan los accesores del motor.
2. Estructuras nativas: `real_t` de 8 bytes, built-ins alineados según su tamaño y enums de 8 bytes. 7 de 14 tenían
   offsets distintos a los de C++.

## Pruebas

- Codegen: suma de miembros igual al tamaño, en las 4 configuraciones.
- En Godot: ida y vuelta por tipo con valores distintos en cada campo, contrastados con lo que ve el motor.
- Bytes centinela tras cada buffer para detectar escrituras fuera de rango.
- Doble precisión quedará sin probar en ejecución si no se compila un Godot `precision=double`.

## Fases (máximo 5 archivos cada una, con aprobación entre ellas)

0. Corregir los dos fallos previos, con prueba.
1. Códecs y pruebas de layout, sin cambiar la API.
2. a) Hacer que todos los puntos de llamada pasen por los códecs, aún con los tipos actuales.
   b) Cambiar la representación de `Vector2`, `Vector2i` y `RID`. Medir.
3. Resto de tipos como clases inmutables, incluido `AABB`. Medir.
4. Buffer por hilo en lugar de `memScoped`. Medir.
5. Opcional: matemáticas en Kotlin y full value classes experimentales.
