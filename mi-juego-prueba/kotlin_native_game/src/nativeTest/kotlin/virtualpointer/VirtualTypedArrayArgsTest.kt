@file:OptIn(ExperimentalForeignApi::class, ExperimentalGodotKotlin::class)

package io.github.kingg22.godot.test.virtualpointer

import io.github.kingg22.godot.api.ExperimentalGodotKotlin
import io.github.kingg22.godot.api.annotations.Godot
import io.github.kingg22.godot.api.builtin.GodotArray
import io.github.kingg22.godot.api.builtin.GodotString
import io.github.kingg22.godot.api.builtin.NodePath
import io.github.kingg22.godot.api.builtin.PackedStringArray
import io.github.kingg22.godot.api.builtin.Rid
import io.github.kingg22.godot.api.builtin.Variant
import io.github.kingg22.godot.api.builtin.VariantDictionary
import io.github.kingg22.godot.api.core.refcounted.GLTFDocument
import io.github.kingg22.godot.api.core.refcounted.GLTFDocumentExtension
import io.github.kingg22.godot.api.core.refcounted.GLTFObjectModelProperty
import io.github.kingg22.godot.api.core.refcounted.GLTFState
import io.github.kingg22.godot.api.core.refcounted.TextServerExtension
import io.github.kingg22.godot.binding.instantiate
import kotlinx.cinterop.ExperimentalForeignApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Records the fonts that the engine hands to the virtuals taking a `typedarray::RID`. */
@Godot
class RecordingTextServer : TextServerExtension() {
    var fontCount = -1
    var spanIndex = -1L

    override fun _shapedTextAddString(
        shaped: Rid,
        text: GodotString,
        fonts: GodotArray<Rid>,
        size: Long,
        opentypeFeatures: VariantDictionary,
        language: GodotString,
        meta: Variant,
    ): Boolean {
        fontCount = fonts.size
        return true
    }

    override fun _shapedSetSpanUpdateFont(
        shaped: Rid,
        index: Long,
        fonts: GodotArray<Rid>,
        size: Long,
        opentypeFeatures: VariantDictionary,
    ) {
        spanIndex = index
        fontCount = fonts.size
    }
}

/** Records what the engine asks about an unknown JSON pointer, and answers with [answer]. */
@Godot
class RecordingGltfExtension : GLTFDocumentExtension() {
    var firstSegment: String? = null
    var partialPathCount = -1
    var answer: GLTFObjectModelProperty? = null

    override fun _importObjectModelProperty(
        state: GLTFState?,
        splitJsonPointer: PackedStringArray,
        partialPaths: GodotArray<NodePath>,
    ): GLTFObjectModelProperty? {
        firstSegment = splitJsonPointer[0]
        partialPathCount = partialPaths.size
        return answer
    }
}

class VirtualTypedArrayArgsTest {
    @Test
    fun theOverridesReceiveTheTypedArrayOfFonts() {
        val server = instantiate<RecordingTextServer>()
        val fonts = GodotArray<Rid>()
        fonts.add(Rid())
        fonts.add(Rid())

        GodotString("text").use { assertTrue(server.shapedTextAddString(Rid(), it, fonts, 16, meta = Variant())) }
        assertEquals(2, server.fontCount)

        fonts.add(Rid())
        server.shapedSetSpanUpdateFont(Rid(), 5, fonts, 16)
        assertEquals(5L, server.spanIndex)
        assertEquals(3, server.fontCount)
        fonts.close()
    }

    @Test
    fun theOverrideReceivesThePartialPathsOfAGltfPointer() {
        val extension = instantiate<RecordingGltfExtension>()
        GLTFDocument.registerGltfDocumentExtension(extension)
        try {
            // Every extension declines, so the engine returns no property.
            assertNull(GLTFDocument.importObjectModelProperty(GLTFState(), "/kogot/0/value"))
        } finally {
            GLTFDocument.unregisterGltfDocumentExtension(extension)
        }

        assertEquals("kogot", extension.firstSegment)
        assertEquals(0, extension.partialPathCount)
    }

    // The engine returns the object to Kotlin, so there are two owners: the override's and the caller's.
    @Test
    fun theEngineTakesItsOwnReferenceOnAnObjectReturnedByAnOverride() {
        val extension = instantiate<RecordingGltfExtension>()
        val property = GLTFObjectModelProperty()
        NodePath("a").use { property.appendNodePath(it) }
        extension.answer = property
        GLTFDocument.registerGltfDocumentExtension(extension)
        try {
            val returned = GLTFDocument.importObjectModelProperty(GLTFState(), "/kogot/0/value")

            assertEquals(property.getInstanceId(), returned?.getInstanceId())
            assertEquals(2, property.getReferenceCount())
        } finally {
            GLTFDocument.unregisterGltfDocumentExtension(extension)
        }
    }
}
