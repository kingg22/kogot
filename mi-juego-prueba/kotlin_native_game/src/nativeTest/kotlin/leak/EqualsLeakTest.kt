@file:OptIn(ExperimentalGodotKotlin::class)

package io.github.kingg22.godot.test.leak

import io.github.kingg22.godot.api.ExperimentalGodotKotlin
import io.github.kingg22.godot.api.builtin.GodotString
import io.github.kingg22.godot.api.builtin.Variant
import io.github.kingg22.godot.api.builtin.Vector3
import io.github.kingg22.godot.api.builtin.from
import io.github.kingg22.godot.api.builtin.toGodotString
import io.github.kingg22.godot.api.builtin.toStringName
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val TAG = "EqualsLeakTest"
private const val TEXT = "equals_leak_probe/a_string_long_enough_to_show_in_the_engine_memory"

/**
 * `equals` converts its argument when it has another type: before closing those temporaries, each comparison leaked
 * them. The argument itself belongs to the caller and must stay usable.
 */
class EqualsLeakTest {
    @Test
    fun stringEqualsKotlinString() {
        TEXT.toGodotString().use { text ->
            assertNoGrowth("GodotString == String", TAG) { assertTrue(text.equals(TEXT)) }
        }
        TEXT.toStringName().use { name ->
            assertNoGrowth("StringName == String", TAG) { assertTrue(name.equals(TEXT)) }
        }
    }

    /**
     * The Variant branch converts to the builtin, which shares the engine data with the Variant. Array and Dictionary
     * are not measured: `Variant.toArray()` and `toDictionary()` leak on their own.
     */
    @Test
    fun builtinEqualsVariant() {
        TEXT.toGodotString().use { text ->
            assertNoGrowth("GodotString == Variant", TAG) {
                TEXT.toGodotString().use { fresh ->
                    Variant.from(fresh).use { assertTrue(text.equals(it)) }
                }
            }
        }
        val vector = Vector3(1.0, 2.0, 3.0)
        Variant.from(vector).use { variant ->
            // The converted Vector3 is freed by its Cleaner, once collected.
            assertNoGrowth("Vector3 == Variant", TAG, collect = true) { assertTrue(vector.equals(variant)) }
        }
    }

    @Test
    fun variantEquals() {
        TEXT.toGodotString().use { text ->
            Variant.from(text).use { variant ->
                Variant.from(text).use { other ->
                    assertNoGrowth("Variant == Variant", TAG) { assertTrue(variant == other) }
                }
                assertNoGrowth("Variant == String", TAG) { assertTrue(variant.equals(TEXT)) }
                assertNoGrowth("Variant == GodotString", TAG) { assertTrue(variant.equals(text)) }
                assertNoGrowth("Variant == Long", TAG) { assertFalse(variant.equals(1L)) }
            }
        }
    }

    /** `equals` closes what it creates, never the argument. */
    @Test
    fun argumentStaysOpen() {
        TEXT.toGodotString().use { text ->
            Variant.from(text).use { variant ->
                assertTrue(text.equals(variant))
                assertTrue(variant.equals(text))
                assertTrue(variant.equals(variant as Any))
                assertTrue(text.toKString() == TEXT)
                assertTrue(variant.toString() == TEXT)
            }
        }
    }
}
