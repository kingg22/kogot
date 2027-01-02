package io.github.kingg22.godot.api

import io.github.kingg22.godot.api.internal.UsedFromCodegenGeneratedCode
import io.github.kingg22.godot.internal.binding.InternalBinding
import kotlinx.cinterop.COpaquePointer
import org.jetbrains.annotations.ApiStatus

// TODO name

/** Marker interface for all Godot native objects backed by a [C pointer][COpaquePointer] or can be converted to one. */
@UsedFromCodegenGeneratedCode
@ApiStatus.NonExtendable
@SubclassOptInRequired(InternalForInheritanceGodotApi::class)
public interface GodotNative {
    @InternalBinding
    @UsedFromCodegenGeneratedCode
    public val rawPtr: COpaquePointer

    /**
     * Whether `close()` already freed the native memory behind this object, so [rawPtr] throws. Lets `equals`,
     * `hashCode` and `toString` answer for a closed object instead of throwing.
     */
    @InternalBinding
    @UsedFromCodegenGeneratedCode
    public val isClosed: Boolean get() = false
}
