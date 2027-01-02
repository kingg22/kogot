@file:OptIn(ExperimentalGodotKotlin::class)

package io.github.kingg22.godot.test.construction

import io.github.kingg22.godot.api.ExperimentalGodotKotlin
import io.github.kingg22.godot.api.builtin.toGodotString
import io.github.kingg22.godot.api.builtin.toStringName
import io.github.kingg22.godot.api.core.Node
import io.github.kingg22.godot.api.core.node.Label
import io.github.kingg22.godot.api.core.refcounted.Script
import io.github.kingg22.godot.api.utils.GD
import io.github.kingg22.godot.binding.instantiate
import io.github.kingg22.godot.load
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertSame

/** Issue #269: classes no longer take the native pointer in their constructor. */
class ConstructionTest {
    @Test
    fun engineClassConstructorCreatesItsOwnObject() {
        val first = Node()
        val second = Node()
        try {
            assertEquals("Node", first.getClass())
            assertNotEquals(first.getInstanceId(), second.getInstanceId())
        } finally {
            first.queueFree()
            second.queueFree()
        }
    }

    @Test
    fun nestedConstructionsKeepTheirOwnNativeObjects() {
        val parent = instantiate<ConstructionParent>()
        try {
            assertEquals("ConstructionParent", parent.getClass())
            assertEquals(parent.getInstanceId(), parent.idBefore)
            assertEquals(parent.getInstanceId(), parent.idAfter)
            assertEquals("Image", parent.engineObject.getClass())
            assertEquals("ConstructionChild", parent.userObject.getClass())
            assertEquals(parent.userObject.getInstanceId(), parent.userObject.idAtConstruction)
            assertNotEquals(parent.getInstanceId(), parent.userObject.getInstanceId())
        } finally {
            parent.userObject.queueFree()
            parent.queueFree()
        }
    }

    @Test
    fun instantiatedObjectKeepsItsKotlinIdentity() {
        val child = instantiate<ConstructionChild>()
        val holder = Node()
        try {
            holder.addChild(node = child)
            assertSame(child, holder.getChild(0))
        } finally {
            holder.queueFree()
        }
    }

    @Test
    fun godotClassConstructorBuildsTheRegisteredObject() {
        val child = ConstructionChild()
        val holder = Node()
        try {
            assertEquals("ConstructionChild", child.getClass())
            assertEquals(child.getInstanceId(), child.idAtConstruction)
            holder.addChild(node = child)
            assertSame(child, holder.getChild(0))
        } finally {
            holder.queueFree()
        }
    }

    /** The engine half of a Kotlin-constructed `@Godot` object is post-initialized like any engine object. */
    @Test
    fun godotClassConstructorPostInitializesTheEngineObject() {
        val engineLabel = Label()
        val userLabel = ConstructionLabel()
        try {
            "kogot".toGodotString().use { engineLabel.text = it }
            "kogot".toGodotString().use { userLabel.text = it }
            assertEquals(engineLabel.getMinimumSize(), userLabel.getMinimumSize())
        } finally {
            engineLabel.queueFree()
            userLabel.queueFree()
        }
    }

    @Test
    fun godotSubclassOfGodotClassIsBuiltAsTheMostDerivedOne() {
        val grandChild = ConstructionGrandChild()
        try {
            assertEquals("ConstructionGrandChild", grandChild.getClass())
        } finally {
            grandChild.queueFree()
        }
    }

    @Test
    fun godotRefCountedConstructorOwnsExactlyOneReference() {
        val resource = ConstructionResource()
        assertEquals("ConstructionResource", resource.getClass())
        assertEquals(1, resource.getReferenceCount())
    }

    @Test
    fun unregisteredSubclassCannotBeConstructedFromKotlin() {
        val _ = assertFailsWith<IllegalStateException> { UnregisteredNode() }
    }

    @Test
    fun engineCallsReachAnObjectBuiltWithItsConstructor() {
        val probe = ScriptProbe()
        try {
            val answer = "ownerIdAtConstruction".toStringName().use { name -> probe.call(name).use { it.toString() } }
            assertEquals(probe.getInstanceId().toString(), answer)
        } finally {
            probe.queueFree()
        }
    }

    @Test
    fun kotlinScriptIsBuiltAroundTheNodeItIsAttachedTo() {
        val node = Node()
        try {
            node.setScript(GD.load<Script>(SCRIPT_PATH))
            val ownerId = "ownerIdAtConstruction".toStringName().use { name ->
                node.call(name).use { it.toString() }
            }
            assertEquals(node.getInstanceId().toString(), ownerId)
        } finally {
            node.queueFree()
        }
    }

    private companion object {
        const val SCRIPT_PATH = "res://kotlin_native_game/src/nativeTest/kotlin/construction/ScriptProbe.kt"
    }
}
