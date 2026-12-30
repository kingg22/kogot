package io.github.kingg22.kogot.processor.ksp

import com.google.devtools.ksp.getAllSuperTypes
import com.google.devtools.ksp.getConstructors
import com.google.devtools.ksp.getDeclaredFunctions
import com.google.devtools.ksp.isConstructor
import com.google.devtools.ksp.symbol.ClassKind
import com.google.devtools.ksp.symbol.FileLocation
import com.google.devtools.ksp.symbol.KSAnnotation
import com.google.devtools.ksp.symbol.KSClassDeclaration
import com.google.devtools.ksp.symbol.KSDeclaration
import com.google.devtools.ksp.symbol.KSFunctionDeclaration
import com.google.devtools.ksp.symbol.KSNode
import com.google.devtools.ksp.symbol.KSPropertyDeclaration
import com.google.devtools.ksp.symbol.KSType
import com.google.devtools.ksp.symbol.KSTypeAlias
import com.google.devtools.ksp.symbol.KSTypeArgument
import com.google.devtools.ksp.symbol.KSTypeParameter
import com.google.devtools.ksp.symbol.KSTypeReference
import com.google.devtools.ksp.symbol.Modifier
import com.google.devtools.ksp.symbol.Nullability
import io.github.kingg22.kogot.processor.model.AnnotationInfo
import io.github.kingg22.kogot.processor.model.ClassInfo
import io.github.kingg22.kogot.processor.model.FunctionInfo
import io.github.kingg22.kogot.processor.model.ParameterInfo
import io.github.kingg22.kogot.processor.model.PropertyInfo
import io.github.kingg22.kogot.processor.model.SignalDeclaration
import io.github.kingg22.kogot.processor.model.SignalParameterInfo
import io.github.kingg22.kogot.processor.model.TypeInfo
import io.github.kingg22.kogot.processor.model.VirtualMethodOverride

private const val UNKNOWN = "<unknown>"
private const val GODOT_VIRTUAL_METHOD_FQN = "io.github.kingg22.godot.api.internal.GodotVirtualMethod"
private const val TYPED_SIGNAL_FQN = "io.github.kingg22.godot.api.signal.TypedSignal"
private const val BUILTIN_SIGNAL_FQN = "io.github.kingg22.godot.api.builtin.Signal"
private const val GODOT_OBJECT_FQN = "io.github.kingg22.godot.api.core.GodotObject"
private const val GODOT_CLASS_FQN = "io.github.kingg22.godot.api.internal.GodotClass"
private const val GODOT_ANNOTATION_FQN = "io.github.kingg22.godot.api.annotations.Godot"
private val TYPED_COLLECTION_FQNS = setOf(
    "io.github.kingg22.godot.api.builtin.GodotArray",
    "io.github.kingg22.godot.api.builtin.Dictionary",
)

/**
 * Extension to convert KSClassDeclaration to ClassInfo.
 */
fun KSClassDeclaration.toClassInfo(): ClassInfo {
    val packageName = packageName.asString()
    val qName = this.qualifiedName
    val qualifiedName = qName?.asString() ?: "$packageName.${simpleName.asString()}"

    val annotations = this.annotations.map { it.toAnnotationInfo() }.toList()
    val modifiers = this.modifiers.map { it.name }.toSet()

    val supertypes = this.superTypes.mapNotNull { it.toTypeInfo() }.toList()

    // Members declared by a `@Godot` superclass are registered on that class, and Godot gives them to every subclass
    // through the class hierarchy: registering them again here duplicates them ("already has signal", issue #212).
    val properties = this.getAllProperties()
        .filterNot { it.isDeclaredInAnotherGodotClass(this) }
        .map { it.toPropertyInfo() }
        .toList()
    val functions = this.getAllFunctions()
        .filterNot { it.isDeclaredInAnotherGodotClass(this) }
        .map { it.toFunctionInfo() }
        .toList()

    val filePath = this.containingFile?.filePath ?: UNKNOWN
    val line = this.getLineNumber()

    // Godot only asks the most derived class for its virtuals, so the ones a `@Godot` superclass overrides must be
    // dispatched from here too (the trampoline calls the Kotlin override, which resolves to the most derived one).
    val godotChain = listOf(this) + superclasses().takeWhile { it.isGodotAnnotated() }
    val overriddenVirtualMethods = godotChain
        .flatMap { cls ->
            cls.getDeclaredFunctions()
                .filter { Modifier.OVERRIDE in it.modifiers }
                .mapNotNull { it.findVirtualMethodOverride() }
        }
        .distinctBy { it.godotName }
    val engineBase = superclasses().firstOrNull { !it.isGodotAnnotated() }

    // A class without declared constructors has the implicit one.
    val constructors = getConstructors().toList()
    val hasNoArgConstructor = constructors.isEmpty() || constructors.any { constructor ->
        Modifier.PRIVATE !in constructor.modifiers &&
            Modifier.PROTECTED !in constructor.modifiers &&
            constructor.parameters.all { it.hasDefault }
    }

    return ClassInfo(
        hasNoArgConstructor = hasNoArgConstructor,
        qualifiedName = qualifiedName,
        shortName = simpleName.asString(),
        packageName = packageName,
        supertypes = supertypes,
        properties = properties,
        functions = functions,
        annotations = annotations,
        modifiers = modifiers,
        filePath = filePath,
        lineNumber = line,
        overriddenVirtualMethods = overriddenVirtualMethods,
        engineBaseClassName = engineBase?.simpleName?.asString(),
    )
}

