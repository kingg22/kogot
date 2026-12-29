package io.github.kingg22.godot.internal.binding

import io.github.kingg22.godot.internal.ffi.GDExtensionInterfaceObjectMethodBindPtrcall
import kotlinx.cinterop.cstr
import kotlinx.cinterop.invoke
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.reinterpret
import kotlin.LazyThreadSafetyMode.PUBLICATION

/**
 * The engine's `object_method_bind_ptrcall`, handed to the `kogot_ptrcall_*` C functions of the `ffi` module, which
 * the generated engine methods call. They keep the argument and return slots on the C stack, so a call allocates
 * nothing and shares nothing: it is safe from any thread and when the engine calls back into Kotlin.
 */
@InternalBinding
public val objectMethodBindPtrcall: GDExtensionInterfaceObjectMethodBindPtrcall by lazy(PUBLICATION) {
    memScoped {
        BindingProcAddressHolder.getProcAddress("object_method_bind_ptrcall".cstr.ptr)?.reinterpret()
            ?: error("GDExtension interface function 'object_method_bind_ptrcall' not found")
    }
}
