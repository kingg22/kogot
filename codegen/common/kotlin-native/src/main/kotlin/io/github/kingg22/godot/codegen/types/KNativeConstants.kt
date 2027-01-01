package io.github.kingg22.godot.codegen.types

import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.MemberName
import com.squareup.kotlinpoet.ParameterizedTypeName
import com.squareup.kotlinpoet.TypeName

val COPAQUE_POINTER = ClassName("kotlinx.cinterop", "COpaquePointer")

/** How the public API spells C's `void*`. */
val OPAQUE_POINTER = ClassName("io.github.kingg22.godot.api", "OpaquePointer")

val NATIVE_TYPE = ClassName("io.github.kingg22.godot.api", "NativeType")

val NATIVE_POINTER_CLASS = ClassName("io.github.kingg22.godot.api", "NativePointer")

/** `typealias NativeArray<T> = NativePointer<T>`, for the declarations that mean an array. */
val NATIVE_ARRAY_CLASS = ClassName("io.github.kingg22.godot.api", "NativeArray")

val NATIVE_STRUCT = ClassName("io.github.kingg22.godot.api", "NativeStruct")

val NATIVE_STRUCT_TYPE = ClassName("io.github.kingg22.godot.api", "NativeStructType")

val NATIVE_ELEMENT_POINTER = MemberName("io.github.kingg22.godot.api", "elementPointer", true)

/** The C primitives whose pointers the public API spells as `NativePointer<T>`, by their name in C. */
val POINTEE_TYPES = mapOf(
    "int" to "Int32",
    "int32_t" to "Int32",
    "uint8_t" to "UInt8",
    "float" to "Float32",
).mapValues { (_, name) -> ClassName("io.github.kingg22.godot.api", name) }

fun TypeName.isNativePointer(): Boolean =
    this == OPAQUE_POINTER || (this is ParameterizedTypeName && rawType == NATIVE_POINTER_CLASS)
val C_POINTER = ClassName("kotlinx.cinterop", "CPointer")
val C_POINTER_VAR = ClassName("kotlinx.cinterop", "CPointerVar")
val C_POINTER_VAR_OF = ClassName("kotlinx.cinterop", "CPointerVarOf")
val C_OPAQUE_POINTER_VAR = ClassName("kotlinx.cinterop", "COpaquePointerVar")
val C_ARRAY_POINTER = ClassName("kotlinx.cinterop", "CArrayPointer")
val C_NATIVE_PTR = ClassName("kotlinx.cinterop", "NativePtr")
val C_FUNCTION = ClassName("kotlinx.cinterop", "CFunction")
val C_NAME_ANNOTATION = ClassName("kotlin.native", "CName")
val INTERPRET_C_POINTER = MemberName("kotlinx.cinterop", "interpretCPointer")

// CVar types (used for pointer targets)
val BYTE_VAR = ClassName("kotlinx.cinterop", "ByteVar")
val SHORT_VAR = ClassName("kotlinx.cinterop", "ShortVar")
val INT_VAR = ClassName("kotlinx.cinterop", "IntVar")
val LONG_VAR = ClassName("kotlinx.cinterop", "LongVar")
val U_BYTE_VAR = ClassName("kotlinx.cinterop", "UByteVar")
val U_SHORT_VAR = ClassName("kotlinx.cinterop", "UShortVar")
val U_INT_VAR = ClassName("kotlinx.cinterop", "UIntVar")
val U_LONG_VAR = ClassName("kotlinx.cinterop", "ULongVar")
val FLOAT_VAR = ClassName("kotlinx.cinterop", "FloatVar")
val DOUBLE_VAR = ClassName("kotlinx.cinterop", "DoubleVar")

val INT16_T = ClassName("platform.posix", "int16_t")
val INT32_T = ClassName("platform.posix", "int32_t")
val INT64_T = ClassName("platform.posix", "int64_t")
val UINT8_T = ClassName("platform.posix", "uint8_t")
val UINT16_T = ClassName("platform.posix", "uint16_t")
val UINT32_T = ClassName("platform.posix", "uint32_t")
val UINT64_T = ClassName("platform.posix", "uint64_t")
val SIZE_T = ClassName("platform.posix", "size_t")
val POSIX_FLOAT = ClassName("platform.posix", "float")
val POSIX_DOUBLE = ClassName("platform.posix", "double")
val POSIX_WCHAR_T = ClassName("platform.posix", "wchar_t")