/** The superclass chain, nearest first (interfaces excluded). */
private fun KSClassDeclaration.superclasses(): Sequence<KSClassDeclaration> = generateSequence(superclass()) {
    it.superclass()
}

private fun KSClassDeclaration.superclass(): KSClassDeclaration? = superTypes
    .mapNotNull { it.resolve().declaration as? KSClassDeclaration }
    .firstOrNull { it.classKind == ClassKind.CLASS }

private fun KSClassDeclaration.isGodotAnnotated(): Boolean = annotations.any { annotation ->
    val decl = annotation.annotationType.resolve().declaration as? KSClassDeclaration
    decl?.qualifiedName?.asString() == GODOT_ANNOTATION_FQN
}

/** `true` for a member of [owner] that a `@Godot` superclass of it declares, and so registers itself. */
private fun KSDeclaration.isDeclaredInAnotherGodotClass(owner: KSClassDeclaration): Boolean {
    val declaring = parentDeclaration as? KSClassDeclaration ?: return false
    return declaring != owner && declaring.isGodotAnnotated()
}

/**
 * Walks the override chain via [KSFunctionDeclaration.findOverridee] up to the engine-generated root
 * declaration annotated `@GodotVirtualMethod`, if any. Annotations aren't inherited across `override`,
 * so the user's own declaration never carries it directly — only the original `api/generated` stub does.
 */
private fun KSFunctionDeclaration.findVirtualMethodOverride(): VirtualMethodOverride? {
    var current: KSFunctionDeclaration? = this
    while (current != null) {
        val marker = current.annotations.firstOrNull { it.isGodotVirtualMethod() }
        if (marker != null) {
            val godotName = marker.arguments.firstOrNull { it.name?.asString() == "godotName" }?.value as? String
            val owner = current.parentDeclaration as? KSClassDeclaration
            if (godotName != null && owner != null) {
                return VirtualMethodOverride(
                    godotName = godotName,
                    enginePackageName = owner.packageName.asString(),
                    engineClassShortName = owner.simpleName.asString(),
                )
            }
            return null
        }
        current = current.findOverridee() as? KSFunctionDeclaration
    }
    return null
}

private fun KSAnnotation.isGodotVirtualMethod(): Boolean {
    val decl = this.annotationType.resolve().declaration as? KSClassDeclaration ?: return false
    return decl.qualifiedName?.asString() == GODOT_VIRTUAL_METHOD_FQN
}

/**
 * Gets line number from a KSNode.
 */
private fun KSNode.getLineNumber(): Int {
    val loc = this.location as? FileLocation ?: return 0
    return loc.lineNumber
}

/**
 * Extension to convert KSAnnotation to AnnotationInfo.
 */
fun KSAnnotation.toAnnotationInfo(): AnnotationInfo {
    val annotationType = annotationType.resolve()
    val decl = annotationType.declaration
    val qualifiedName = (decl as? KSClassDeclaration)?.qualifiedName?.asString() ?: UNKNOWN
    val shortName = (decl as? KSClassDeclaration)?.simpleName?.asString() ?: qualifiedName

    val arguments = this.arguments.associate { arg ->
        val name = arg.name?.asString() ?: UNKNOWN

        val value = when (val v = arg.value) {
            is KSType -> {
                val typeDecl = v.declaration
                if (typeDecl is KSClassDeclaration) {
                    typeDecl.qualifiedName?.asString() ?: UNKNOWN
                } else {
                    typeDecl.toString()
                }
            }

            // Enum-typed annotation arguments (e.g. Variant.Type.INT) resolve to the enum entry's
            // own KSClassDeclaration, not a KSType wrapping it.
            is KSClassDeclaration -> v.qualifiedName?.asString() ?: v.simpleName.asString()

            is KSAnnotation -> v.toAnnotationInfo()

            is List<*> -> v.mapNotNull { element ->
                when (element) {
                    is KSAnnotation -> element.toAnnotationInfo()

                    is KSType -> {
                        val typeDecl = element.declaration
                        if (typeDecl is KSClassDeclaration) {
                            typeDecl.qualifiedName?.asString()
                        } else {
                            element.toString()
                        }
                    }

                    is KSClassDeclaration -> element.qualifiedName?.asString() ?: element.simpleName.asString()

                    else -> element?.toString()
                }
            }

            else -> v
        }
        name to value
    }

    @Suppress("UNCHECKED_CAST")
    return AnnotationInfo(
        qualifiedName = qualifiedName,
        shortName = shortName,
        arguments = arguments.filterValues { it != null } as Map<String, Any>,
    )
}

