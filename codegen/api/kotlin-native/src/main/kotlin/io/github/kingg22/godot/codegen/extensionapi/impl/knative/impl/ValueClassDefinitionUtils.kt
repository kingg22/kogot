package io.github.kingg22.godot.codegen.extensionapi.impl.knative.impl

import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.FunSpec
import com.squareup.kotlinpoet.KModifier
import com.squareup.kotlinpoet.MemberName
import com.squareup.kotlinpoet.TypeName

/**
 * The functions the bodies call, written `%name:M` so KotlinPoet imports them. They are marked as extensions, or
 * KotlinPoet would fully qualify the ones that a class also declares as a method (`abs`, `floor`, `ceil`).
 */
private val IMPORTS: Map<String, MemberName> = listOf("abs", "atan2", "ceil", "cos", "floor", "sin", "sqrt")
    .associateWith { MemberName("kotlin.math", it, isExtension = true) } +
    ("roundf" to MemberName("platform.posix", "roundf", isExtension = true))

/**
 * Kotlin [source] as a body: `%name:M` is an import of [IMPORTS], a literal `%` is written `%%`, and spaces do not
 * wrap, so KotlinPoet emits it as written.
 */
internal fun kotlinCode(source: String): CodeBlock = CodeBlock.builder()
    .addNamed(source.trimIndent().replace(" ", "·") + "\n", IMPORTS)
    .build()

/** A private function of a companion object, with parameters of [type]. */
internal fun valueHelper(
    name: String,
    type: TypeName,
    vararg parameters: String,
    returns: TypeName = type,
    body: String,
): FunSpec = FunSpec
    .builder(name)
    .addModifiers(KModifier.PRIVATE)
    .apply { parameters.forEach { addParameter(it, type) } }
    .returns(returns)
    .addCode(kotlinCode(body))
    .build()
