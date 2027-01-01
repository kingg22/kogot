@file:OptIn(ExperimentalForeignApi::class, ExperimentalGodotKotlin::class)

package io.github.kingg22.godot.test.virtualpointer

import io.github.kingg22.godot.api.ExperimentalGodotKotlin
import io.github.kingg22.godot.api.NativeArray
import io.github.kingg22.godot.api.NativePointer
import io.github.kingg22.godot.api.annotations.Godot
import io.github.kingg22.godot.api.builtin.Rid
import io.github.kingg22.godot.api.builtin.Transform3D
import io.github.kingg22.godot.api.builtin.Variant
import io.github.kingg22.godot.api.builtin.Vector3
import io.github.kingg22.godot.api.builtin.from
import io.github.kingg22.godot.api.core.PhysicsDirectSpaceState3DExtension
import io.github.kingg22.godot.api.core.node.Node3D
import io.github.kingg22.godot.api.core.refcounted.AudioStreamPlayback
import io.github.kingg22.godot.api.core.refcounted.PhysicsRayQueryParameters3D
import io.github.kingg22.godot.api.core.refcounted.PhysicsShapeQueryParameters3D
import io.github.kingg22.godot.api.native.AudioFrame
import io.github.kingg22.godot.api.native.PhysicsServer3DExtensionRayResult
import io.github.kingg22.godot.api.native.PhysicsServer3DExtensionShapeResult
import io.github.kingg22.godot.api.native.get
import io.github.kingg22.godot.api.native.pointed
import io.github.kingg22.godot.binding.instantiate
import kotlinx.cinterop.ExperimentalForeignApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Writes a ramp into the audio buffer of the engine. */
@Godot
class RampPlayback : AudioStreamPlayback() {
    override fun _mix(buffer: NativeArray<AudioFrame>, rateScale: Float, frames: Int): Int {
        for (i in 0 until frames) {
            val frame = buffer[i]
            frame.left = i.toFloat()
            frame.right = -i.toFloat()
        }
        return frames
    }
}

/** A space that answers every query with what it writes into the structures of the engine. */
@Godot
class FixedSpaceState : PhysicsDirectSpaceState3DExtension() {
    var collider: Node3D? = null

    override fun _intersectRay(
        from: Vector3,
        to: Vector3,
        collisionMask: UInt,
        collideWithBodies: Boolean,
        collideWithAreas: Boolean,
        hitFromInside: Boolean,
        hitBackFaces: Boolean,
        pickRay: Boolean,
        rResult: NativePointer<PhysicsServer3DExtensionRayResult>,
    ): Boolean {
        val result = rResult.pointed
        result.position = Vector3(1.0, 2.0, 3.0)
        result.normal = Vector3(0.0, 1.0, 0.0)
        result.collider = collider
        result.shape = 7
        result.faceIndex = 11
        return true
    }

    override fun _intersectShape(
        shapeRid: Rid,
        transform: Transform3D,
        motion: Vector3,
        margin: Float,
        collisionMask: UInt,
        collideWithBodies: Boolean,
        collideWithAreas: Boolean,
        rResultCount: NativeArray<PhysicsServer3DExtensionShapeResult>,
        maxResults: Int,
    ): Int {
        for (i in 0 until maxResults) {
            rResultCount[i].collider = null
            rResultCount[i].shape = i + 40
        }
        return maxResults
    }
}

class VirtualStructPointerTest {
    @Test
    fun theOverrideWritesTheAudioFramesOfTheEngine() {
        val playback = instantiate<RampPlayback>()

        playback.mixAudio(1f, 4).use { frames ->
            assertEquals(4, frames.size())
            assertEquals(3f, frames.get(3).x)
            assertEquals(-3f, frames.get(3).y)
        }
    }

    @Test
    fun theOverrideFillsTheResultOfARayQuery() {
        val space = instantiate<FixedSpaceState>()
        val body = Node3D().also { space.collider = it }
        val query = checkNotNull(PhysicsRayQueryParameters3D.create(Vector3(), Vector3(0.0, -1.0, 0.0)))

        space.intersectRay(query).use { result ->
            Variant.from("position").use { key ->
                result.getOrAdd(key).use { assertEquals(2.0, it.toVector3().y.toDouble()) }
            }
            Variant.from("shape").use { key -> result.getOrAdd(key).use { assertEquals(7L, it.toInt()) } }
            Variant.from("face_index").use { key -> result.getOrAdd(key).use { assertEquals(11L, it.toInt()) } }
            Variant.from("collider").use { key -> result.getOrAdd(key).use { assertTrue(it.booleanize()) } }
        }
        body.queueFree()
    }

    @Test
    fun theOverrideFillsAnArrayOfResults() {
        val space = instantiate<FixedSpaceState>()
        val query = PhysicsShapeQueryParameters3D()

        space.intersectShape(query, 3).use { results ->
            assertEquals(3, results.size)
            results[2].use { last ->
                Variant.from("shape").use { key -> last.getOrAdd(key).use { assertEquals(42L, it.toInt()) } }
            }
        }
    }
}