/**
 * Extension to convert KSTypeReference to TypeInfo.
 */
fun KSTypeReference.toTypeInfo(): TypeInfo? {
    val type = this.resolve().takeUnless { it.isError }
    return type?.toTypeInfo()
}

/**
 * Extension to convert KSType to TypeInfo.
 */
fun KSType.toTypeInfo(): TypeInfo {
    val declaration = this.declaration
    val declQName = declaration.qualifiedName
    val qualifiedName = declQName?.asString() ?: UNKNOWN

    return TypeInfo(
        qualifiedName = qualifiedName,
        shortName = declaration.simpleName.asString(),
        isNullable = this.nullability == Nullability.NULLABLE,
        isPrimitive = false,
    )
}

/**
 * Extension to convert KSPropertyDeclaration to PropertyInfo.
 */
fun KSPropertyDeclaration.toPropertyInfo(): PropertyInfo {
    // Delegated properties without an explicit type (`by signal<...>()`) resolve to the delegate's value type.
    val resolvedType = type.resolve()
    val typeInfo = resolvedType.takeUnless { it.isError }?.toSignatureTypeInfo() ?: TypeInfo(UNKNOWN, UNKNOWN)
    val annotations = this.annotations.map { it.toAnnotationInfo() }.toList()
    val modifiers = this.modifiers.map { it.name }.toSet()

    return PropertyInfo(
        name = simpleName.asString(),
        type = typeInfo,
        isMutable = this.isMutable,
        hasDefaultValue = false,
        annotations = annotations,
        modifiers = modifiers,
        lineNumber = getLineNumber(),
        signal = resolvedType.toSignalDeclaration(),
    )
}

/**
 * Reads the signal a property type declares: `TypedSignal<(value: Long) -> Unit>` gives its parameters with the
 * names Kotlin keeps as `@ParameterName` on each type argument; the builtin `Signal` gives [SignalDeclaration.Builtin].
 */
private fun KSType.toSignalDeclaration(): SignalDeclaration? {
    if (isError) return null
    return when (declaration.qualifiedName?.asString()) {
        BUILTIN_SIGNAL_FQN -> SignalDeclaration.Builtin

        TYPED_SIGNAL_FQN -> {
            val function = arguments.singleOrNull()?.type?.resolve()?.expandTypeAliases()
            when {
                function == null || function.isError -> SignalDeclaration.Invalid("its type argument is unresolved")

                !function.isFunctionType -> SignalDeclaration.Invalid(
                    "'${function.declaration.simpleName.asString()}' is not a function type",
                )

                // The last type argument of FunctionN is the return type (Unit, enforced by TypedSignal's bound).
                else -> SignalDeclaration.Typed(function.arguments.dropLast(1).map { it.toSignalParameter() })
            }
        }

        else -> null
    }
}

private fun KSTypeArgument.toSignalParameter(): SignalParameterInfo {
    val reference = type
    val resolved = reference?.resolve()?.takeUnless { it.isError }?.expandTypeAliases()
    // KSP2 exposes @ParameterName on the reference and on the resolved type; either is enough.
    val name = (reference?.annotations.orEmpty() + resolved?.annotations.orEmpty())
        .firstOrNull { it.shortName.asString() == "ParameterName" }
        ?.arguments
        ?.firstOrNull()
        ?.value as? String
    return SignalParameterInfo(
        name = name.orEmpty(),
        type = resolved?.toTypeInfo() ?: TypeInfo(UNKNOWN, UNKNOWN),
        godotClassName = resolved?.takeIf { it.isGodotObject() }?.let { it.registeredGodotClassName().orEmpty() },
    )
}

/**
 * The class Godot knows this type as: the nearest class in its hierarchy registered with Godot, a user `@Godot` class
 * by its simple name or an engine class by its `@GodotClass` name. A Kotlin subclass that is not registered is seen
 * by Godot as that ancestor.
 */
