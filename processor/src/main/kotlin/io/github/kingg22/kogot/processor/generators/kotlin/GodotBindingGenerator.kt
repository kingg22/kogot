package io.github.kingg22.kogot.processor.generators.kotlin

import com.squareup.kotlinpoet.ANY
import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.FileSpec
import com.squareup.kotlinpoet.FunSpec
import com.squareup.kotlinpoet.KModifier
import com.squareup.kotlinpoet.MAP
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy
import com.squareup.kotlinpoet.PropertySpec
import com.squareup.kotlinpoet.STRING
import com.squareup.kotlinpoet.TypeSpec
import com.squareup.kotlinpoet.joinToCode
import com.squareup.kotlinpoet.withIndent
import io.github.kingg22.kogot.processor.diagnostics.DiagnosticCode
import io.github.kingg22.kogot.processor.diagnostics.DiagnosticLocation
import io.github.kingg22.kogot.processor.diagnostics.DiagnosticMessage
import io.github.kingg22.kogot.processor.model.AnnotationInfo
import io.github.kingg22.kogot.processor.model.ClassInfo
import io.github.kingg22.kogot.processor.model.FunctionInfo
import io.github.kingg22.kogot.processor.model.GodotPrimitives
import io.github.kingg22.kogot.processor.model.PropertyInfo
import io.github.kingg22.kogot.processor.model.SignalDeclaration
import io.github.kingg22.kogot.processor.model.TypeInfo
import io.github.kingg22.kogot.processor.model.engineBaseClassShortName
import io.github.kingg22.kogot.processor.model.getExportedMethods
import io.github.kingg22.kogot.processor.model.getParentClassShortName
import io.github.kingg22.kogot.processor.model.getRegisterSignalAnnotation
import io.github.kingg22.kogot.processor.model.hasExport
import io.github.kingg22.kogot.processor.model.hasGodotAnnotation
import io.github.kingg22.kogot.processor.resolver.DefaultVariantTypeResolver
import io.github.kingg22.kogot.processor.resolver.VariantTypeResolver
import java.io.File

private const val GETTER_PREFIX = "_get_"
private const val SETTER_PREFIX = "_set_"

/** `_physics_process` -> `physicsProcess`, matching codegen's `VirtualCallImplGen.trampolineName`. */
private fun godotVirtualTrampolineName(godotName: String): String =
    godotName.removePrefix("_").split("_").filter { it.isNotEmpty() }.mapIndexed { index, part ->
        if (index == 0) part else part.replaceFirstChar(Char::uppercaseChar)
    }.joinToString("")

/**
 * A generated Kotlin file, ready to be written by the caller.
 *
 * @param sourceClassNames qualified names of the `ClassInfo`s this file was derived from, used by the
 *   caller to scope KSP incremental-compilation dependencies to the actual source files involved.
 */
data class GeneratedFile(
    val relativePath: String,
    val content: String,
    val sourceClassNames: List<String> = emptyList(),
)

/** Result of a generation pass: the files produced plus any diagnostics raised along the way. */
data class GenerationResult(val files: List<GeneratedFile>, val diagnostics: List<DiagnosticMessage>)

/**
 * Generates Kotlin binding code (`<Class>_Binding` objects) for `@Godot`-annotated classes.
 */
