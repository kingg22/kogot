@file:OptIn(ExperimentalForeignApi::class, ExperimentalGodotKotlin::class, ExperimentalGodotApi::class)

package io.github.kingg22.godot.test.interop

import io.github.kingg22.godot.api.EnumMask
import io.github.kingg22.godot.api.ExperimentalGodotApi
import io.github.kingg22.godot.api.ExperimentalGodotKotlin
import io.github.kingg22.godot.api.GodotError
import io.github.kingg22.godot.api.GodotNotification
import io.github.kingg22.godot.api.annotations.Export
import io.github.kingg22.godot.api.annotations.ExportMethod
import io.github.kingg22.godot.api.annotations.Godot
import io.github.kingg22.godot.api.annotations.RegisterSignal
import io.github.kingg22.godot.api.builtin.AABB
import io.github.kingg22.godot.api.builtin.Basis
import io.github.kingg22.godot.api.builtin.Callable
import io.github.kingg22.godot.api.builtin.Color
import io.github.kingg22.godot.api.builtin.Dictionary
import io.github.kingg22.godot.api.builtin.GodotArray
import io.github.kingg22.godot.api.builtin.GodotString
import io.github.kingg22.godot.api.builtin.NodePath
import io.github.kingg22.godot.api.builtin.PackedByteArray
import io.github.kingg22.godot.api.builtin.PackedColorArray
import io.github.kingg22.godot.api.builtin.PackedFloat32Array
import io.github.kingg22.godot.api.builtin.PackedFloat64Array
import io.github.kingg22.godot.api.builtin.PackedInt32Array
import io.github.kingg22.godot.api.builtin.PackedInt64Array
import io.github.kingg22.godot.api.builtin.PackedStringArray
import io.github.kingg22.godot.api.builtin.PackedVector2Array
import io.github.kingg22.godot.api.builtin.PackedVector3Array
import io.github.kingg22.godot.api.builtin.PackedVector4Array
import io.github.kingg22.godot.api.builtin.Plane
import io.github.kingg22.godot.api.builtin.Projection
import io.github.kingg22.godot.api.builtin.Quaternion
import io.github.kingg22.godot.api.builtin.RID
import io.github.kingg22.godot.api.builtin.Rect2
import io.github.kingg22.godot.api.builtin.Rect2i
import io.github.kingg22.godot.api.builtin.Signal
import io.github.kingg22.godot.api.builtin.StringName
import io.github.kingg22.godot.api.builtin.Transform2D
import io.github.kingg22.godot.api.builtin.Transform3D
import io.github.kingg22.godot.api.builtin.Variant
import io.github.kingg22.godot.api.builtin.VariantArray
import io.github.kingg22.godot.api.builtin.VariantDictionary
import io.github.kingg22.godot.api.builtin.Vector2
import io.github.kingg22.godot.api.builtin.Vector2i
import io.github.kingg22.godot.api.builtin.Vector3
import io.github.kingg22.godot.api.builtin.Vector3i
import io.github.kingg22.godot.api.builtin.Vector4
import io.github.kingg22.godot.api.builtin.Vector4i
import io.github.kingg22.godot.api.builtin.from
import io.github.kingg22.godot.api.builtin.getValue
import io.github.kingg22.godot.api.builtin.toGodotString
import io.github.kingg22.godot.api.builtin.toStringName
import io.github.kingg22.godot.api.core.GodotObject
import io.github.kingg22.godot.api.core.Node
import io.github.kingg22.godot.api.core.refcounted.FileAccess
import io.github.kingg22.godot.api.core.refcounted.Image
import io.github.kingg22.godot.api.core.refcounted.ImageFormatLoader
import io.github.kingg22.godot.api.core.refcounted.ImageFormatLoaderExtension
import io.github.kingg22.godot.api.core.refcounted.MultiplayerAPIExtension
import io.github.kingg22.godot.api.core.refcounted.MultiplayerPeer
import io.github.kingg22.godot.api.core.refcounted.Resource
import io.github.kingg22.godot.api.core.refcounted.StreamPeerExtension
import io.github.kingg22.godot.api.signal.emit
import io.github.kingg22.godot.api.signal.signal
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.UByteVar

/*
 * Kotlin fixtures of `InteropTest`, ported from `InteropCheck.kt`. The names carry a `Test` prefix because the main
 * source set registers the original classes (`InteropTarget`, ...) under their own names in the same engine.
 */

/**
 * Calls in both directions: GDScript to Kotlin through `@ExportMethod`, `@Export` and a `@RegisterSignal` signal emitted
 * from Kotlin to a GDScript handler; Kotlin to GDScript through `Object.call` on a GDScript object.
 */
