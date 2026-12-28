package io.github.kingg22.kogot.processor.generators.kotlin

import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy
import com.squareup.kotlinpoet.STAR
import com.squareup.kotlinpoet.TypeName
import io.github.kingg22.kogot.processor.model.TypeInfo

/**
 * The non-null Kotlin type to read a value as, with the element types of a typed collection
 * (`GodotArray<Long>`, `Dictionary<String, Node?>`). Their own nullability is kept.
 */
internal fun TypeInfo.toTypeName(): TypeName {
    val rawType = ClassName.bestGuess(qualifiedName)
    if (typeArguments.isEmpty()) return rawType
    return rawType.parameterizedBy(
        typeArguments.map { argument ->
            if (argument == TypeInfo.STAR) STAR else argument.toTypeName().copy(nullable = argument.isNullable)
        },
    )
}