class GodotBindingGenerator(
    private val typeResolver: VariantTypeResolver = DefaultVariantTypeResolver(),
    /** Package of the `GeneratedBindings` aggregator; derived from the first class when null. */
    private val bindingsPackage: String? = null,
) {

    fun generate(classes: List<ClassInfo>): GenerationResult {
        val files = mutableListOf<GeneratedFile>()
        val diagnostics = mutableListOf<DiagnosticMessage>()

        val godotClasses = classes.filter { it.hasGodotAnnotation() }

        if (godotClasses.isEmpty()) {
            return GenerationResult(emptyList(), emptyList())
        }

        for (classInfo in godotClasses) {
            try {
                files.add(generateBindingFile(classInfo))
            } catch (e: Exception) {
                diagnostics.add(
                    DiagnosticMessage.error(
                        code = DiagnosticCode.GENERATION_FAILED,
                        message = "Failed to generate binding for ${classInfo.qualifiedName}: ${e.message}",
                        location = DiagnosticLocation(
                            classInfo.filePath,
                            classInfo.lineNumber,
                            0,
                        ),
                    ),
                )
            }
        }

        files.add(generateCallbacksFile(godotClasses))
        files.add(generateScriptRegistryFile(godotClasses))

        return GenerationResult(files, diagnostics)
    }

    private fun generateBindingFile(classInfo: ClassInfo): GeneratedFile {
        val bindingClassName = "${classInfo.shortName}_Binding"
        val packageName = classInfo.packageName

        val parentClassName = classInfo.getParentClassShortName()
            ?: error("No parent class")
        val engineBaseClassName = classInfo.engineBaseClassShortName() ?: parentClassName

        val classType = ClassName.bestGuess(classInfo.qualifiedName)

        val fileSpec = FileSpec
            .builder(packageName, bindingClassName)
            .applyCommonConfig()
            .optInForeignNative()

        val typeSpec = TypeSpec
            .objectBuilder(bindingClassName)
            .addAnnotation(InternalBindingClassName)
            .generateRegisterFun(classInfo, classType, parentClassName, engineBaseClassName)
            .build()

        fileSpec.addType(typeSpec)

        val content = StringBuilder()
        fileSpec.build().writeTo(content)

        return GeneratedFile(
            relativePath = "${packageName.replace('.', '/')}/$bindingClassName.kt",
            content = content.toString(),
            sourceClassNames = listOf(classInfo.qualifiedName),
        )
    }

    private fun TypeSpec.Builder.generateRegisterFun(
        classInfo: ClassInfo,
        classType: ClassName,
        parentClass: String,
        engineBaseClass: String,
    ): TypeSpec.Builder = apply {
        val typeSpecBuilder = this
        val funSpec = FunSpec
            .builder("register")
            .addStatement("%M<%T>(", REGISTER_CLASS, classType)
            .addStatement("⇥%S,", classInfo.shortName)
            // The class hierarchy Godot sees: the direct parent, a `@Godot` class or an engine one.
            .addStatement("%S,", parentClass)
            .addStatement("%M { _, notifyPostInitialize ->", STATIC_C_FUNCTION)
            // The native object is always built as the nearest engine class (see engineBaseClassShortName, #212).
            .addStatement(
                "⇥%M(%S, %S, notifyPostInitialize == %T.%M, ::%T)⇤",
                CREATE_INSTANCE_FUN,
                engineBaseClass,
                classInfo.shortName,
                GDExtensionBoolClassName,
                GDExtensionBoolTrueMember,
                classType,
            )
            .addStatement("},")
            .addGetVirtualArgument(classInfo)
            .addStatement("⇤)")

        // Add signal registrations
        val registerSignalProperties = classInfo.properties.filter { it.getRegisterSignalAnnotation() != null }

        for (prop in registerSignalProperties) {
            val annotation = prop.getRegisterSignalAnnotation()
            if (annotation != null) {
                val annotationCode = buildRegisterSignalAnnotationCode(prop, annotation)
                funSpec
                    .addStatement("%M(⇥", REGISTER_CUSTOM_SIGNAL)
                    .addStatement("%S,", classInfo.shortName)
                    .addCode("%L", annotationCode)
                    .addStatement("⇤)")
            }
        }

        /*
         Add property registrations
         */
        val exportProperties = classInfo.properties.filter { it.hasExport() }
        for ((name, type, isMutable) in exportProperties) {
            val variantType = typeResolver.resolve(type.qualifiedName)
            val propGetterName = "_godot_get_$name"
            val propSetterName = if (isMutable) "_godot_set_$name" else null
            val setterName = if (isMutable) SETTER_PREFIX + name else ""
            val getterName = GETTER_PREFIX + name

            // Generate getter trampoline
            val getterProperty = generateGetterMethodTrampoline(
                trampolineName = propGetterName,
                propName = name,
                classType = classType,
                type = type,
            )
            typeSpecBuilder.addProperty(getterProperty)

            // Generate setter trampoline (only if mutable)
            if (isMutable) {
                val setterProperty = generateSetterMethodTrampoline(
                    trampolineName = propSetterName!!,
                    propName = name,
                    classType = classType,
                    type = type,
                )
                typeSpecBuilder.addProperty(setterProperty)

                funSpec.addStatement(
                    "%M(%S, %S, %T.%L, %N)",
                    REGISTER_METHOD_SETTER,
                    classInfo.shortName,
                    setterName,
                    VARIANT_TYPE_CLASS_NAME,
                    variantType,
                    propSetterName,
                )
            }

            funSpec.addStatement(
                "%M(%S, %S, %T.%L, %N)",
                REGISTER_METHOD_GETTER,
                classInfo.shortName,
                getterName,
                VARIANT_TYPE_CLASS_NAME,
                variantType,
                propGetterName,
            )

            funSpec.addStatement(
                "%M(%S, %S, %T.%L, %S, %S)",
                REGISTER_PROPERTY,
                classInfo.shortName,
                name,
                VARIANT_TYPE_CLASS_NAME,
                variantType,
                getterName,
                setterName,
            )
        }

        /*
         Add method registrations
         */
        val exportedMethods = classInfo.getExportedMethods()
        for (function in exportedMethods) {
            val trampolineName = "_godot_call_${function.name}"
            val trampolineProperty = generateMethodInvocationTrampoline(trampolineName, function, classType)
            typeSpecBuilder.addProperty(trampolineProperty)
            funSpec.addCode(buildRegisterMethodCode(classInfo, function, trampolineName))
        }

        typeSpecBuilder.addFunction(funSpec.build())

        typeSpecBuilder.addFunction(
            FunSpec
                .builder("unregister")
                .addStatement("%M(%S)", UNREGISTER_CLASS, classInfo.shortName)
                .build(),
        )
    }

    /**
     * Appends the `getVirtual` argument to a `registerClass<T>(...)` call: a per-class `staticCFunction`
     * dispatching only the Godot virtual methods this specific class overrides (from
     * [ClassInfo.overriddenVirtualMethods]), resolved to their `<EngineClass>VirtualCalls` trampolines.
     */
    private fun FunSpec.Builder.addGetVirtualArgument(classInfo: ClassInfo): FunSpec.Builder = apply {
        val overrides = classInfo.overriddenVirtualMethods
        if (overrides.isEmpty()) {
            addStatement("%M { _, _, _ -> null },", STATIC_C_FUNCTION)
            return@apply
        }

        beginControlFlow("%M { _, funcNamePtr, _ ->", STATIC_C_FUNCTION)
        beginControlFlow("%M(funcNamePtr) { funcName ->", RESOLVE_VIRTUAL_CALL)
        beginControlFlow("when (funcName)·{")
        overrides.forEach { override ->
            addStatement(
                "%S as %T -> %T.%N",
                override.godotName,
                ANY,
                ClassName(override.enginePackageName, "${override.engineClassShortName}VirtualCalls"),
                godotVirtualTrampolineName(override.godotName),
            )
        }
        addStatement("else -> null")
        endControlFlow()
        endControlFlow()
        addCode("⇤},\n")
    }

    private fun generateGetterMethodTrampoline(
        trampolineName: String,
        propName: String,
        classType: ClassName,
        type: TypeInfo,
    ): PropertySpec {
        val initializer = CodeBlock
            .builder()
            .beginControlFlow("%M { _, instancePtr, _, _, returnValue, rError ->", STATIC_C_FUNCTION)
            .beginGuardedCall("${classType.simpleName}.$propName (get)")
            .addStatement("val obj = instancePtr.%M<%T>()", GET_INSTANCE_PTR, classType)
            .beginControlFlow("if (returnValue != null)")
            // Frees the converted Variant once the engine has its copy (#219).
            .addStatement("val value = obj.%L", propName)
            .addCopyReturnVariant("value", type)
            .endControlFlow()
            .addStatement("rError.%M()", CallErrorWritePtr)
            .endGuardedCall()
            .endControlFlow()
            .build()

        return PropertySpec
            .builder(trampolineName, GDExtensionClassMethodCall, KModifier.PUBLIC)
            .initializer(initializer)
            .build()
    }

    /**
     * The prefix that lets a nullable [type] take the engine's `null` as it is; for anything else a value that cannot
     * be read is an error. A `Variant` is never null here: `nil` is one of its values.
     */
    private fun nullArgumentCheck(type: TypeInfo, argument: String): CodeBlock =
        if (type.isNullable && type.qualifiedName != VARIANT_CLASS_NAME.canonicalName) {
            CodeBlock.of("if (%M(%L)) null else ", IS_NULL_OBJECT_ARGUMENT, argument)
        } else {
            CodeBlock.of("")
        }

    /**
     * Writes [source], a value of [type], into `returnValue`. A `Variant` is copied as it is (`nil` when it is `null`),
     * and a `Short`, which has no `toVariant()` of its own, is widened: the generic conversion is experimental API.
     */
    private fun CodeBlock.Builder.addCopyReturnVariant(source: String, type: TypeInfo): CodeBlock.Builder {
        val safe = if (type.isNullable) "?" else ""
        val variant = when (type.qualifiedName) {
            VARIANT_CLASS_NAME.canonicalName ->
                if (type.isNullable) CodeBlock.of("%L ?: %T()", source, VARIANT_CLASS_NAME) else CodeBlock.of(source)

            GodotPrimitives.SHORT -> CodeBlock.of("%L$safe.toLong().%M()", source, TO_VARIANT)

            else -> CodeBlock.of("%L.%M()", source, TO_VARIANT)
        }
        return addStatement("%M(returnValue, %L, %L)", COPY_RETURN_VARIANT, variant, source)
    }

    private fun generateSetterMethodTrampoline(
        trampolineName: String,
        propName: String,
        classType: ClassName,
        type: TypeInfo,
    ): PropertySpec {
        val variantType = typeResolver.resolve(type.qualifiedName)
        val initializer = CodeBlock
            .builder()
            .beginControlFlow("%M { _, instancePtr, args, _, _, rError ->", STATIC_C_FUNCTION)
            .beginGuardedCall("${classType.simpleName}.$propName (set)")
            .addStatement("val obj = instancePtr.%M<%T>()", GET_INSTANCE_PTR, classType)
            .addStatement("val value = args?.%M?.%M", POINTED, POINTED_VALUE)
            .beginControlFlow("if (value == null)")
            .addStatement(
                "rError.%M(%T.%N, 0)",
                CallErrorWritePtr,
                GDExtensionCallErrorType,
                "GDEXTENSION_CALL_ERROR_INSTANCE_IS_NULL",
            )
            .addStatement("return@%M", STATIC_C_FUNCTION)
            .endControlFlow()
            // The Variant copy made to convert the argument is freed (#219).
            .addStatement(
                "obj.%L = %L%M<%T>(value)",
                propName,
                nullArgumentCheck(type, "value"),
                READ_ARGUMENT_OR_NULL,
                type.toTypeName(),
            )
            .withIndent {
                beginControlFlow("?: run")
                    .addStatement(
                        "rError.%M(%T.%N, 0, %T.%L.value.toInt())",
                        CallErrorWritePtr,
                        GDExtensionCallErrorType,
                        "GDEXTENSION_CALL_ERROR_INVALID_ARGUMENT",
                        VARIANT_TYPE_CLASS_NAME,
                        variantType,
                    )
                    .addStatement("return@%M", STATIC_C_FUNCTION)
                endControlFlow()
            }
            .addStatement("rError.%M()", CallErrorWritePtr)
            .endGuardedCall()
            .endControlFlow()
            .build()

        return PropertySpec
            .builder(trampolineName, GDExtensionClassMethodCall, KModifier.PUBLIC)
            .initializer(initializer)
            .build()
    }

    /**
     * Generates a `GDExtensionClassMethodCall` trampoline for an `@ExportMethod`-annotated function:
     * reads each argument out of the `args` array as a `Variant`, calls the real user method, and (if it
     * has a return value) writes the result back. Mirrors [generateGetterMethodTrampoline] /
     * [generateSetterMethodTrampoline] but generalized to N arguments.
     */
    private fun generateMethodInvocationTrampoline(
        trampolineName: String,
        function: FunctionInfo,
        classType: ClassName,
    ): PropertySpec {
        // A method without parameters never reads `args`: naming it would be an unused parameter (-Werror).
        val argsName = if (function.parameters.isEmpty()) "_" else "args"
        // Likewise `returnValue`, for a method that returns nothing.
        val returnValueName = if (function.returnType == null) "_" else "returnValue"
        val builder = CodeBlock
            .builder()
            .beginControlFlow(
                "%M { _, instancePtr, %L, argCount, %L, rError ->",
                STATIC_C_FUNCTION,
                argsName,
                returnValueName,
            )
            .beginGuardedCall("${classType.simpleName}.${function.name}")
            .addStatement("val obj = instancePtr.%M<%T>()", GET_INSTANCE_PTR, classType)

        if (function.parameters.isEmpty()) {
            // Like an engine method bind: a call with arguments to a method that takes none is an error.
            builder
                .beginControlFlow("if (argCount != 0L)")
                .addStatement(
                    "rError.%M(%T.%N, argCount.toInt(), 0)",
                    CallErrorWritePtr,
                    GDExtensionCallErrorType,
                    "GDEXTENSION_CALL_ERROR_TOO_MANY_ARGUMENTS",
                )
                .addStatement("return@%M", STATIC_C_FUNCTION)
                .endControlFlow()
        } else {
            val expected = function.parameters.size
            builder
                .beginControlFlow("if (args == null || argCount != ${expected}L)")
                .addStatement(
                    "rError.%M(if (argCount < ${expected}L) %T.%N else %T.%N, argCount.toInt(), %L)",
                    CallErrorWritePtr,
                    GDExtensionCallErrorType,
                    "GDEXTENSION_CALL_ERROR_TOO_FEW_ARGUMENTS",
                    GDExtensionCallErrorType,
                    "GDEXTENSION_CALL_ERROR_TOO_MANY_ARGUMENTS",
                    expected,
                )
                .addStatement("return@%M", STATIC_C_FUNCTION)
                .endControlFlow()
        }

        val argNames = function.parameters.mapIndexed { index, parameter ->
            val variantType = typeResolver.resolve(parameter.type.qualifiedName)
            val isObject = parameter.type.godotClassName != null
            val kotlinType = parameter.type.toTypeName()
            val argName = "arg$index"
            val nullCheck = nullArgumentCheck(parameter.type, "rawArg$index")

            builder
                .addStatement("val rawArg$index = args.%M(${index}L)", CINTEROP_GET)
                .beginControlFlow("if (rawArg$index == null)")
                .addStatement(
                    "rError.%M(%T.%N, %L, %T.%L.value.toInt())",
                    CallErrorWritePtr,
                    GDExtensionCallErrorType,
                    "GDEXTENSION_CALL_ERROR_INVALID_ARGUMENT",
                    index,
                    VARIANT_TYPE_CLASS_NAME,
                    variantType,
                )
                .addStatement("return@%M", STATIC_C_FUNCTION)
                .endControlFlow()
                .addStatement(
                    "val %L = %L%M<%T>(rawArg$index)",
                    argName,
                    nullCheck,
                    if (isObject) READ_OBJECT_ARGUMENT_OR_NULL else READ_ARGUMENT_OR_NULL,
                    kotlinType,
                )
                .withIndent {
                    beginControlFlow("?: run")
                        .addStatement(
                            "rError.%M(%T.%N, %L, %T.%L.value.toInt())",
                            CallErrorWritePtr,
                            GDExtensionCallErrorType,
                            "GDEXTENSION_CALL_ERROR_INVALID_ARGUMENT",
                            index,
                            VARIANT_TYPE_CLASS_NAME,
                            variantType,
                        )
                        .addStatement("return@%M", STATIC_C_FUNCTION)
                    endControlFlow()
                }

            argName
        }

        val callFormat = "obj.%N(${argNames.joinToString(", ")})"
        if (function.returnType != null) {
            builder
                .addStatement("val result = $callFormat", function.name)
                .beginControlFlow("if (returnValue != null)")
                .addCopyReturnVariant("result", function.returnType)
                .endControlFlow()
        } else {
            builder.addStatement(callFormat, function.name)
        }

        val initializer = builder
            .addStatement("rError.%M()", CallErrorWritePtr)
            .endGuardedCall()
            .endControlFlow()
            .build()

        return PropertySpec
            .builder(trampolineName, GDExtensionClassMethodCall, KModifier.PUBLIC)
            .initializer(initializer)
            .build()
    }

    /** Builds the `registerMethod(...)` call for an `@ExportMethod`-annotated function. */
    private fun buildRegisterMethodCode(
        classInfo: ClassInfo,
        function: FunctionInfo,
        trampolineName: String,
    ): CodeBlock {
        val builder = CodeBlock.builder()
        builder.addStatement("%M(⇥", REGISTER_METHOD)
        builder.addStatement("%S,", classInfo.shortName)
        builder.addStatement("%S,", function.name)

        val hasReturnValue = function.returnType != null
        val returnVariantType = function.returnType?.let { typeResolver.resolve(it.qualifiedName) } ?: "NIL"
        builder.addStatement("hasReturnValue = %L,", hasReturnValue)
        builder.addStatement("returnType = %T.%L,", VARIANT_TYPE_CLASS_NAME, returnVariantType)
        function.returnType?.godotClassName?.let { builder.addStatement("returnClassName = %S,", it) }

        if (function.parameters.isEmpty()) {
            builder.addStatement("arguments = emptyList(),")
        } else {
            builder.addStatement("arguments = listOf(⇥")
            for (parameter in function.parameters) {
                val variantType = typeResolver.resolve(parameter.type.qualifiedName)
                val className = parameter.type.godotClassName
                builder.addStatement(
                    "%T(%T.%L, %S%L),",
                    METHOD_ARGUMENT_CLASS_NAME,
                    VARIANT_TYPE_CLASS_NAME,
                    variantType,
                    parameter.name,
                    className?.let { CodeBlock.of(", className = %S", it) } ?: CodeBlock.of(""),
                )
            }
            builder.addStatement("⇤),")
        }

        builder.addStatement("callFunction = %N,", trampolineName)
        builder.addStatement("⇤)")
        return builder.build()
    }

    private fun buildRegisterSignalAnnotationCode(prop: PropertyInfo, annotation: AnnotationInfo): CodeBlock {
        val builder = CodeBlock.builder()
        builder.addStatement("%T(⇥", REGISTER_SIGNAL_CLASS_NAME)

        val signalName = (annotation.arguments["name"] as? String)?.takeIf { it.isNotEmpty() } ?: prop.name

        @Suppress("UNCHECKED_CAST")
        val paramAnnotations = annotation.arguments["params"] as? List<AnnotationInfo> ?: emptyList()

        val signal = prop.signal
        if (signal is SignalDeclaration.Typed) {
            // Inferred from `TypedSignal<(name: Type, ...) -> Unit>`; validation rejects explicit params here.
            signal.parameters.forEach { parameter ->
                val godotClassName = parameter.godotClassName
                val variantType = if (godotClassName != null) {
                    "OBJECT"
                } else {
                    when (parameter.type.qualifiedName) {
                        // NIL marks a Variant argument (any type) in a signal signature.
                        VARIANT_CLASS_NAME.canonicalName -> "NIL"

                        // Short travels as INT; the resolver does not map it (it is shared with @Export).
                        GodotPrimitives.SHORT -> "INT"

                        else -> typeResolver.resolve(parameter.type.qualifiedName)
                    }
                }
                val arguments = listOfNotNull(
                    CodeBlock.of("%T.%L", VARIANT_TYPE_CLASS_NAME, variantType),
                    CodeBlock.of("%S", parameter.name),
                    godotClassName?.takeIf { it.isNotEmpty() }?.let { CodeBlock.of("className = %S", it) },
                )
                builder.addStatement("%T(%L),", REGISTER_SIGNAL_PARAM_CLASS_NAME, arguments.joinToCode(", "))
            }
        } else if (paramAnnotations.isNotEmpty()) {
            paramAnnotations.forEach { paramAnn ->
                val paramName = (paramAnn.arguments["name"] as? String).orEmpty()
                val typeQualifiedName = paramAnn.arguments["type"] as? String
                    ?: error(
                        "Missing type for signal parameter in ${prop.name}, signal param: $paramName",
                    )
                val entryName = typeQualifiedName.substringAfterLast('.')
                val arguments =
                    listOf(CodeBlock.of("%T.%L", VARIANT_TYPE_CLASS_NAME, entryName), CodeBlock.of("%S", paramName)) +
                        signalParamOptions(paramAnn)
                // Param(Variant.Type.NIL, "name", className = ..., hint = ..., hintString = ..., usages = ...)
                builder.addStatement("%T(%L),", REGISTER_SIGNAL_PARAM_CLASS_NAME, arguments.joinToCode(", "))
            }
        }
        builder.addStatement("name = %S,", signalName)
        builder.addStatement("⇤),")

        return builder.build()
    }

    /**
     * The optional `Param` arguments the user set (className, hint, hintString, usages), forwarded as named arguments;
     * omitted ones keep the annotation defaults.
     */
    private fun signalParamOptions(param: AnnotationInfo): List<CodeBlock> = buildList {
        (param.arguments["className"] as? String)?.takeIf { it.isNotEmpty() }?.let {
            add(CodeBlock.of("className = %S", it))
        }
        (param.arguments["hint"] as? String)?.substringAfterLast('.')?.takeIf { it != "NONE" }?.let {
            add(CodeBlock.of("hint = %T.%L", PropertyHintClassName, it))
        }
        (param.arguments["hintString"] as? String)?.takeIf { it.isNotEmpty() }?.let {
            add(CodeBlock.of("hintString = %S", it))
        }
        (param.arguments["usages"] as? List<*>)?.filterIsInstance<String>()?.takeIf { it.isNotEmpty() }?.let {
            val flags = it.map { flag ->
                CodeBlock.of("%T.%L", PROPERTY_USAGE_FLAGS_CLASS_NAME, flag.substringAfterLast('.'))
            }
            add(CodeBlock.of("usages = arrayOf(%L)", flags.joinToCode(", ")))
        }
    }

    private fun generateCallbacksFile(classes: List<ClassInfo>): GeneratedFile {
        val packageName = bindingsPackage ?: (classes.first().packageName + ".generated")
        val className = "GeneratedBindings"

        val type = TypeSpec
            .classBuilder(className)
            .superclass(BindingInitializationCallbacksClassName)
            .addAnnotation(InternalBindingClassName)
            .addFunction(
                FunSpec
                    .builder("onInitScene")
                    .addModifiers(KModifier.OVERRIDE)
                    .apply {
                        classes.forEach {
                            addStatement(
                                "%T.register()",
                                ClassName(it.packageName, "${it.shortName}_Binding"),
                            )
                        }
                        addStatement(
                            "%T.registerAll(%T.registry)",
                            KOTLIN_SCRIPT_REGISTRY,
                            ClassName(packageName, "ScriptFileRegistry"),
                        )
                        addStatement("%T.registerKotlinScriptLanguageSupport()", KOTLIN_SCRIPT_REGISTRATION)
                    }
                    .build(),
            )
            .addFunction(
                // Reverse-order counterpart of onInitScene. Godot has no GC: on SCENE-level deinit the
                // script-language / resource-format-loader / -saver singletons handed to the engine
                // must be torn down, and each extension class must be unregistered, or their instances
                // and interned signal-name StringNames are reported as leaked at exit (issue #42).
                // Engine references Kotlin still owns (a wrapper reachable at exit never fires its
                // Cleaner) are released first, while the servers are alive and before any class that
                // may still have live instances is unregistered (issue #114).
                FunSpec
                    .builder("onDeInitScene")
                    .addModifiers(KModifier.OVERRIDE)
                    .apply {
                        addStatement("%M()", RELEASE_ALL_PENDING_REF_COUNTED_REFERENCES)
                        addStatement("%T.unregisterKotlinScriptLanguageSupport()", KOTLIN_SCRIPT_REGISTRATION)
                        classes.asReversed().forEach {
                            addStatement(
                                "%T.unregister()",
                                ClassName(it.packageName, "${it.shortName}_Binding"),
                            )
                        }
                    }
                    .build(),
            )
            .build()

        val file = FileSpec
            .builder(packageName, className)
            .applyCommonConfig()
            .addType(type)
            .build()

        val content = StringBuilder()
        file.writeTo(content)

        return GeneratedFile(
            relativePath = "${packageName.replace('.', '/')}/$className.kt",
            content = content.toString(),
            sourceClassNames = classes.map { it.qualifiedName },
        )
    }

    /**
     * Generates `ScriptFileRegistry`: a compile-time map from source file path to the single `@Godot`
     * class declared in that file (plus its registered Godot parent class), used to resolve a `.kt`
     * script resource in the editor to its already-compiled ClassDB class (see issue #42 — Kotlin as a
     * Godot script language).
     *
     * Unlike GDScript's one-class-per-file model, a Kotlin file may declare zero, one, or several
     * top-level `@Godot` classes. Only files with **exactly one** are addressable as a script: files
     * with zero or 2+ are silently excluded (not an error) since there's no unambiguous class to pick.
     *
     * Each file is keyed by its `res://` path ([godotResPath]), the path Godot passes to the loader, never by its
     * absolute path: that one only matched where the build ran, so a binary built in another directory (a worktree,
     * CI, another machine) could not load any `.kt` script (issue #217). A file outside a Godot project cannot be a
     * `res://` script and is excluded too.
     */
    private fun generateScriptRegistryFile(classes: List<ClassInfo>): GeneratedFile {
        val packageName = classes.firstOrNull()?.packageName?.plus(".generated") ?: "io.github.kingg22.godot.generated"
        val className = "ScriptFileRegistry"

        val addressable = classes
            .mapNotNull { classInfo -> godotResPath(classInfo.filePath)?.let { it to classInfo } }
            .groupBy({ it.first }, { it.second })
            .filterValues { it.size == 1 }
            .mapValues { (_, sameFile) -> sameFile.single() }
            .toSortedMap()

        val entryType = KOTLIN_SCRIPT_REGISTRY_ENTRY

        val mapInitializer = if (addressable.isEmpty()) {
            CodeBlock.of("emptyMap()")
        } else {
            CodeBlock.builder()
                .add("mapOf(\n")
                .withIndent {
                    addressable.forEach { (resPath, classInfo) ->
                        addStatement("%S to %T(", resPath, entryType)
                        withIndent {
                            addStatement("%S,", classInfo.shortName)
                            addStatement("%S,", classInfo.getParentClassShortName() ?: "Object")
                            addStatement(
                                "factory = %M(::%T),",
                                SCRIPT_FACTORY,
                                ClassName.bestGuess(classInfo.qualifiedName),
                            )
                            add(buildScriptPropertiesArg(classInfo))
                            add(buildScriptMethodsArg(classInfo))
                        }
                        addStatement("),")
                    }
                }
                .add(")")
                .build()
        }

        val type = TypeSpec
            .objectBuilder(className)
            .addAnnotation(InternalBindingClassName)
            .addKdoc(
                "Maps each source file, by its `res://` path, to the single `@Godot` class it declares, " +
                    "for resolving `.kt` script resources (issue #42). Files with zero or 2+ `@Godot` classes, " +
                    "or outside a Godot project, are not addressable as a script and are excluded.",
            )
            .addProperty(
                PropertySpec
                    .builder("registry", MAP.parameterizedBy(STRING, entryType))
                    .initializer(mapInitializer)
                    .build(),
            )
            .build()

        val file = FileSpec
            .builder(packageName, className)
            .applyCommonConfig()
            .optInForeignNative()
            .addType(type)
            .build()

        val content = StringBuilder()
        file.writeTo(content)

        return GeneratedFile(
            relativePath = "${packageName.replace('.', '/')}/$className.kt",
            content = content.toString(),
            sourceClassNames = classes.map { it.qualifiedName },
        )
    }

    /**
     * Builds the `properties = listOf(...)` argument of a `KotlinScriptRegistry.Entry(...)` call,
     * referencing the same `_godot_get_<name>`/`_godot_set_<name>` trampolines `<Class>_Binding` already
     * generates for ClassDB registration — not a second, duplicated dispatch mechanism (issue #42).
     */
    private fun buildScriptPropertiesArg(classInfo: ClassInfo): CodeBlock {
        val exportProperties = classInfo.properties.filter { it.hasExport() }
        if (exportProperties.isEmpty()) return CodeBlock.of("properties = emptyList(),\n")

        val bindingType = ClassName(classInfo.packageName, "${classInfo.shortName}_Binding")
        val builder = CodeBlock.builder().add("properties = listOf(\n")
        builder.withIndent {
            exportProperties.forEach { (name, type, isMutable) ->
                val variantType = typeResolver.resolve(type.qualifiedName)
                add(
                    "%T(%S, %T.%L, %T.%N, ",
                    KOTLIN_SCRIPT_PROPERTY_DESCRIPTOR,
                    name,
                    VARIANT_TYPE_CLASS_NAME,
                    variantType,
                    bindingType,
                    "_godot_get_$name",
                )
                if (isMutable) {
                    add("%T.%N),\n", bindingType, "_godot_set_$name")
                } else {
                    add("null),\n")
                }
            }
        }
        builder.add("),\n")
        return builder.build()
    }

    /**
     * Builds the `methods = listOf(...)` argument of a `KotlinScriptRegistry.Entry(...)` call,
     * referencing the same `_godot_call_<name>` trampoline `<Class>_Binding` already generates for
     * ClassDB registration — not a second, duplicated dispatch mechanism (issue #42).
     */
    private fun buildScriptMethodsArg(classInfo: ClassInfo): CodeBlock {
        val exportedMethods = classInfo.getExportedMethods()
        if (exportedMethods.isEmpty()) return CodeBlock.of("methods = emptyList(),\n")

        val bindingType = ClassName(classInfo.packageName, "${classInfo.shortName}_Binding")
        val builder = CodeBlock.builder().add("methods = listOf(\n")
        builder.withIndent {
            exportedMethods.forEach { function ->
                addStatement(
                    "%T(%S, %L, %T.%N),",
                    KOTLIN_SCRIPT_METHOD_DESCRIPTOR,
                    function.name,
                    function.parameters.size,
                    bindingType,
                    "_godot_call_${function.name}",
                )
            }
        }
        builder.add("),\n")
        return builder.build()
    }
}

