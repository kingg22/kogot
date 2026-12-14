@file:OptIn(ExperimentalForeignApi::class)

package io.github.kingg22.godot.test.builtin

import io.github.kingg22.godot.api.builtin.Basis
import io.github.kingg22.godot.api.builtin.Vector3
import kotlinx.cinterop.ExperimentalForeignApi
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * `Basis.x`, `y` and `z` are the columns of the matrix, while the engine stores it by rows. The values are different in
 * every cell, so a transposed read or write cannot pass.
 */
class BasisTest {
    private fun basis() = Basis(Vector3(1.0, 2.0, 3.0), Vector3(4.0, 5.0, 6.0), Vector3(7.0, 8.0, 9.0))

    private fun assertVector(expected: Triple<Float, Float, Float>, actual: Vector3, name: String) {
        assertEquals(expected, Triple(actual.x, actual.y, actual.z), name)
    }

    @Test
    fun axesReadTheColumnsTheyWereBuiltFrom() {
        val basis = basis()

        assertVector(Triple(1f, 2f, 3f), basis.x, "x")
        assertVector(Triple(4f, 5f, 6f), basis.y, "y")
        assertVector(Triple(7f, 8f, 9f), basis.z, "z")
    }

    @Test
    fun writingAnAxisReplacesThatColumnForTheEngine() {
        val basis = basis()
        basis.y = Vector3(10.0, 11.0, 12.0)

        // The engine computes these, so they don't go through the getters under test.
        assertVector(Triple(10f, 11f, 12f), basis * Vector3(0.0, 1.0, 0.0), "column y")
        assertVector(Triple(1f, 2f, 3f), basis * Vector3(1.0, 0.0, 0.0), "column x")
        assertVector(Triple(7f, 8f, 9f), basis * Vector3(0.0, 0.0, 1.0), "column z")
    }
}