@Godot
class TestInteropTarget :
    Node(),
    GodotNotification {
    @Export var counter: Int = 0

    @Export var label: String = "kotlin"

    @Export var ratio: Float = 0.5f

    @Export var payload: Variant = Variant()

    @RegisterSignal
    val pinged by signal<(value: Long, text: String) -> Unit>()

    override fun _notification(what: Int) {
        if (what == NOTIFICATION_PREDELETE.toInt()) pinged.close()
    }

    @ExportMethod
    fun addInts(a: Int, b: Int): Int = a + b

    /** `vararg` is not supported yet: registered as a single `Int` argument. */
    @ExportMethod
    fun sumVararg(vararg values: Int): Int = values.sum()

    @ExportMethod
    fun bigNumber(): Long = 5_000_000_001L

    @ExportMethod
    fun half(value: Float): Double = value / 2.0

    @ExportMethod
    fun negate(value: Boolean): Boolean = !value

    @ExportMethod
    fun greet(name: String): String = "Hola, $name, desde Kotlin"

    @ExportMethod
    fun scale(vector: Vector2, factor: Float): Vector2 = Vector2(
        vector.x * factor.toDouble(),
        vector.y * factor.toDouble(),
    )

    @ExportMethod
    fun cross(a: Vector3, b: Vector3): Vector3 = a.cross(b)

    @ExportMethod
    fun invert(color: Color): Color = Color(1.0 - color.r, 1.0 - color.g, 1.0 - color.b, color.a.toDouble())

    @ExportMethod
    fun sumArray(values: VariantArray): Long = values.use { array -> array.sumOf { it.getValue<Long>() } }

    @ExportMethod
    fun sumTyped(values: GodotArray<Long>): Long = values.use { it.sum() }

    @ExportMethod
    fun makeArray(count: Int): VariantArray {
        val array = VariantArray()
        for (i in 0 until count) array.append(i.toLong())
        array.append("end")
        return array
    }

    /** Godot arrays are references: the caller must see the element appended here. Returns the new size. */
    @ExportMethod
    fun appendTo(values: VariantArray): Long = values.use { array ->
        array.append(99L)
        array.size.toLong()
    }

    @ExportMethod
    fun describe(map: VariantDictionary): String = map.use { dictionary ->
        dictionary.entries
            .map { (key, value) -> key.toString() to value.toString() }
            .sortedBy { it.first }
            .joinToString(",") { "${it.first}=${it.second}" }
    }

    @ExportMethod
    fun makeDictionary(): Dictionary<String, Long> = Dictionary<String, Long>().apply {
        put("uno", 1L)
        put("dos", 2L)
    }

    @ExportMethod
    fun doubled(values: PackedInt32Array): PackedInt32Array = values.use { source ->
        val result = PackedInt32Array()
        for (i in 0 until source.size()) {
            val _ = result.append(source.get(i) * 2)
        }
        result
    }

    /** An object through a `Variant` parameter: the name of the node, or `<null>`. */
    @ExportMethod
    fun nodeName(node: Variant): String = (node.toObjectOrNull() as? Node)?.name?.toString() ?: "<null>"

    /**
     * Object identity across the boundary, seen from Kotlin: the object GDScript passed is the very same Kotlin
     * instance as the parent node.
     */
    @ExportMethod
    fun isParent(value: Variant): Boolean = value.toObjectOrNull() === getParent()

    @ExportMethod
    fun nameOrNull(node: Node?): String = node?.name?.toString() ?: "<null>"

    @ExportMethod
    fun typedName(node: Node): String = node.name.toString()

    /** Hands the very object it received back to GDScript. */
    @ExportMethod
    fun echoNode(node: Node?): Node? = node

    @ExportMethod
    fun echoResource(resource: Resource?): Resource? = resource

    @ExportMethod
    fun parentNode(): Node = getParent()

    @ExportMethod
    fun addLongs(a: Long, b: Long): Long = a + b

    @ExportMethod
    fun addDoubles(a: Double, b: Double): Double = a + b

    @ExportMethod
    fun nextShort(value: Short): Short = (value + 1).toShort()

    @ExportMethod
    fun swapAxes(vector: Vector2i): Vector2i = Vector2i(vector.y.toLong(), vector.x.toLong())

    @ExportMethod
    fun upper(name: StringName): StringName = name.toString().uppercase().toStringName()

    @ExportMethod
    fun echoVariant(value: Variant): Variant = value

    @ExportMethod
    fun resetCounter() {
        counter = 0
    }

    /** A `Variant` parameter keeps the Variant type GDScript sent: `"INT"`, `"STRING"`, `"NIL"`, ... */
    @ExportMethod
    fun variantType(value: Variant): String = value.getType().name

    /** A `Variant` parameter keeps the value GDScript sent. */
    @ExportMethod
    fun stringify(value: Variant): String = value.toString()

    /** Kotlin to GDScript: calls [method] on the parent (the GDScript node of the test) and returns what it returned. */
    @ExportMethod
    fun callParent(method: String, value: Int): Long = method.toStringName().use { name ->
        Variant.from(value.toLong()).use { argument -> getParent().call(name, argument).use { it.getValue<Long>() } }
    }

    /** Kotlin to GDScript through a signal: the GDScript handler receives both arguments. */
    @ExportMethod
    fun emitPing(value: Int, text: String): Boolean {
        val _ = pinged.emit(value.toLong(), text)
        return true
    }
}

