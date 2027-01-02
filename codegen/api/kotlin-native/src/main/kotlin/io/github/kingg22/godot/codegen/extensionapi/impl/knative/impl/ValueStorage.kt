package io.github.kingg22.godot.codegen.extensionapi.impl.knative.impl

import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.FunSpec
import com.squareup.kotlinpoet.PropertySpec
import io.github.kingg22.godot.codegen.extensionapi.Context
import io.github.kingg22.godot.codegen.models.extensionapi.domain.ResolvedBuiltinClass

/** What the `bits` of a value class hold. */
internal interface ValueStorage {
    /** The public properties read out of `bits`. */
    context(context: Context)
    fun properties(builtinClass: ResolvedBuiltinClass): List<PropertySpec>

    /** What the API constructor with these Godot argument types passes to the primary one, or null if unsupported. */
    fun delegation(godotName: String, argumentTypes: List<String>): CodeBlock?

    /** Constructors and functions that the API does not declare. */
    fun extraMembers(type: ClassName): List<FunSpec> = emptyList()

    /** Private functions of the companion object that the storage needs. */
    fun companionMembers(): List<FunSpec> = emptyList()

    /** `writeTo(target)`: writes the value into a buffer with the engine's layout. */
    context(context: Context)
    fun writer(body: BuiltinClassImplGen, builtinClass: ResolvedBuiltinClass): FunSpec

    /** `readFrom(source)`: a new value copied out of a buffer with the engine's layout. */
    context(context: Context)
    fun reader(body: BuiltinClassImplGen, builtinClass: ResolvedBuiltinClass): FunSpec

    /** The body of `toPtrcallSlot()` and what it documents. */
    val toSlot: CodeBlock
    val toSlotKdoc: String

    /** The body of `fromPtrcallSlot(slot)`. */
    fun fromSlot(type: ClassName): CodeBlock
}
