package io.github.kingg22.godot.internal.binding

import io.github.kingg22.godot.api.EnumMask
import io.github.kingg22.godot.api.PropertyUsageFlags
import io.github.kingg22.godot.api.builtin.GodotString
import io.github.kingg22.godot.api.builtin.StringName
import io.github.kingg22.godot.api.builtin.Variant
import io.github.kingg22.godot.api.builtin.toGodotString
import io.github.kingg22.godot.api.builtin.toStringName
import io.github.kingg22.godot.internal.ffi.GDExtensionCallError
import io.github.kingg22.godot.internal.ffi.GDExtensionCallErrorType
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.pointed

/**
 * Runs [block] with a `record` function that turns a [String] into a [StringName] pointer and keeps
 * the [StringName] alive until [block] returns, then destructs every recorded name.
 *
 * ClassDB registration (`registerExtensionClassMethod/Property/Signal`) reads `StringName` fields out
 * of `GDExtension*Info` structs by pointer: the names must outlive struct construction but Godot has
 * copied their contents by the time the `register…` call returns, so they can be freed immediately
 * after. Building them inline as `x.toStringName().rawPtr` never frees them — they surface as
 * `Orphan StringName` / `N unclaimed string names at exit` in a verbose run.
 */
@InternalBinding
public inline fun <R> withTransientStringNames(block: (record: (String) -> COpaquePointer) -> R): R {
    val names = ArrayList<StringName>()
    try {
        return block { value -> value.toStringName().also(names::add).rawPtr }
    } finally {
        for (name in names) name.close()
    }
}

/**
 * Like [withTransientStringNames], but `record` builds a [GodotString]: for the `String` fields of `GDExtension*Info`
 * structs, such as `GDExtensionPropertyInfo.hint_string`. Passing a [StringName] there is read as a `String` by
 * Godot (type confusion, it can crash).
 */
@InternalBinding
public inline fun <R> withTransientGodotStrings(block: (record: (String) -> COpaquePointer) -> R): R {
    val strings = ArrayList<GodotString>()
    try {
        return block { value -> value.toGodotString().also(strings::add).rawPtr }
    } finally {
        for (string in strings) string.close()
    }
}

/**
 * The usage flags of a `GDExtensionPropertyInfo` of [type]. A `NIL` argument, return value or property holds a
 * `Variant`, which Godot only tells apart from "nothing" by [PropertyUsageFlags.NIL_IS_VARIANT].
 */
internal fun propertyUsage(
    type: Variant.Type,
    usage: EnumMask<PropertyUsageFlags> = EnumMask.of(PropertyUsageFlags.DEFAULT),
): EnumMask<PropertyUsageFlags> = if (type == Variant.Type.NIL) usage or PropertyUsageFlags.NIL_IS_VARIANT else usage

@InternalBinding
public fun CPointer<GDExtensionCallError>?.write(
    error: GDExtensionCallErrorType = GDEXTENSION_CALL_OK,
    argument: Int = 0,
    expected: Int = 0,
) {
    if (this == null) return
    this.pointed.error = error
    this.pointed.argument = argument
    this.pointed.expected = expected
}
