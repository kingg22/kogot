package io.github.kingg22.godot.codegen.extensionapi.impl.knative.impl

import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.FunSpec

/**
 * A builtin written by hand as a `value class` over a `Long`: everything that tells it apart from the others. The
 * generator takes the API surface (constructors, methods, operators, constants, docs) from `extension_api.json` and
 * the bodies from here, so a new class is a new definition in [VALUE_CLASSES].
 *
 * @property godotName name in `extension_api.json`.
 * @property kotlinName name of the generated class.
 * @property storage how the value is kept in `bits` and moved to and from the engine.
 * @property methods Godot method name to its body, given whether the build is double precision. A method without
 * one fails the generation.
 * @property operators `operator right_type` to its body, given whether the build is double precision. An operator
 * without one goes to the engine. `< <type>` is the body of `compareTo`.
 * @property helpers private functions of the companion object that the bodies call.
 * @property isSupported whether the value fits a `Long`, given whether the build is double precision.
 */
internal class ValueClassDefinition(
    val godotName: String,
    val storage: ValueStorage,
    val methods: (isDoublePrecision: Boolean) -> Map<String, CodeBlock>,
    val operators: (isDoublePrecision: Boolean) -> Map<String, CodeBlock>,
    val kotlinName: String = godotName,
    val helpers: List<FunSpec> = emptyList(),
    val isSupported: (isDoublePrecision: Boolean) -> Boolean = { true },
) {
    companion object {
        /** The builtins written by hand. */
        internal val VALUE_CLASSES: List<ValueClassDefinition> = listOf(
            Vector2KotlinMath.definition,
            Vector2iKotlinMath.definition,
            ValueClassDefinition(
                godotName = "RID",
                kotlinName = "Rid",
                storage = SingleId,
                methods = { _ ->
                    mapOf(
                        "is_valid" to kotlinCode("return bits != 0L"),
                        "get_id" to kotlinCode("return bits"),
                    )
                },
                operators = { _ ->
                    mapOf(
                        "not " to kotlinCode("return bits == 0L"),
                        // The engine's id is unsigned.
                        "< RID" to kotlinCode("return bits.toULong().compareTo(other.bits.toULong())"),
                    )
                },
            ),
        )
    }
}