/** A method declared in an interface is exposed by the `@Godot` class that implements it. */
interface TestShapesContract {
    @ExportMethod
    fun fromInterface(): String = "interface"
}

/** The shapes of `@ExportMethod` function that are supported, see `ExportMethodShapesTest` for the rejected ones. */
@Godot
class TestMethodShapes :
    Node(),
    TestShapesContract {
    @ExportMethod
    fun expressionBody() = 42

    @ExportMethod
    operator fun plus(value: Int): Int = value + 1

    @ExportMethod
    infix fun times(value: Int): Int = value * 2

    @Suppress("NOTHING_TO_INLINE") // only to check an inline function can be exported
    @ExportMethod
    inline fun inlined(): Int = 3

    @ExportMethod
    tailrec fun countDown(value: Int): Int = if (value <= 0) 100 else countDown(value - 1)

    @ExportMethod
    internal fun internalMethod(): Int = 5

    @ExportMethod
    fun describeNumber(value: Int?): String = value.toString()

    @ExportMethod
    fun describeText(value: String?): String = value.toString()

    /** How to return a value that may be missing: a nullable `Int` or `String` return is rejected (KOGOT-106). */
    @ExportMethod
    fun noValue(): Variant = Variant()

    /** What GDScript passes a lambda to: a `Callable`, since a Kotlin function type cannot be a parameter. */
    @ExportMethod
    fun applyTo(callback: Callable, value: Int): Long = callback.use { callable ->
        Variant.from(value.toLong()).use { argument -> callable.call(argument).use { it.getValue<Long>() } }
    }
}

/**
 * One `@ExportMethod` per builtin parameter type, so the native build compiles the binding of each of them (the
 * processor tests run on the JVM and cannot), and one call per type checks the value survives both directions.
 */
@Godot
class TestTypeEcho : Node() {
    @ExportMethod
    fun echoStringName(value: StringName): StringName = value

    @ExportMethod
    fun echoNodePath(value: NodePath): NodePath = value

    @ExportMethod
    fun echoVector2(value: Vector2): Vector2 = value

    @ExportMethod
    fun echoVector2i(value: Vector2i): Vector2i = value

    @ExportMethod
    fun echoVector3(value: Vector3): Vector3 = value

    @ExportMethod
    fun echoVector3i(value: Vector3i): Vector3i = value

    @ExportMethod
    fun echoVector4(value: Vector4): Vector4 = value

    @ExportMethod
    fun echoVector4i(value: Vector4i): Vector4i = value

    @ExportMethod
    fun echoRect2(value: Rect2): Rect2 = value

    @ExportMethod
    fun echoRect2i(value: Rect2i): Rect2i = value

    @ExportMethod
    fun echoTransform2D(value: Transform2D): Transform2D = value

    @ExportMethod
    fun echoTransform3D(value: Transform3D): Transform3D = value

    @ExportMethod
    fun echoPlane(value: Plane): Plane = value

    @ExportMethod
    fun echoQuaternion(value: Quaternion): Quaternion = value

    @ExportMethod
    fun echoAABB(value: AABB): AABB = value

    @ExportMethod
    fun echoBasis(value: Basis): Basis = value

    @ExportMethod
    fun echoProjection(value: Projection): Projection = value

    @ExportMethod
    fun echoColor(value: Color): Color = value

    @ExportMethod
    fun echoRID(value: RID): RID = value

    @ExportMethod
    fun echoCallable(value: Callable): Callable = value

    @ExportMethod
    fun echoSignal(value: Signal): Signal = value

    @ExportMethod
    fun echoArray(value: VariantArray): VariantArray = value

    @ExportMethod
    fun echoTypedArray(value: GodotArray<Long>): GodotArray<Long> = value

    @ExportMethod
    fun echoDictionary(value: Dictionary<String, Long>): Dictionary<String, Long> = value

    @ExportMethod
    fun echoPackedByteArray(value: PackedByteArray): PackedByteArray = value

    @ExportMethod
    fun echoPackedInt32Array(value: PackedInt32Array): PackedInt32Array = value

    @ExportMethod
    fun echoPackedInt64Array(value: PackedInt64Array): PackedInt64Array = value

