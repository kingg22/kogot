package io.github.kingg22.godot.internal.binding

import io.github.kingg22.godot.api.builtin.MustBeVariant
import io.github.kingg22.godot.api.builtin.Variant
import io.github.kingg22.godot.api.builtin.getValueOrNull
import io.github.kingg22.godot.api.core.GodotObject
import io.github.kingg22.godot.internal.ffi.GDExtensionVariantPtr
import kotlinx.cinterop.COpaquePointer

/**
 * Writes [variant], the conversion of [source], into the engine's [returnValue] slot and frees it afterwards: the
 * engine keeps its own copy. A [variant] that *is* [source] (the method or property already was a `Variant`) belongs
 * to the user and stays open. Used by the trampolines the processor generates for `@Export` getters and
 * `@ExportMethod` returns, which leaked the `Variant` of every call (#219).
 */
@InternalBinding
public fun copyReturnVariant(returnValue: GDExtensionVariantPtr, variant: Variant, source: Any?) {
    try {
        VariantBinding.newCopyRaw(returnValue, variant.rawPtr)
    } finally {
        if (variant !== source) variant.close()
    }
}

/**
 * Reads the engine argument at [ptr] as a [T] for an `@Export` setter or an `@ExportMethod` parameter, or `null` when
 * it is not one. The argument is copied into a `Variant` to convert it, and that copy is freed afterwards, unless the
 * value *is* the copy (a `Variant` parameter), which the user then owns like any other closeable argument. Before, the
 * copy of every argument of every call leaked (#219).
 */
@InternalBinding
public inline fun <@MustBeVariant reified T> readArgumentOrNull(ptr: COpaquePointer): T? {
    val variant = Variant(ptr)
    val value = try {
        variant.getValueOrNull<T>()
    } catch (t: Throwable) {
        variant.close()
        throw t
    }
    if (value !== variant) variant.close()
    return value
}

/** Whether the engine argument at [ptr] is a null object: `nil`, or an object slot holding no object. */
@InternalBinding
public fun isNullObjectArgument(ptr: COpaquePointer): Boolean {
    val variant = Variant(ptr)
    return try {
        when (variant.getType()) {
            Variant.Type.NIL -> true
            Variant.Type.OBJECT -> VariantBinding.getObjectInstanceIdRaw(variant.rawPtr) == 0uL
            else -> false
        }
    } finally {
        variant.close()
    }
}

/**
 * Reads an object argument of an `@ExportMethod` as a [T], or `null` when there is none to give: not an object, a null
 * or already freed one, or one of another class.
 */
@InternalBinding
public inline fun <reified T : GodotObject> readObjectArgumentOrNull(ptr: COpaquePointer): T? =
    liveObjectArgumentOrNull(ptr) as? T

/** The wrapper of the object at [ptr] if it is still alive; a freed object's pointer must never be wrapped. */
@InternalBinding
public fun liveObjectArgumentOrNull(ptr: COpaquePointer): GodotObject? {
    val variant = Variant(ptr)
    return try {
        val isAlive = variant.getType() == Variant.Type.OBJECT &&
            ObjectBinding.getInstanceFromIdRaw(VariantBinding.getObjectInstanceIdRaw(variant.rawPtr)) != null
        if (isAlive) variant.toObjectOrNull() else null
    } finally {
        variant.close()
    }
}
