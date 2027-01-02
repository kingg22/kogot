package io.github.kingg22.godot.internal.binding

import io.github.kingg22.godot.api.core.GodotObject
import kotlin.reflect.KClass

/**
 * The registered `@Godot` classes, so that calling their constructor from Kotlin (`Player()`) builds the same object
 * `instantiate<Player>()` does (issue #269). The engine class constructor creates the native base object and hands the
 * instance to the class's `attach`, provided by the binding when it registers the class.
 *
 * `attach` runs inside the superclass constructor: the subclass initializers have not run yet. Godot already treats the
 * object as the registered class from there on, and nothing destroys it if one of them throws.
 *
 * One difference with an object the engine creates: `NOTIFICATION_POSTINITIALIZE` reaches the engine half only, not
 * the class's `_notification`. Set up state in `init`, which runs on both paths.
 */
@InternalBinding
public object KotlinClasses {
    private class Entry(val godotName: String, val attach: (GodotObject) -> Unit)

    // Written on the main thread while the extension registers and unregisters its classes, only read in between.
    private val entries = mutableMapOf<KClass<*>, Entry>()

    public fun register(type: KClass<out GodotObject>, godotName: String, attach: (GodotObject) -> Unit) {
        entries[type] = Entry(godotName, attach)
    }

    public fun unregister(godotName: String) {
        val _ = entries.values.removeAll { it.godotName == godotName }
    }

    /** @throws IllegalStateException when [type] is not a registered class. */
    public fun attacherOf(type: KClass<*>): (GodotObject) -> Unit = checkNotNull(entries[type]?.attach) {
        "${type.qualifiedName} cannot be constructed from Kotlin: it is not a registered @Godot class"
    }
}