    @ExportMethod
    fun echoPackedFloat32Array(value: PackedFloat32Array): PackedFloat32Array = value

    @ExportMethod
    fun echoPackedFloat64Array(value: PackedFloat64Array): PackedFloat64Array = value

    @ExportMethod
    fun echoPackedStringArray(value: PackedStringArray): PackedStringArray = value

    @ExportMethod
    fun echoPackedVector2Array(value: PackedVector2Array): PackedVector2Array = value

    @ExportMethod
    fun echoPackedVector3Array(value: PackedVector3Array): PackedVector3Array = value

    @ExportMethod
    fun echoPackedVector4Array(value: PackedVector4Array): PackedVector4Array = value

    @ExportMethod
    fun echoPackedColorArray(value: PackedColorArray): PackedColorArray = value

    @ExportMethod
    fun echoGodotString(value: GodotString): GodotString = value

    @ExportMethod
    fun orNone(tint: Color?, count: Long?): String = "${tint == null},${count == null}"
}

/**
 * An `ImageFormatLoaderExtension`: after `add_format_loader()`, `Image.load_from_file("*.kimg")` reads the file through
 * Kotlin. Format: width and height as 32-bit integers, then one RGBA8 colour that fills the image.
 */
@Godot
class TestKotlinImageLoader : ImageFormatLoaderExtension() {
    private var loads = 0

    override fun _getRecognizedExtensions(): PackedStringArray =
        PackedStringArray().apply { "kimg".toGodotString().use { val _ = append(it) } }

    override fun _loadImage(
        image: Image?,
        fileaccess: FileAccess?,
        flags: EnumMask<ImageFormatLoader.LoaderFlags>,
        scale: Float,
    ): GodotError {
        if (image == null || fileaccess == null) return GodotError.UNAVAILABLE
        val width = fileaccess.get32().toInt()
        val height = fileaccess.get32().toInt()
        if (width <= 0 || height <= 0) return GodotError.FILE_CORRUPT
        val rgba = List(4) { fileaccess.get8().toLong() }
        PackedByteArray().use { data ->
            repeat(width * height) { rgba.forEach { val _ = data.append(it) } }
            image.setData(width, height, false, Image.Format.RGBA8, data)
        }
        loads++
        return GodotError.OK
    }

    @ExportMethod
    fun loadCount(): Int = loads
}

/**
 * A `MultiplayerAPIExtension`: once set with `SceneTree.set_multiplayer()`, every `multiplayer.*` call and every
 * `Node.rpc()` of that tree goes through Kotlin. `_rpc` records the call and forwards it to the target object
 * (Kotlin to GDScript with the original arguments), and returns `ERR_UNAVAILABLE` for a method named `fail`.
 */
@Godot
class TestKotlinMultiplayer : MultiplayerAPIExtension() {
    private var lastRpc = ""
    private var polls = 0

    override fun _poll(): GodotError {
        polls++
        return GodotError.OK
    }

    override fun _setMultiplayerPeer(multiplayerPeer: MultiplayerPeer?) {}

    override fun _getMultiplayerPeer(): MultiplayerPeer? = null

    override fun _getUniqueId(): Int = 4242

    override fun _getPeerIds(): PackedInt32Array = PackedInt32Array().apply {
        val _ = append(1L)
        val _ = append(7L)
    }

    override fun _getRemoteSenderId(): Int = 9

    override fun _rpc(peer: Int, `object`: GodotObject?, method: StringName, args: VariantArray): GodotError {
        val name = method.toString()
        lastRpc = "$peer:$name:${args.size}"
        if (name == "fail") return GodotError.UNAVAILABLE
        `object`?.callv(method, args)?.close()
        return GodotError.OK
    }

    override fun _objectConfigurationAdd(`object`: GodotObject?, configuration: Variant): GodotError = GodotError.OK

    override fun _objectConfigurationRemove(`object`: GodotObject?, configuration: Variant): GodotError = GodotError.OK

    @ExportMethod
    fun lastRpc(): String = lastRpc

    @ExportMethod
    fun pollCount(): Int = polls
}

/**
 * A `StreamPeerExtension`. `_get_available_bytes` is dispatched to Kotlin. The data virtuals take raw pointers
 * (`uint8_t*`) and are not dispatched (#249): `_getData` compiles as an override, but Godot never calls it.
 */
@Godot
class TestKotlinStreamPeer : StreamPeerExtension() {
    private var getDataCalls = 0

    override fun _getAvailableBytes(): Int = 5

    override fun _getData(rBuffer: CPointer<UByteVar>, rBytes: Int, rReceived: CPointer<IntVar>): GodotError {
        getDataCalls++
        return GodotError.OK
    }

    @ExportMethod
    fun getDataCount(): Int = getDataCalls
}