private val PROPERTY_USAGE_FLAGS_CLASS_NAME = PropertyHintClassName.peerClass("PropertyUsageFlags")

/**
 * Opens the guarded body of a generated method-call trampoline (issue #113): the user getter/setter/method runs
 * inside [GUARD_CALLBACK], so a throw is reported to Godot instead of aborting the process across the
 * `staticCFunction` boundary. The body's `return@staticCFunction` early exits keep working (the guard is inline).
 * Close with [endGuardedCall].
 */
private fun CodeBlock.Builder.beginGuardedCall(callback: String): CodeBlock.Builder =
    beginControlFlow("val completed = %M(%S, false)", GUARD_CALLBACK, callback)

/**
 * Closes [beginGuardedCall]: the body completed normally when it reaches the end. A failure is reported to the
 * caller as `INVALID_METHOD`, as godot-rust does for a panicking call: GDExtension has no "the callee threw" code.
 */
private fun CodeBlock.Builder.endGuardedCall(): CodeBlock.Builder = addStatement("true")
    .endControlFlow()
    .beginControlFlow("if (!completed)")
    .addStatement(
        "rError.%M(%T.%N)",
        CallErrorWritePtr,
        GDExtensionCallErrorType,
        "GDEXTENSION_CALL_ERROR_INVALID_METHOD",
    )
    .endControlFlow()

/**
 * The `res://` path of the source file [sourcePath]: its path relative to the nearest enclosing directory that holds a
 * `project.godot`, which is what `res://` means to Godot. `null` for a blank path or a file outside any Godot project.
 */
internal fun godotResPath(sourcePath: String): String? {
    if (sourcePath.isBlank()) return null
    val file = File(sourcePath).absoluteFile
    return generateSequence(file.parentFile) { it.parentFile }
        .firstOrNull { File(it, "project.godot").isFile }
        ?.let { root -> "res://" + file.relativeTo(root).invariantSeparatorsPath }
}
