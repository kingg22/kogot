package io.github.kingg22.godot.codegen.extensionapi.impl.knative.impl

import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.MemberName
import com.squareup.kotlinpoet.TypeName
import io.github.kingg22.godot.codegen.extensionapi.Context
import io.github.kingg22.godot.codegen.extensionapi.impl.knative.impl.ValueClassDefinition.Companion.VALUE_CLASSES
import io.github.kingg22.godot.codegen.types.*

/**
 * Plain-data builtins that cross the ptrcall boundary through their own codec (`writeTo` / `readFrom`) instead of
 * exposing a pointer to Kotlin-owned memory, so their representation can stop being pointer backed.
 * See `docs/value-types-design.md`.
 */
internal val VALUE_BUILTINS: Set<String> = VALUE_CLASSES.mapTo(mutableSetOf()) { it.godotName }

/** The definition of [godotName] when this build generates it as a `value class`. */
context(ctx: Context)
internal fun valueClassDefinition(godotName: String): ValueClassDefinition? =
    VALUE_CLASSES.firstOrNull { it.godotName == godotName && it.isSupported(ctx.isDoublePrecision) }

/** Whether [godotName] is generated as a `value class` over a `Long`, so it also travels in a ptrcall slot. */
context(_: Context)
internal fun isValueClass(godotName: String): Boolean = valueClassDefinition(godotName) != null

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
internal fun valueBuiltinName(type: TypeName): String? {
    val simpleName = (type as? ClassName)?.simpleName ?: return null
    return VALUE_CLASSES.firstOrNull { it.kotlinName == simpleName }?.godotName
}
