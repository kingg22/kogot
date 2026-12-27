package io.github.kingg22.godot.codegen.extensionapi.impl.knative.impl

import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.MemberName
import com.squareup.kotlinpoet.TypeName
import io.github.kingg22.godot.codegen.extensionapi.Context
import io.github.kingg22.godot.codegen.types.*

/**
 * Plain-data builtins that cross the ptrcall boundary through their own codec (`writeTo` / `readFrom`) instead of
 * exposing a pointer to Kotlin-owned memory, so their representation can stop being pointer backed.
 * See `docs/value-types-design.md`.
 */
internal val VALUE_BUILTINS = setOf("Vector2")

/** Stack buffer for one value of [godotName], sized and aligned as the engine lays it out. Needs a `memScoped`. */
context(ctx: Context)
internal fun valueBuiltinBuffer(godotName: String): CodeBlock {
    val layout = ctx.model.builtins.firstOrNull { it.name == godotName }?.layout
        ?: error("Missing layout for value builtin '$godotName'")
    return CodeBlock.of(
        "%M(%LL, %L).%M<%T>().%M",
        cinteropAlloc,
        layout.size,
        layout.align,
        cinteropReinterpret,
        BYTE_VAR,
        cinteropPtr,
    )
}

/** `kotlinx.cinterop.plus`, to point at a member inside a buffer. */
internal val cinteropPointerPlus = MemberName("kotlinx.cinterop", "plus", true)

/** The Godot name of [type] when it is one of [VALUE_BUILTINS]. */
internal fun valueBuiltinName(type: TypeName): String? =
    (type as? ClassName)?.simpleName?.takeIf { it in VALUE_BUILTINS }
