package io.github.kingg22.godot.test.closed

import io.github.kingg22.godot.api.builtin.Callable
import io.github.kingg22.godot.api.builtin.Dictionary
import io.github.kingg22.godot.api.builtin.GodotArray
import io.github.kingg22.godot.api.builtin.GodotString
import io.github.kingg22.godot.api.builtin.NodePath
import io.github.kingg22.godot.api.builtin.PackedByteArray
import io.github.kingg22.godot.api.builtin.Signal
import io.github.kingg22.godot.api.builtin.StringName
import io.github.kingg22.godot.api.builtin.Variant
import io.github.kingg22.godot.api.builtin.Vector2
import io.github.kingg22.godot.api.builtin.Vector3
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * A builtin used after `close()` used to read freed memory: it crashed the engine or answered with another object's
 * data. Now every use throws, except `equals`, `hashCode` and `toString`, which answer without touching the engine.
 */
class UseAfterCloseTest {
    private fun assertUseAfterClose(type: String, use: () -> Any?) {
        val error = assertFailsWith<IllegalStateException> { use() }
        assertEquals("$type used after close()", error.message)
    }

    private fun assertClosedAnyMethods(type: String, closed: Any, open: Any) {
        assertEquals("$type(closed)", closed.toString())
        assertEquals(0, closed.hashCode())
        assertTrue(closed == closed)
        assertFalse(closed == open)
        assertFalse(open == closed)
    }

    @Test
    fun godotString() {
        val closed = GodotString("abc").apply { close() }
        assertUseAfterClose("GodotString") { closed.length() }
        GodotString("abc").use { assertClosedAnyMethods("GodotString", closed, it) }
        closed.close()
    }

    @Test
    fun stringNameAndNodePath() {
        val name = StringName("abc").apply { close() }
        val path = NodePath("a/b").apply { close() }
        assertUseAfterClose("StringName") { name.length() }
        assertUseAfterClose("NodePath") { path.isEmpty() }
        StringName("abc").use { assertClosedAnyMethods("StringName", name, it) }
        NodePath("a/b").use { assertClosedAnyMethods("NodePath", path, it) }
    }

    @Test
    fun array() {
        val closed = GodotArray<Variant>().apply { close() }
        assertUseAfterClose("GodotArray") { closed.size() }
        assertUseAfterClose("GodotArray") { closed.clear() }
        GodotArray<Variant>().use { assertClosedAnyMethods("GodotArray", closed, it) }
        assertFalse(closed.equals(listOf<Variant>()))
        // The other way round the Kotlin list decides, by reading the closed array's size.
        assertUseAfterClose("GodotArray") { listOf<Variant>() == closed }
        closed.close()
    }

    @Test
    fun dictionary() {
        val closed = Dictionary<Variant, Variant>().apply { close() }
        assertUseAfterClose("Dictionary") { closed.size() }
        Dictionary<Variant, Variant>().use { assertClosedAnyMethods("Dictionary", closed, it) }
    }

    @Test
    fun packedArray() {
        val closed = PackedByteArray().apply { close() }
        assertUseAfterClose("PackedByteArray") { closed.size() }
        PackedByteArray().use { assertClosedAnyMethods("PackedByteArray", closed, it) }
    }

    @Test
    fun callableAndSignal() {
        val callable = Callable().apply { close() }
        val signal = Signal().apply { close() }
        assertUseAfterClose("Callable") { callable.isNull() }
        assertUseAfterClose("Signal") { signal.isNull() }
        Callable().use { assertClosedAnyMethods("Callable", callable, it) }
        Signal().use { assertClosedAnyMethods("Signal", signal, it) }
    }

    @Test
    fun variant() {
        val closed = Variant(42L).apply { close() }
        assertUseAfterClose("Variant") { closed.getType() }
        Variant(42L).use { assertClosedAnyMethods("Variant", closed, it) }
        closed.close()
    }

    @Test
    fun valueTypesAreNotEqualToAClosedVariant() {
        val closed = Variant(Vector3(1.0, 2.0, 3.0)).apply { close() }
        assertFalse(Vector3(1.0, 2.0, 3.0) == closed as Any)
        assertFalse(Vector2(1f, 2f) == closed as Any)
    }

    @Test
    fun aClosedArgumentThrowsInsteadOfBeingRead() {
        val closed = GodotString("abc").apply { close() }
        GodotString("abc").use { open -> assertUseAfterClose("GodotString") { open.contains(closed) } }
    }
}