private fun KSType.registeredGodotClassName(): String? {
    var current = declaration as? KSClassDeclaration
    while (current != null) {
        for (annotation in current.annotations) {
            when (annotation.annotationType.resolve().declaration.qualifiedName?.asString()) {
                GODOT_ANNOTATION_FQN -> return current.simpleName.asString()
                GODOT_CLASS_FQN -> return annotation.arguments.firstOrNull()?.value as? String
            }
        }
        current = current.superTypes
            .map { it.resolve().declaration }
            .filterIsInstance<KSClassDeclaration>()
            .firstOrNull { it.classKind == ClassKind.CLASS }
    }
    return null
}

/** Follows (possibly nested) type aliases: `typealias Hit = (damage: Long) -> Unit` resolves to the function type. */
private tailrec fun KSType.expandTypeAliases(): KSType {
    val alias = declaration as? KSTypeAlias ?: return this
    val expanded = alias.type.resolve()
    return if (isMarkedNullable) expanded.makeNullable().expandTypeAliases() else expanded.expandTypeAliases()
}

private fun KSType.isGodotObject(): Boolean {
    val classDeclaration = declaration as? KSClassDeclaration ?: return false
    return classDeclaration.qualifiedName?.asString() == GODOT_OBJECT_FQN ||
        classDeclaration.getAllSuperTypes().any { it.declaration.qualifiedName?.asString() == GODOT_OBJECT_FQN }
}

/**
 * The type of an exported property, method parameter or return, read through its type aliases. A typed collection
 * keeps its element types. A Godot object carries its Godot class name; a class that is not registered itself (neither
 * an engine class nor `@Godot`) gets none, because the engine never hands back an instance of it.
 *
 * [bindings] holds what each type parameter of the aliases being expanded stands for, so `Values<Long>` of
 * `typealias Values<T> = GodotArray<T>` is a `GodotArray<Long>`.
 */
private fun KSType.toSignatureTypeInfo(bindings: Map<String, TypeInfo> = emptyMap()): TypeInfo {
    fun KSTypeArgument.toElementTypeInfo() =
        type?.resolve()?.takeUnless { it.isError }?.toSignatureTypeInfo(bindings) ?: TypeInfo.STAR

    fun TypeInfo.markedNullableAsUsed() = copy(isNullable = isNullable || isMarkedNullable)

    when (val current = declaration) {
        is KSTypeAlias -> {
            val aliasBindings = current.typeParameters.map { it.name.asString() }
                .zip(arguments.map { it.toElementTypeInfo() })
                .toMap()
            return current.type.resolve().toSignatureTypeInfo(aliasBindings).markedNullableAsUsed()
        }

        is KSTypeParameter -> bindings[current.name.asString()]?.let { return it.markedNullableAsUsed() }
    }

    if (!isGodotObject()) {
        val typeInfo = toTypeInfo()
        if (typeInfo.qualifiedName !in TYPED_COLLECTION_FQNS) return typeInfo
        return typeInfo.copy(typeArguments = arguments.map { it.toElementTypeInfo() })
    }
    val isRegistered = declaration.annotations.any {
        it.annotationType.resolve().declaration.qualifiedName?.asString() in
            setOf(GODOT_ANNOTATION_FQN, GODOT_CLASS_FQN)
    }
    return toTypeInfo().copy(godotClassName = if (isRegistered) registeredGodotClassName() else null)
}

/**
 * Extension to convert KSFunctionDeclaration to FunctionInfo.
 */
fun KSFunctionDeclaration.toFunctionInfo(): FunctionInfo {
    // `Unit` is "no return value", the same as `null` for FunctionInfo; a type alias of it too.
    val returnTypeInfo = returnType?.resolve()?.takeUnless { it.isError }?.toSignatureTypeInfo()
        ?.takeUnless { it.qualifiedName == "kotlin.Unit" && !it.isNullable }
    val annotations = this.annotations.map { it.toAnnotationInfo() }.toList()
    val modifiers = this.modifiers.map { it.name }.toSet()

    val parameters = this.parameters.map { param ->
        ParameterInfo(
            name = param.name?.asString() ?: UNKNOWN,
            type = param.type.resolve().takeUnless { it.isError }?.toSignatureTypeInfo() ?: TypeInfo(UNKNOWN, UNKNOWN),
            hasDefaultValue = param.hasDefault,
            isVararg = param.isVararg,
        )
    }

    val simpleNameStr = simpleName.asString()

    return FunctionInfo(
        name = simpleNameStr,
        returnType = returnTypeInfo,
        parameters = parameters,
        annotations = annotations,
        modifiers = modifiers,
        isConstructor = isConstructor(),
    )
}
