package io.github.kingg22.godot.codegen.extensionapi.impl.knative.generators

import com.squareup.kotlinpoet.BOOLEAN
import com.squareup.kotlinpoet.FunSpec
import com.squareup.kotlinpoet.INT
import com.squareup.kotlinpoet.KModifier
import com.squareup.kotlinpoet.LONG
import com.squareup.kotlinpoet.PropertySpec
import com.squareup.kotlinpoet.TypeSpec
import io.github.kingg22.godot.codegen.extensionapi.Context
import io.github.kingg22.godot.codegen.extensionapi.TypeResolver
import io.github.kingg22.godot.codegen.extensionapi.impl.knative.impl.BuiltinClassImplGen
import io.github.kingg22.godot.codegen.extensionapi.impl.knative.impl.ValueClassDefinition
import io.github.kingg22.godot.codegen.extensionapi.impl.knative.impl.buildLayoutConstants
import io.github.kingg22.godot.codegen.extensionapi.impl.knative.impl.isValueClass
import io.github.kingg22.godot.codegen.extensionapi.impl.knative.impl.valueClassDefinition
import io.github.kingg22.godot.codegen.extensionapi.resolver.addKdocIfPresent
import io.github.kingg22.godot.codegen.extensionapi.resolver.experimentalApiAnnotation
import io.github.kingg22.godot.codegen.models.extensionapi.BuiltinClass
import io.github.kingg22.godot.codegen.models.extensionapi.domain.ResolvedBuiltinClass

/**
 * Generates the builtins that are a `value class` over a `Long`, each described by a [ValueClassDefinition]:
 * construction, operators and methods run in Kotlin with no allocation and no call into the engine.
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
    fun handles(builtinClass: ResolvedBuiltinClass): Boolean = isValueClass(builtinClass.name)

    context(context: Context)
    fun generate(builtinClass: ResolvedBuiltinClass): TypeSpec {
        val raw = builtinClass.raw
        val name = builtinClass.name
        val type = context.classNameForOrDefault(name)
        val definition = definitionOf(builtinClass)
        val storage = definition.storage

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
            .addProperties(storage.properties(builtinClass))

        builtinClass.constructors.filter { it.raw != null }.forEach { ctor ->
            val delegation = storage.delegation(name, ctor.arguments.map { it.type })
                ?: error("No Kotlin body for the constructor $name(${ctor.argumentTypes})")
            classBuilder.addFunction(
                FunSpec
                    .constructorBuilder()
                    .addKdocIfPresent(ctor.raw!!)
                    .addParameters(ctor.arguments.map { methodGen.buildParameter(it) })
                    .callThisConstructor(delegation)
                    .build(),
            )
        }
        classBuilder.addFunctions(storage.extraMembers(type))
        classBuilder.addFunctions(operators(builtinClass, definition))
        classBuilder.addFunction(
            FunSpec
                .builder("toString")
                .addModifiers(KModifier.OVERRIDE)
                .returns(String::class)
                .addCode(body.buildToStringBody())
                .build(),
        )

        val (static, instance) = raw.methods.partition { it.isStatic }
        classBuilder.addFunctions(instance.map { method(it, definition) })
        classBuilder.addFunction(storage.writer(body, builtinClass))
        classBuilder.addFunction(body.buildValueAllocator(builtinClass))
        classBuilder.addFunction(
            FunSpec
                .builder("toPtrcallSlot")
                .addModifiers(KModifier.INTERNAL)
                .addKdoc("%L", storage.toSlotKdoc)
                .returns(LONG)
                .addCode(storage.toSlot)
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
        companion.addFunctions(storage.companionMembers())
        companion.addFunctions(static.map { method(it, definition) })
        companion.addFunctions(definition.helpers)
        companion.addFunction(storage.reader(body, builtinClass))
        companion.addFunction(
            FunSpec
                .builder("fromPtrcallSlot")
                .addModifiers(KModifier.INTERNAL)
                .addKdoc("The value the engine wrote into an 8-byte return slot.")
                .addParameter("slot", LONG)
                .returns(type)
                .addCode(storage.fromSlot(type))
                .build(),
        )
        classBuilder.addType(companion.build())

        classBuilder.addTypes(builtinClass.enums.map { enumGenerator.generateSpec(it) })
        return classBuilder.build()
    }

    /** The file scoped function pointers of the operators that still go to the engine. */
    context(_: Context)
    fun fptrProperties(builtinClass: ResolvedBuiltinClass): List<PropertySpec> {
        val kotlin = kotlinOperators(definitionOf(builtinClass))
        val engine = builtinClass.raw.operators.filter {
            it.name !in EQUALITY && it.name !in ORDERING && key(it) !in kotlin
        }
        return body.buildOperatorFptrProperties(builtinClass.name, engine)
    }

    context(_: Context)
    private fun definitionOf(builtinClass: ResolvedBuiltinClass): ValueClassDefinition =
        valueClassDefinition(builtinClass.name) ?: error("No value class for ${builtinClass.name}")

    context(context: Context)
    private fun kotlinOperators(definition: ValueClassDefinition) = definition.operators(context.isDoublePrecision)

    private fun key(operator: BuiltinClass.Operator) = "${operator.name} ${operator.rightType.orEmpty()}"

    context(context: Context)
    private fun method(method: BuiltinClass.BuiltinMethod, definition: ValueClassDefinition): FunSpec {
        val kotlin = definition.methods(context.isDoublePrecision)[method.name]
            ?: error("No Kotlin body for ${definition.godotName}.${method.name}")
        return methodGen.buildMethod(method, definition.godotName, codeBody = kotlin)
    }

    context(context: Context)
    private fun operators(builtinClass: ResolvedBuiltinClass, definition: ValueClassDefinition): List<FunSpec> {
        val type = context.classNameForOrDefault(builtinClass.name)
        val kotlin = kotlinOperators(definition)
        // `==` is the equality of the value class, over its bits.
        val (ordering, others) = builtinClass.raw.operators
            .filter { it.name !in EQUALITY }
            .partition { it.name in ORDERING }

        val compareTo = ordering.firstOrNull()?.let {
            FunSpec
                .builder("compareTo")
                .addModifiers(KModifier.OPERATOR)
                .addParameter("other", type)
                .returns(INT)
                .addCode(kotlin.getValue("< ${builtinClass.name}"))
                .build()
        }
        val functions = others.map { operator ->
            val returns = typeResolver.resolve(operator.returnType)
            FunSpec
                .builder(NativeBuiltinClassGenerator.OPERATOR_MAP.getValue(operator.name))
                .addKdocIfPresent(operator)
                .addModifiers(KModifier.OPERATOR)
                .returns(returns)
                .apply { operator.rightType?.let { addParameter("other", typeResolver.resolve(it)) } }
                .addCode(kotlin[key(operator)] ?: body.buildValueEngineOperator(operator, returns == BOOLEAN))
                .build()
        }
        // `compareTo` takes the place of the first ordering operator of the API.
        val position = builtinClass.raw.operators
            .filter { it.name !in EQUALITY }
            .indexOfFirst { it.name in ORDERING }
        return if (compareTo == null) functions else functions.toMutableList().apply { add(position, compareTo) }
    }

    private companion object {
        val EQUALITY = setOf("==", "!=")
        val ORDERING = setOf("<", "<=", ">", ">=")
    }
}
