package io.github.kingg22.godot.internal.binding

import io.github.kingg22.godot.api.core.GodotObject
import io.github.kingg22.godot.api.core.RefCounted
import io.github.kingg22.godot.internal.ffi.GDExtensionObjectPtr

/**
 * The only parameter of the constructors that engine classes chain through (issue #269). Those constructors do
 * nothing by themselves: the native object is claimed from [ConstructionContext], or created by the public no-arg
 * constructor.
 */
internal object ConstructorChain

/**
 * A short-lived `GodotObject` view of [rawPtr] to call an engine method on it. It is **not** the canonical wrapper
 * of the object and owns no reference: never hand it out, use [wrapperOf] for that.
 */
@InternalBinding
public fun temporaryObject(rawPtr: GDExtensionObjectPtr): GodotObject =
    ConstructionContext.wrapping(rawPtr, GodotObject::class) { GodotObject(ConstructorChain) }

/** [temporaryObject] for a pointer known to be a `RefCounted`. */
@InternalBinding
public fun temporaryRefCounted(rawPtr: GDExtensionObjectPtr): RefCounted =
    ConstructionContext.wrapping(rawPtr, RefCounted::class) { RefCounted(ConstructorChain) }
