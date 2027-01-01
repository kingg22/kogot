@file:OptIn(ExperimentalForeignApi::class, ExperimentalGodotKotlin::class)

package io.github.kingg22.godot.test.virtualpointer

import io.github.kingg22.godot.api.ExperimentalGodotKotlin
import io.github.kingg22.godot.api.allocate
import io.github.kingg22.godot.api.allocateArray
import io.github.kingg22.godot.api.at
import io.github.kingg22.godot.api.free
import io.github.kingg22.godot.api.native.Glyph
import io.github.kingg22.godot.api.native.PhysicsServer3DExtensionMotionResult
import io.github.kingg22.godot.api.native.PhysicsServer3DExtensionRayResult
import io.github.kingg22.godot.api.native.get
import io.github.kingg22.godot.api.native.pointed
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ULongVar
import kotlinx.cinterop.get
import kotlinx.cinterop.interpretCPointer
import kotlinx.cinterop.nativeNullPtr
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class NativeStructureMemoryTest {
    /** A field that is a structure is the memory inside its parent, not a copy of it. */
    @Test
    fun aStructureFieldIsReadAndWrittenInsideItsParent() {
        val result = PhysicsServer3DExtensionRayResult.allocate()

        result.colliderId.id = 123uL

        // `collider_id` is the fifth 8 byte word of the structure (offset 32).
        val words = checkNotNull(interpretCPointer<ULongVar>(nativeNullPtr + result.pointer.address))
        assertEquals(123uL, words[4])
        result.pointer.free()
    }

    @Test
    fun anInlineArrayOfStructuresIsPartOfItsParent() {
        val result = PhysicsServer3DExtensionMotionResult.allocate()

        for (i in 0 until 32) {
            result.collisions[i].localShape = i
            result.collisions[i].colliderId.id = (i + 100).toULong()
        }
        result.collisionCount = 32

        assertEquals(result.pointer.address + 40, result.collisions.address)
        assertEquals(31, result.collisions[31].localShape)
        assertEquals(131uL, result.collisions[31].colliderId.id)
        assertEquals(32, result.collisionCount)
        result.pointer.free()
    }

    @Test
    fun anAllocatedArrayIsZeroedAndIndexedByTheSizeOfTheStructure() {
        val glyphs = Glyph.allocateArray(3)

        glyphs[2].advance = 7f

        assertEquals(0f, glyphs.pointed.advance)
        assertEquals(glyphs.address + 2 * Glyph.sizeBytes, glyphs[2].pointer.address)
        assertEquals(glyphs[2], Glyph.at(glyphs, 2))
        assertEquals(7f, Glyph.at(glyphs, 2).advance)
        glyphs.free()
    }

    @Test
    fun aNullPointerIsNotReadAsAStructure() {
        assertFailsWith<IllegalStateException> { Glyph.at(io.github.kingg22.godot.api.NativePointer(0L)) }
    }
}
