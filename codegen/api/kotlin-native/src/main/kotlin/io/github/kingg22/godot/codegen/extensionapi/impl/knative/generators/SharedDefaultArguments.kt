package io.github.kingg22.godot.codegen.extensionapi.impl.knative.generators

import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.FileSpec
import com.squareup.kotlinpoet.KModifier
import com.squareup.kotlinpoet.MemberName
import com.squareup.kotlinpoet.PropertySpec
import com.squareup.kotlinpoet.TypeName
import com.squareup.kotlinpoet.TypeSpec
import io.github.kingg22.godot.codegen.extensionapi.Context
import io.github.kingg22.godot.codegen.impl.createFile
import io.github.kingg22.godot.codegen.models.extensionapi.MethodArg
import io.github.kingg22.godot.codegen.types.K_PUBLISHED_API

private const val OBJECT_NAME = "DefaultArgumentConstants"

/**
 * Default arguments that construct a builtin value (`Color(1, 1, 1, 1)`, `Vector2i(-1, -1)`) reuse one instance
 * instead of building one per call: the type's own constant when Godot declares one with that value
 * (`Color.WHITE`), otherwise a property of the generated internal [OBJECT_NAME].
 *
 * Only for arguments the engine reads. The closeable builtins, which the engine may write into, keep building a
 * fresh value per call (see [NativeMethodGenerator.defaultMarker]).
 */
class SharedDefaultArguments(private val defaultValueGenerator: DefaultValueGenerator) {
    private val missing = sortedMapOf<String, PropertySpec>()

    /** The expression for [arg]'s default, or null if it is not the construction of a builtin value. */
    context(context: Context)
    fun reference(arg: MethodArg, resolvedType: TypeName): CodeBlock? {
        val value = arg.defaultValue?.trim() ?: return null
        if (!value.startsWith("${arg.type}(")) return null
        val builtin = context.model.builtinsByName[arg.type] ?: return null

        val constant = builtin.raw.constants.firstOrNull { it.value.compact() == value.compact() }
        if (constant != null) return CodeBlock.of("%T.%N", resolvedType, constant.name)

        val name = propertyName(value)
        if (name !in missing) {
            val initializer = checkNotNull(defaultValueGenerator.generate(value, arg.type, resolvedType)) {
                "Failed to generate shared default value for ${arg.type} = $value"
            }
            missing[name] = PropertySpec.builder(name, resolvedType)
                .initializer("%L", initializer)
                .build()
        }
        return CodeBlock.of("%M", MemberName(context.classNameForOrDefault(OBJECT_NAME), name))
    }

    /** The object holding the values no constant covers. Call after every class has been generated. */
    context(context: Context)
    fun generateFile(): FileSpec? {
        if (missing.isEmpty()) return null
        val spec = TypeSpec.objectBuilder(OBJECT_NAME)
            .addModifiers(KModifier.INTERNAL)
            // The public inline `String` overloads repeat the defaults, so they must be able to reach the object.
            .addAnnotation(K_PUBLISHED_API)
            .addKdoc("Shared default arguments for the values that no constant of their type covers.")
            .addProperties(missing.values)
            .build()
        return createFile(spec, OBJECT_NAME, context.packageForOrDefault(OBJECT_NAME))
    }

    private fun String.compact() = replace(" ", "")

    /** `Vector2i(-1, -1)` -> `VECTOR2I_NEG1_NEG1`. */
    private fun propertyName(value: String): String = value.compact()
        .replace("-", "NEG")
        .split('(', ',', ')', '.')
        .filter { it.isNotEmpty() }
        .joinToString("_")
        .uppercase()
}