val memScoped = MemberName("kotlinx.cinterop", "memScoped")
val cinteropCstr = MemberName("kotlinx.cinterop", "cstr", true)
val cinteropPtr = MemberName("kotlinx.cinterop", "ptr", true)
val cinteropAlloc = MemberName("kotlinx.cinterop", "alloc", true)
val cinteropAllocArray = MemberName("kotlinx.cinterop", "allocArray", true)
val cinteropReinterpret = MemberName("kotlinx.cinterop", "reinterpret", true)
val cinteropCPointed = ClassName("kotlinx.cinterop", "CPointed")
val cinteropToCPointer = MemberName("kotlinx.cinterop", "toCPointer", true)
val cinteropPointerToLong = MemberName("kotlinx.cinterop", "toLong", true)
val cinteropInvoke = MemberName("kotlinx.cinterop", "invoke", true)
val cinteropValue = MemberName("kotlinx.cinterop", "value", true)
val cinteropPointed = MemberName("kotlinx.cinterop", "pointed", true)
val cinteropGet = MemberName("kotlinx.cinterop", "get", true)
val cinteropStaticCFunction = MemberName("kotlinx.cinterop", "staticCFunction")
val cinteropNativeHeap = ClassName("kotlinx.cinterop", "nativeHeap")
val cinteropStrUtf16 = MemberName("kotlinx.cinterop", "utf16", true)
val cinteropStrUtf32 = MemberName("kotlinx.cinterop", "utf32", true)
val cinteropToKStrFromUtf8 = MemberName("kotlinx.cinterop", "toKStringFromUtf8", true)
val cinteropToKStrFromUtf16 = MemberName("kotlinx.cinterop", "toKStringFromUtf16", true)
val cinteropToKStrFromUtf32 = MemberName("kotlinx.cinterop", "toKStringFromUtf32", true)

val GODOT_VIRTUAL_METHOD = ClassName("io.github.kingg22.godot.api.internal", "GodotVirtualMethod")
val GODOT_CLASS = ClassName("io.github.kingg22.godot.api.internal", "GodotClass")
val KOTLIN_NATIVE_CLEANER = ClassName("kotlin.native.ref", "Cleaner")
val KOTLIN_NATIVE_CREATE_CLEANER = MemberName("kotlin.native.ref", "createCleaner")
val EXPERIMENTAL_NATIVE_API = ClassName("kotlin.experimental", "ExperimentalNativeApi")

/** Wraps the wrapper built around a `Ref<T>` ptrcall return so it owns (and later gives back) that reference. */
val ADOPT_RETURNED_REFERENCE = MemberName("io.github.kingg22.godot.internal.binding", "adoptReturnedReference")

/** Builds a new engine object with `classdb_construct_object3`, for the generated public constructors (#214). */
val CONSTRUCT_ENGINE_OBJECT = MemberName("io.github.kingg22.godot.internal.binding", "constructEngineObject")

/** Binds a constructed wrapper as the canonical one and sends `NOTIFICATION_POSTINITIALIZE` (#214). */
val FINISH_CONSTRUCTION = MemberName("io.github.kingg22.godot.internal.binding", "finishConstruction")
val ADOPT_CONSTRUCTED_REFERENCE = MemberName("io.github.kingg22.godot.internal.binding", "adoptConstructedReference")

/** Where the pointer of a wrapper being built travels, instead of a constructor parameter (#269). */
val CONSTRUCTION_CONTEXT = ClassName("io.github.kingg22.godot.internal.binding", "ConstructionContext")

/** The only parameter of the constructors that engine classes chain through (#269). */
val INTERNAL_BINDING = ClassName("io.github.kingg22.godot.internal.binding", "InternalBinding")
val KOTLIN_CLASSES = ClassName("io.github.kingg22.godot.internal.binding", "KotlinClasses")
val CONSTRUCTOR_CHAIN = ClassName("io.github.kingg22.godot.internal.binding", "ConstructorChain")

/** Wraps the body of every generated `staticCFunction` so no Kotlin exception crosses the C boundary (issue #113). */
val GUARD_CALLBACK = MemberName("io.github.kingg22.godot.internal.binding", "guardCallback")

val PRIMITIVE_NUMERIC_TYPES = setOf(
    "int8_t", "int8",
    "short", "int16_t", "int16",
    "int", "int32_t", "int32",
    "long long", "int64_t", "int64", "long", "intptr_t",
    "float", "double",
)
