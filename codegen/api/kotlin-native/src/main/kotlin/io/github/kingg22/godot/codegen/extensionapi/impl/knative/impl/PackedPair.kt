package io.github.kingg22.godot.codegen.extensionapi.impl.knative.impl

import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.FunSpec
import com.squareup.kotlinpoet.KModifier
import com.squareup.kotlinpoet.LONG
import com.squareup.kotlinpoet.ParameterSpec
import com.squareup.kotlinpoet.PropertySpec
import io.github.kingg22.godot.codegen.extensionapi.Context
import io.github.kingg22.godot.codegen.extensionapi.resolver.addKdocIfPresent
import io.github.kingg22.godot.codegen.models.extensionapi.domain.ResolvedBuiltinClass

/**
 * Two 32-bit components, `x` in the high half of `bits`.
 *
 * @property component Kotlin type of both.
 * @property godotComponent their type in the API constructor.
 * @property unpack a component read out of `bits`, given `bits` shifted to it.
 * @property pack both components, `x` and `y`, as the `Long`.
 * @property convertsFrom the other vector type a constructor takes.
 */
internal class PackedPair(
    private val component: ClassName,
    private val godotComponent: String,
    private val unpack: (bits: String) -> CodeBlock,
    private val pack: CodeBlock,
    private val convertsFrom: String,
) : ValueStorage {
    private val conversion = "to${component.simpleName}()"

    context(context: Context)
    override fun properties(builtinClass: ResolvedBuiltinClass): List<PropertySpec> =
        builtinClass.raw.members.map { member ->
            val shifted = if (member.name == "x") "(bits ushr 32)" else "bits"
            PropertySpec
                .builder(member.name, component)
                .addKdocIfPresent(member)
                .getter(FunSpec.getterBuilder().addCode(unpack(shifted)).build())
                .build()
        }

    override fun delegation(godotName: String, argumentTypes: List<String>): CodeBlock? = when (argumentTypes) {
        emptyList<String>() -> CodeBlock.of("0L")
        listOf(godotName) -> CodeBlock.of("from.bits")
        listOf(convertsFrom) -> CodeBlock.of("pack(from.x.%L, from.y.%L)", conversion, conversion)
        listOf(godotComponent, godotComponent) -> CodeBlock.of("pack(x.%L, y.%L)", conversion, conversion)
        else -> null
    }

    override fun extraMembers(type: ClassName): List<FunSpec> = listOf(
        FunSpec
            .constructorBuilder()
            .addKdoc("A vector from two `%L` components, the engine's own type.", component.simpleName)
            .addParameter("x", component)
            .addParameter("y", component)
            .callThisConstructor(CodeBlock.of("pack(x, y)"))
            .build(),
        FunSpec
            .builder("copy")
            .addKdoc("A copy of this vector with the given components replaced.")
            .addParameter(defaultingToThis("x"))
            .addParameter(defaultingToThis("y"))
            .returns(type)
            .addStatement("return %T(x, y)", type)
            .build(),
    )

    override fun companionMembers(): List<FunSpec> = listOf(
        FunSpec
            .builder("pack")
            .addModifiers(KModifier.PRIVATE)
            .addParameter("x", component)
            .addParameter("y", component)
            .returns(LONG)
            .addCode(pack)
            .build(),
    )

    context(context: Context)
    override fun writer(body: BuiltinClassImplGen, builtinClass: ResolvedBuiltinClass): FunSpec =
        body.buildValueWriter(builtinClass, valueClass = true)

    context(context: Context)
    override fun reader(body: BuiltinClassImplGen, builtinClass: ResolvedBuiltinClass): FunSpec =
        body.buildValueReader(builtinClass, valueClass = true)

    override val toSlot: CodeBlock = CodeBlock.of("return bits.rotateLeft(32)\n")
    override val toSlotKdoc: String = "This value as the 8 bytes the engine reads, `x` in the low half."

    override fun fromSlot(type: ClassName): CodeBlock = CodeBlock.of("return %T(slot.rotateLeft(32))\n", type)

    private fun defaultingToThis(name: String) = ParameterSpec.builder(name, component)
        .defaultValue("this.%N", name)
        .build()
}
