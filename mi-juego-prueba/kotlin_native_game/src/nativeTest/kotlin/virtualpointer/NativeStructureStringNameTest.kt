package io.github.kingg22.godot.test.virtualpointer

import io.github.kingg22.godot.api.allocate
import io.github.kingg22.godot.api.builtin.StringName
import io.github.kingg22.godot.api.free
import io.github.kingg22.godot.api.native.ScriptLanguageExtensionProfilingInfo
import io.github.kingg22.godot.internal.binding.InternalBinding
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.LongVar
import kotlinx.cinterop.interpretCPointer
import kotlinx.cinterop.nativeNullPtr
import kotlinx.cinterop.pointed
import kotlinx.cinterop.toLong
import kotlinx.cinterop.value
import kotlin.test.Test
import kotlin.test.assertEquals

/** A `StringName` is reference counted: the field of a structure holds a reference of its own. */
class NativeStructureStringNameTest {
    @Test
    fun theFieldKeepsItsNameAfterTheAssignedOneIsClosed() {
        val info = ScriptLanguageExtensionProfilingInfo.allocate()

        StringName("kogot_assigned_name").use { info.signature = it }

        assertFieldHolds(info, "kogot_assigned_name")
        release(info)
    }

    @Test
    fun readingTheFieldDoesNotTakeItsReference() {
        val info = ScriptLanguageExtensionProfilingInfo.allocate()
        StringName("kogot_read_name").use { info.signature = it }

        repeat(2) { info.signature.close() }

        assertFieldHolds(info, "kogot_read_name")
        release(info)
    }

    // Equal names share one entry. Were the entry of the field freed, another name would take its place first.
    @OptIn(InternalBinding::class, ExperimentalForeignApi::class)
    private fun assertFieldHolds(info: ScriptLanguageExtensionProfilingInfo, name: String) {
        fun word(address: Long) = checkNotNull(interpretCPointer<LongVar>(nativeNullPtr + address)).pointed.value

        StringName("kogot_filler_$name").use { _ ->
            StringName(name).use { same -> assertEquals(word(same.rawPtr.toLong()), word(info.pointer.address)) }
        }
    }

    // The memory is Kotlin's: assigning an empty name releases the reference before it is freed.
    private fun release(info: ScriptLanguageExtensionProfilingInfo) {
        StringName().use { info.signature = it }
        info.pointer.free()
    }
}
