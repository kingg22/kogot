package io.github.kingg22.godot.codegen.extensionapi.impl.knative.generators

import com.squareup.kotlinpoet.BOOLEAN
import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.FLOAT
import com.squareup.kotlinpoet.FunSpec
import com.squareup.kotlinpoet.INT
import com.squareup.kotlinpoet.KModifier
import com.squareup.kotlinpoet.LONG
import com.squareup.kotlinpoet.PropertySpec
import com.squareup.kotlinpoet.TypeSpec
import io.github.kingg22.godot.codegen.extensionapi.Context
import io.github.kingg22.godot.codegen.extensionapi.TypeResolver
import io.github.kingg22.godot.codegen.extensionapi.impl.knative.impl.BuiltinClassImplGen
import io.github.kingg22.godot.codegen.extensionapi.impl.knative.impl.Vector2KotlinMath
import io.github.kingg22.godot.codegen.extensionapi.impl.knative.impl.buildLayoutConstants
import io.github.kingg22.godot.codegen.extensionapi.resolver.addKdocIfPresent
import io.github.kingg22.godot.codegen.extensionapi.resolver.experimentalApiAnnotation
import io.github.kingg22.godot.codegen.models.extensionapi.BuiltinClass
import io.github.kingg22.godot.codegen.models.extensionapi.domain.ResolvedBuiltinClass

/**
 * `Vector2` as a `value class` over its 8 bytes: construction, operators and math run in Kotlin
 * (see [Vector2KotlinMath]) with no allocation and no call into the engine. Only single precision fits in a `Long`.
 */
