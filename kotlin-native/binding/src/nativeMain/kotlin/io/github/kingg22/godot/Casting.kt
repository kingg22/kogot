@file:OptIn(InternalBinding::class)

package io.github.kingg22.godot

import io.github.kingg22.godot.api.core.GodotObject
import io.github.kingg22.godot.internal.binding.InternalBinding
import io.github.kingg22.godot.internal.binding.wrapperOf
import io.github.kingg22.godot.internal.ffi.GDExtensionObjectPtr

/*
 * Casting a native object: the Godot 4.7 way, without `classdb_get_class_tag` / `object_cast_to` (deprecated there).
 * There is one canonical wrapper per object, of its most derived known class (issues #114, #206), so a cast is just
 * Kotlin's `as` / `as?` on it: no factory is ever needed, and a `@Godot` instance keeps its fields.
 *
 * A cast never assumes it was handed an engine reference: for a `RefCounted` a new wrapper takes its own (given back
 * when the wrapper is collected), so casting a pointer borrowed from a `Variant` or a callback argument is safe.
 */

/** The canonical wrapper of the most derived class of [rawPtr]; the factory-less casts below are plain Kotlin `as?` on it. */
@PublishedApi
@OptIn(InternalBinding::class)
internal fun wrapperOfPtr(rawPtr: GDExtensionObjectPtr): GodotObject = wrapperOf(rawPtr)

// -----------------------------------------------------------------------------
// Factory-less casts: same meaning as Kotlin's `as` / `as?`
// -----------------------------------------------------------------------------

/**
 * Like `as? Convert` on the object behind this pointer: it is [Convert] when the object really is one (or a
 * subclass), and `null` when not. No factory is needed, the wrapper already is of the object's most derived
 * class and is the same instance every time (see issue #206).
 */
@InternalBinding
public inline fun <reified Convert : GodotObject> GDExtensionObjectPtr.castToOrNull(): Convert? =
    wrapperOfPtr(this) as? Convert

/** Like `as Convert`: [ClassCastException] when the object is not a [Convert]. */
@InternalBinding
public inline fun <reified Convert : GodotObject> GDExtensionObjectPtr.castTo(): Convert =
    castToOrNull<Convert>() ?: throw ClassCastException("Failed to cast pointer to ${Convert::class.simpleName}")

/** Like `as? Convert` on this object; a different [Convert] than its real class gives `null`. */
public inline fun <reified Convert : GodotObject> GodotObject.castToOrNull(): Convert? =
    this as? Convert ?: rawPtr.castToOrNull<Convert>()

/** Like `as Convert` on this object. */
public inline fun <reified Convert : GodotObject> GodotObject.castTo(): Convert =
    this as? Convert ?: rawPtr.castTo<Convert>()
