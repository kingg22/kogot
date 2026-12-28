package io.github.kingg22.godot.codegen.extensionapi.impl.knative.generators

import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.FileSpec
import com.squareup.kotlinpoet.FunSpec
import com.squareup.kotlinpoet.KModifier
import com.squareup.kotlinpoet.LONG
import com.squareup.kotlinpoet.PropertySpec
import com.squareup.kotlinpoet.TypeSpec
import io.github.kingg22.godot.codegen.extensionapi.Context
import io.github.kingg22.godot.codegen.extensionapi.resolver.addKdocIfPresent
import io.github.kingg22.godot.codegen.extensionapi.resolver.experimentalApiAnnotation
import io.github.kingg22.godot.codegen.impl.createFile
import io.github.kingg22.godot.codegen.impl.renameGodotClass
import io.github.kingg22.godot.codegen.impl.sanitizeTypeName
import io.github.kingg22.godot.codegen.models.extensionapi.domain.ResolvedEnum
import io.github.kingg22.godot.codegen.utils.withExceptionContext

/**
 * Generates top-level enums for Kotlin/Native.
 * Nested enums (Parent.Enum) are emitted as a top-level `ParentEnum` class in the Parent package.
 */
class NativeEnumGenerator {

    context(context: Context)
    fun generateFile(descriptor: ResolvedEnum): FileSpec {
        val spec = generateSpec(descriptor)
        return createFile(spec, spec.name!!, packageFor(descriptor))
    }

    context(context: Context)
    fun generateSpec(descriptor: ResolvedEnum): TypeSpec {
        withExceptionContext({ "Generating enum '${descriptor.name}', values count: ${descriptor.raw.values.size}" }) {
            val enumName = enumTypeName(descriptor.shortName)

            val typeBuilder = TypeSpec
                .enumBuilder(enumName)
                .addSuperinterface(context.classNameForOrDefault("GodotEnum", "GodotEnum"))
                .primaryConstructor(
                    FunSpec
                        .constructorBuilder()
                        .addParameter("value", LONG)
                        .build(),
                )
                .addProperty(
                    PropertySpec
                        .builder("value", LONG)
                        .addModifiers(KModifier.OVERRIDE)
                        .initializer("value")
                        .build(),
                )
                .addKdocIfPresent(descriptor.raw)
                .experimentalApiAnnotation(descriptor.name)

            val constants = context.getConstantEnumNamesFor(descriptor.ownerName, descriptor.shortName)

            check(descriptor.raw.values.size == constants.size) {
                "Enum '${descriptor.name}' has ${descriptor.raw.values.size} values, but enum shortener returns " +
                    "${constants.size} constants.\n" +
                    "Values: [${descriptor.raw.values.joinToString { it.name }}]\n" +
                    "Constants: [${constants.joinToString()}]"
            }

            val _ = descriptor.raw.values.zip(constants) { enumConstant, entryName ->
                withExceptionContext({ "Error generating enum constant '${enumConstant.name}' as $entryName" }) {
                    typeBuilder.addEnumConstant(
                        sanitizeTypeName(entryName),
                        TypeSpec
                            .anonymousClassBuilder()
                            .addSuperclassConstructorParameter("%L", enumConstant.value)
                            .addKdocIfPresent(enumConstant)
                            .build(),
                    )
                }
            }

            typeBuilder.addType(fromValueCompanion(descriptor, ClassName("", enumName), constants))

            return typeBuilder.build()
        }
    }

    /**
     * `fromValue` as a `when` over the values. `GodotEnum.fromValue<T>()` searches the entries one by one, which is
     * too slow for a path such as `Variant.getType()`. Godot repeats some values: the first constant wins.
     */
    private fun fromValueCompanion(descriptor: ResolvedEnum, type: ClassName, constants: List<String>): TypeSpec {
        val branches = CodeBlock.builder().beginControlFlow("return when (value)")
        descriptor.raw.values.zip(constants).distinctBy { (constant, _) -> constant.value }
            .forEach { (constant, entryName) ->
                branches.addStatement("%LL -> %N", constant.value, sanitizeTypeName(entryName))
            }
        branches.addStatement("else -> null").endControlFlow()

        return TypeSpec
            .companionObjectBuilder()
            .addFunction(
                FunSpec
                    .builder("fromValueOrNull")
                    .addKdoc("The first constant with [value], or `null` when there is none.")
                    .addParameter("value", LONG)
                    .returns(type.copy(nullable = true))
                    .addCode(branches.build())
                    .build(),
            )
            .addFunction(
                FunSpec
                    .builder("fromValue")
                    .addKdoc("The first constant with [value]; fails when there is none.")
                    .addParameter("value", LONG)
                    .returns(type)
                    .addStatement(
                        "return fromValueOrNull(value) ?: error(%P)",
                        "No ${type.simpleName} has value '\$value'",
                    )
                    .build(),
            )
            .build()
    }

    private fun enumTypeName(rawName: String): String {
        if (!rawName.contains('.')) return sanitizeTypeName(rawName.renameGodotClass())
        // Special cases
        if (rawName.startsWith("Variant.")) return sanitizeTypeName(rawName.removePrefix("Variant.").renameGodotClass())
        val parent = rawName.substringBeforeLast('.')
        val enumName = rawName.substringAfterLast('.')
        val parentName = sanitizeTypeName(parent.renameGodotClass())
        val nestedName = sanitizeTypeName(enumName.renameGodotClass())
        return parentName + nestedName
    }

    context(context: Context)
    private fun packageFor(descriptor: ResolvedEnum): String =
        descriptor.ownerName?.let(context::packageForOrDefault) ?: context.packageForOrDefault(descriptor.name)
}