class ValueClassGenerator(
    private val typeResolver: TypeResolver,
    private val body: BuiltinClassImplGen,
    private val defaultValueGenerator: DefaultValueGenerator,
    private val methodGen: NativeMethodGenerator,
    private val enumGenerator: NativeEnumGenerator,
) {
    /** Whether [builtinClass] is generated here instead of as a pointer backed class. */
    context(context: Context)
    fun handles(builtinClass: ResolvedBuiltinClass): Boolean =
        builtinClass.name == "Vector2" && !context.isDoublePrecision

    context(context: Context)
    fun generate(builtinClass: ResolvedBuiltinClass): TypeSpec {
        val raw = builtinClass.raw
        val name = builtinClass.name
        val type = context.classNameForOrDefault(name)

        val classBuilder = TypeSpec
            .classBuilder(type.simpleName)
            .addModifiers(KModifier.VALUE)
            .experimentalApiAnnotation(name)
            .addKdocIfPresent(raw)
            .primaryConstructor(
                FunSpec
                    .constructorBuilder()
                    .addModifiers(KModifier.PRIVATE)
                    .addParameter("bits", LONG)
                    .build(),
            )
            .addProperty(PropertySpec.builder("bits", LONG, KModifier.PRIVATE).initializer("bits").build())

        raw.members.forEach { member ->
            val shift = if (member.name == "x") "(bits ushr 32)" else "bits"
            classBuilder.addProperty(
                PropertySpec
                    .builder(member.name, FLOAT)
                    .addKdocIfPresent(member)
                    .getter(FunSpec.getterBuilder().addStatement("return Float.fromBits(%L.toInt())", shift).build())
                    .build(),
            )
        }

        builtinClass.constructors.filter { it.raw != null }.forEach { ctor ->
            val parameters = ctor.arguments.map { methodGen.buildParameter(it) }
            val delegation = when (ctor.arguments.map { it.type }) {
                emptyList<String>() -> "0L"
                listOf(name) -> "from.bits"
                listOf("${name}i") -> "pack(from.x.toFloat(), from.y.toFloat())"
                listOf("float", "float") -> "pack(x.toFloat(), y.toFloat())"
                else -> error("No Kotlin body for the constructor $name(${ctor.argumentTypes})")
            }
            classBuilder.addFunction(
                FunSpec
                    .constructorBuilder()
                    .addKdocIfPresent(ctor.raw!!)
                    .addParameters(parameters)
                    .callThisConstructor(delegation)
                    .build(),
            )
        }
        classBuilder.addFunction(
            FunSpec
                .constructorBuilder()
                .addKdoc("A vector from two `Float` components, the engine's precision.")
                .addParameter("x", FLOAT)
                .addParameter("y", FLOAT)
                .callThisConstructor("pack(x, y)")
                .build(),
        )
        classBuilder.addFunction(
            FunSpec
                .builder("copy")
                .addKdoc("A copy of this vector with the given components replaced.")
                .addParameter(parameter("x", "this.x"))
                .addParameter(parameter("y", "this.y"))
                .returns(type)
                .addStatement("return %T(x, y)", type)
                .build(),
        )

        classBuilder.addFunctions(operators(builtinClass))
        classBuilder.addFunction(
            FunSpec
                .builder("toString")
                .addModifiers(KModifier.OVERRIDE)
                .returns(String::class)
                .addCode(body.buildToStringBody())
                .build(),
        )

        val (static, instance) = raw.methods.partition { it.isStatic }
        classBuilder.addFunctions(instance.map { method(it, name) })
        classBuilder.addFunction(body.buildValueWriter(builtinClass, valueClass = true))
        classBuilder.addFunction(body.buildValueAllocator(builtinClass))
        classBuilder.addFunction(
            FunSpec
                .builder("toPtrcallSlot")
                .addModifiers(KModifier.INTERNAL)
                .addKdoc("This value as the 8 bytes the engine reads, `x` in the low half.")
                .returns(LONG)
                .addStatement("return bits.rotateLeft(32)")
                .build(),
        )

        val companion = TypeSpec.companionObjectBuilder()
        buildLayoutConstants(builtinClass.layout!!).forEach { companion.addProperty(it) }
        raw.constants.forEach { constant ->
            val constantType = typeResolver.resolve(constant.type)
            companion.addProperty(
                PropertySpec
                    .builder(constant.name, constantType)
                    .experimentalApiAnnotation(name, constant.name)
                    .addKdocIfPresent(constant)
                    .initializer("%L", defaultValueGenerator.generate(constant.value, constant.type, constantType))
                    .build(),
            )
        }
        companion.addFunction(
            FunSpec
                .builder("pack")
                .addModifiers(KModifier.PRIVATE)
                .addParameter("x", FLOAT)
                .addParameter("y", FLOAT)
                .returns(LONG)
                .addStatement("return (x.toRawBits().toLong() shl 32) or (y.toRawBits().toLong() and 0xFFFFFFFFL)")
                .build(),
        )
        companion.addFunctions(static.map { method(it, name) })
        companion.addFunctions(Vector2KotlinMath.helpers.map(::helper))
        companion.addFunction(body.buildValueReader(builtinClass, valueClass = true))
        companion.addFunction(
            FunSpec
                .builder("fromPtrcallSlot")
                .addModifiers(KModifier.INTERNAL)
                .addKdoc("The value the engine wrote into an 8-byte return slot.")
                .addParameter("slot", LONG)
                .returns(type)
                .addStatement("return %T(slot.rotateLeft(32))", type)
                .build(),
        )
        classBuilder.addType(companion.build())

        classBuilder.addTypes(builtinClass.enums.map { enumGenerator.generateSpec(it) })
        return classBuilder.build()
    }

    /** The file scoped function pointers of the operators that still go to the engine. */
    context(_: Context)
    fun fptrProperties(builtinClass: ResolvedBuiltinClass): List<PropertySpec> =
        body.buildOperatorFptrProperties(builtinClass.name, engineOperators(builtinClass))

    private fun engineOperators(builtinClass: ResolvedBuiltinClass): List<BuiltinClass.Operator> =
        builtinClass.raw.operators.filter {
            it.name != "==" && it.name != "!=" && it.name !in ORDERING && key(it) !in Vector2KotlinMath.operators
        }

    private fun key(operator: BuiltinClass.Operator) = "${operator.name} ${operator.rightType.orEmpty()}"

    context(_: Context)
    private fun method(method: BuiltinClass.BuiltinMethod, className: String): FunSpec {
        val kotlin = Vector2KotlinMath.methods[method.name]
            ?: error("No Kotlin body for $className.${method.name}")
        return methodGen.buildMethod(method, className, codeBody = code(kotlin))
    }

    context(context: Context)
    private fun operators(builtinClass: ResolvedBuiltinClass): List<FunSpec> {
        val type = context.classNameForOrDefault(builtinClass.name)
        var comparisonGenerated = false
        return builtinClass.raw.operators.mapNotNull { operator ->
            // `==` is the equality of the value class, over the bits of both components.
            if (operator.name == "==" || operator.name == "!=") return@mapNotNull null
            if (operator.name in ORDERING) {
                if (comparisonGenerated) return@mapNotNull null
                comparisonGenerated = true
                return@mapNotNull FunSpec
                    .builder("compareTo")
                    .addModifiers(KModifier.OPERATOR)
                    .addParameter("other", type)
                    .returns(INT)
                    .addCode(code(Vector2KotlinMath.operators.getValue("< ${builtinClass.name}")))
                    .build()
            }
            val kotlinName = NativeBuiltinClassGenerator.OPERATOR_MAP.getValue(operator.name)
            val returns = typeResolver.resolve(operator.returnType)
            FunSpec
                .builder(kotlinName)
                .addKdocIfPresent(operator)
                .addModifiers(KModifier.OPERATOR)
                .returns(returns)
                .apply { operator.rightType?.let { addParameter("other", typeResolver.resolve(it)) } }
                .addCode(
                    Vector2KotlinMath.operators[key(operator)]?.let(::code)
                        ?: body.buildValueEngineOperator(operator, returns == BOOLEAN),
                )
                .build()
        }
    }

    private fun parameter(name: String, default: String) = com.squareup.kotlinpoet.ParameterSpec
        .builder(name, FLOAT)
        .defaultValue("%L", default)
        .build()

    /** Kotlin source as a body: `%` escaped and spaces non wrapping, so KotlinPoet emits it as written. */
    private fun code(source: String): CodeBlock =
        CodeBlock.of(source.trimIndent().replace("%", "%%").replace(" ", "·") + "\n")

    private fun helper(helper: Vector2KotlinMath.Helper): FunSpec = FunSpec
        .builder(helper.name)
        .addModifiers(KModifier.PRIVATE)
        .apply { helper.parameters.forEach { addParameter(it, FLOAT) } }
        .returns(if (helper.returnsBoolean) BOOLEAN else FLOAT)
        .addCode(code(helper.body))
        .build()

    private companion object {
        val ORDERING = setOf("<", "<=", ">", ">=")
    }
}
