@file:OptIn(InternalBinding::class)

package io.github.kingg22.godot.internal.binding

import io.github.kingg22.godot.api.builtin.Variant
import io.github.kingg22.godot.api.builtin.internal.toGDE
import io.github.kingg22.godot.api.core.RefCounted
import io.github.kingg22.godot.internal.ffi.GDExtensionCallError
import io.github.kingg22.godot.internal.ffi.GDExtensionClassInstancePtr
import io.github.kingg22.godot.internal.ffi.GDExtensionClassMethodCall
import io.github.kingg22.godot.internal.ffi.GDExtensionClassMethodPtrCall
import io.github.kingg22.godot.internal.ffi.GDExtensionConstTypePtrVar
import io.github.kingg22.godot.internal.ffi.GDExtensionConstVariantPtrVar
import io.github.kingg22.godot.internal.ffi.GDExtensionPtrDestructor
import io.github.kingg22.godot.internal.ffi.GDExtensionVariantFromTypeConstructorFunc
import kotlinx.cinterop.*

/** The size of a `Variant` in a double precision build, the largest one. */
private const val VARIANT_MAX_SIZE = 40

/**
 * The `ptrcall_func` of every registered method. Godot takes this path when GDScript knows the type of the receiver and
 * of every argument: each argument is a raw pointer to a value of its declared type (`int64_t` for `INT`, `double` for
 * `FLOAT`, `Object**` for `OBJECT`, the `Variant` itself for `NIL`) and the return value is written the same way.
 *
 * The values are converted to and from `Variant` with the engine's own type constructors and passed to the method's
 * `call_func`, so a typed call and an untyped one behave the same. `method_userdata` holds the [PtrcallSignature].
 */
internal val methodPtrcall: GDExtensionClassMethodPtrCall = staticCFunction { userdata, instance, args, ret ->
    guardCallback("kogot.ptrcall") {
        userdata?.asStableRef<PtrcallSignature>()?.get()?.invoke(instance, args, ret)
    }
}

/** What [methodPtrcall] needs to know about one registered method. */
internal class PtrcallSignature(
    private val name: String,
    private val call: GDExtensionClassMethodCall,
    argumentTypes: List<Variant.Type>,
    /** `null` when the method returns nothing; `NIL` when it returns a `Variant`. */
    private val returnType: Variant.Type?,
) {
    /** For each argument, how to build its `Variant`; `null` when the argument already is one. */
    private val fromArgument: List<GDExtensionVariantFromTypeConstructorFunc?> = argumentTypes.map { type ->
        if (type == Variant.Type.NIL) {
            null
        } else {
            checkNotNull(GetBinding.variantFromTypeConstructorRaw(type.toGDE()))
        }
    }

    private val toReturn: GDExtensionVariantFromTypeConstructorFunc? = returnType?.takeIf { it != Variant.Type.NIL }
        ?.let { checkNotNull(GetBinding.variantToTypeConstructorRaw(it.toGDE())) }

    /** `null` for the types without a destructor, such as `INT` or `VECTOR2`. */
    private val destroyReturn: GDExtensionPtrDestructor? = returnType?.takeIf {
        it != Variant.Type.NIL &&
            it != Variant.Type.OBJECT
    }
        ?.let { VariantBinding.getPtrDestructorRaw(it.toGDE()) }

    operator fun invoke(
        instance: GDExtensionClassInstancePtr?,
        args: CPointer<GDExtensionConstTypePtrVar>?,
        ret: COpaquePointer?,
    ): Unit = memScoped {
        val variants = allocArray<GDExtensionConstVariantPtrVar>(fromArgument.size)
        val owned = ArrayList<COpaquePointer>(fromArgument.size)
        val result = nilVariant()
        try {
            fromArgument.forEachIndexed { index, construct ->
                val source = args?.get(index)
                variants[index] = if (construct == null && source != null) {
                    source
                } else {
                    // A null object argument arrives as a null pointer: it stays `nil`.
                    val variant = if (source == null) nilVariant() else allocVariant()
                    if (source != null) construct?.invoke(variant, source)
                    owned.add(variant)
                    variant
                }
            }

            val callError = alloc<GDExtensionCallError>()
            callError.error = GDEXTENSION_CALL_OK
            call(null, instance, variants, fromArgument.size.toLong(), result, callError.ptr)

            if (callError.error != GDEXTENSION_CALL_OK) {
                reportFailedCall(callError)
            } else if (ret != null && returnType != null) {
                writeReturn(result, ret)
            }
        } finally {
            owned.forEach { VariantBinding.destroyRaw(it) }
            VariantBinding.destroyRaw(result)
        }
    }

    /**
     * `GDExtensionClassMethodPtrCall` has no error parameter, so the caller cannot be told: the failure is printed, as
     * the engine does for its own methods, and the return value keeps its default.
     */
    private fun reportFailedCall(callError: GDExtensionCallError) {
        PrintBinding.errorWithMessage(
            description = "Invalid typed call to '$name'",
            message = "${callError.error}, argument ${callError.argument}",
            function = name,
            file = "kogot",
            pLine = 0,
            editorNotify = true,
        )
    }

    /** [ret] holds an initialized value of [returnType], which is replaced. */
    private fun MemScope.writeReturn(result: COpaquePointer, ret: COpaquePointer) {
        val type = returnType ?: return
        when (type) {
            Variant.Type.NIL -> {
                VariantBinding.destroyRaw(ret)
                VariantBinding.newCopyRaw(ret, result)
            }

            Variant.Type.OBJECT -> {
                val slot = alloc<COpaquePointerVar>()
                if (VariantBinding.getTypeRaw(result) == type.toGDE()) toReturn?.invoke(slot.ptr, result)
                val value = slot.value
                // `ret` is a `Ref<T>` for a `RefCounted`: it takes its own reference, which outlives `result`.
                if (value != null && wrapperOf(value) is RefCounted) {
                    ReferenceBinding.setObjectRaw(ret, value)
                } else {
                    ret.reinterpret<COpaquePointerVar>().pointed.value = value
                }
            }

            else -> if (VariantBinding.getTypeRaw(result) == type.toGDE()) {
                destroyReturn?.invoke(ret)
                toReturn?.invoke(ret, result)
            }
        }
    }

    private fun MemScope.allocVariant(): COpaquePointer = allocArray<ByteVar>(VARIANT_MAX_SIZE)

    private fun MemScope.nilVariant(): COpaquePointer = allocVariant().also { VariantBinding.newNilRaw(it) }
}

/** Keeps the signatures of a class alive while it is registered: Godot holds them as `method_userdata`. */
internal object PtrcallSignatures {
    private val byClass = HashMap<String, MutableList<StableRef<PtrcallSignature>>>()

    fun register(className: String, signature: PtrcallSignature): COpaquePointer {
        val ref = StableRef.create(signature)
        byClass.getOrPut(className, ::mutableListOf).add(ref)
        return ref.asCPointer()
    }

    fun release(className: String) {
        byClass.remove(className)?.forEach { it.dispose() }
    }
}
