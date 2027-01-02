package io.github.kingg22.kogot.compiler.diagnostics

import org.jetbrains.kotlin.diagnostics.DiagnosticFactory1DelegateProvider
import org.jetbrains.kotlin.diagnostics.KtDiagnosticFactoryToRendererMap
import org.jetbrains.kotlin.diagnostics.KtDiagnosticsContainer
import org.jetbrains.kotlin.diagnostics.PositioningStrategyKinds
import org.jetbrains.kotlin.diagnostics.Severity
import org.jetbrains.kotlin.diagnostics.error1
import org.jetbrains.kotlin.diagnostics.error2
import org.jetbrains.kotlin.diagnostics.rendering.BaseDiagnosticRendererFactory
import org.jetbrains.kotlin.diagnostics.rendering.CommonRenderers
import org.jetbrains.kotlin.diagnostics.warning1
import org.jetbrains.kotlin.diagnostics.warning3
import org.jetbrains.kotlin.fir.analysis.diagnostics.FirDiagnosticRenderers
import org.jetbrains.kotlin.fir.types.ConeKotlinType

/**
 * Diagnostics reported by the kogot compiler plugin. `FirErrors` is not part of the plugin API, so kogot owns them.
 */
object KogotDiagnostics : KtDiagnosticsContainer() {
    /**
     * "Hello kogot": emitted for every call whose `@MustBeVariant` contract was validated.
     *
     * INFO severity on purpose: the DSL has no helper for it (hence the delegate provider), and a warning
     * would break builds using `allWarningsAsErrors`.
     */
    val MUST_BE_VARIANT_CHECKED by DiagnosticFactory1DelegateProvider<String>(
        Severity.INFO,
        PositioningStrategyKinds.DEFAULT,
        this,
    )

    /** A type that can never be converted to a `Variant` flows into a `@MustBeVariant` position. Args: type, position. */
    val NOT_VARIANT_COMPATIBLE by error2<ConeKotlinType, String>()

    /**
     * The value's static type (`Any?`, an unbounded `T`, an interface...) may or may not be Variant compatible: it is
     * only checked at runtime. Args: type, position, how to fix it. Suppressible by name.
     */
    val MUST_BE_VARIANT_UNKNOWN_TYPE by warning3<ConeKotlinType, String, String>()

    /** A reference (`::anyToVariant`) to a function with a `@MustBeVariant` contract: calls through it are unchecked. */
    val MUST_BE_VARIANT_UNCHECKED_REFERENCE by warning1<String>()

    /** A property delegated to `signal(...)` without `@RegisterSignal`: Godot never learns the signal. Args: name. */
    val SIGNAL_NOT_REGISTERED by error1<String>(PositioningStrategyKinds.DECLARATION_NAME)

    override fun getRendererFactory(): BaseDiagnosticRendererFactory = KogotDiagnosticRenderers
}

private object KogotDiagnosticRenderers : BaseDiagnosticRendererFactory() {
    @Suppress("ktlint:standard:property-naming") // Overrides the platform's `MAP`.
    override val MAP by KtDiagnosticFactoryToRendererMap("Kogot") { map ->
        map.put(
            KogotDiagnostics.MUST_BE_VARIANT_CHECKED,
            "Hello kogot: validated the @MustBeVariant contract of ''{0}''.",
            CommonRenderers.STRING,
        )
        map.put(
            KogotDiagnostics.NOT_VARIANT_COMPATIBLE,
            "Type ''{0}'' is not Variant compatible, but {1} requires a @MustBeVariant type.",
            FirDiagnosticRenderers.RENDER_TYPE,
            CommonRenderers.STRING,
        )
        map.put(
            KogotDiagnostics.MUST_BE_VARIANT_UNKNOWN_TYPE,
            "The value for {1} has the open type ''{0}'': whether it is Variant compatible " +
                "is only known at runtime. {2}",
            FirDiagnosticRenderers.RENDER_TYPE,
            CommonRenderers.STRING,
            CommonRenderers.STRING,
        )
        map.put(
            KogotDiagnostics.MUST_BE_VARIANT_UNCHECKED_REFERENCE,
            "Calls through a reference to ''{0}'' bypass its @MustBeVariant contract " +
                "and are only checked at runtime. " +
                "Call it directly, or suppress with @Suppress(\"MUST_BE_VARIANT_UNCHECKED_REFERENCE\").",
            CommonRenderers.STRING,
        )
        map.put(
            KogotDiagnostics.SIGNAL_NOT_REGISTERED,
            "Signal ''{0}'' is not registered: annotate it with @RegisterSignal, " +
                "or Godot rejects every emit and connect.",
            CommonRenderers.STRING,
        )
    }
}
