package io.github.kingg22.godot.internal.binding

import kotlinx.cinterop.COpaquePointer
import kotlin.native.concurrent.ThreadLocal
import kotlin.reflect.KClass

/** One construction in progress: the native object waiting for its Kotlin instance. */
private class Pending(val type: KClass<*>, val pointer: COpaquePointer) {
    var claimed = false
}

/** The innermost construction of this thread; the enclosing ones are held by their [ConstructionContext.wrapping]. */
@ThreadLocal
private var current: Pending? = null

/**
 * Hands a native object pointer to the Kotlin instance being built around it, without the pointer being a
 * constructor parameter (issue #269).
 *
 * Whoever wraps a pointer runs the constructor inside [wrapping], and the root class claims the pointer from its
 * own initializer with `claim(this::class)`. That runs before any property initializer or `init` block of a
 * subclass, so all of them already see the pointer.
 *
 * Any number of constructions can be in progress. Each thread has its own, and on one thread they can only nest
 * ([wrapping] does not suspend): each [wrapping] call creates its own [Pending], makes it the current one and puts
 * the enclosing one back when it ends, however it ends.
 *
 * The pointer is keyed by the runtime class. An object of another class built while the arguments of a superclass
 * constructor are being evaluated, which happens before the root initializer runs, cannot take it. The one case
 * this does not cover is such an argument building another instance of the *same* class outside [wrapping].
 */
@InternalBinding
public object ConstructionContext {
    /**
     * Runs [construct] so that the instance of [type] it builds claims [pointer].
     *
     * @throws IllegalStateException when [construct] returns without an instance of exactly [type] claiming it.
     */
    public fun <T : Any> wrapping(pointer: COpaquePointer, type: KClass<T>, construct: () -> T): T {
        val enclosing = current
        val mine = Pending(type, pointer)
        current = mine
        try {
            val instance = construct()
            check(mine.claimed) { "No instance of ${type.qualifiedName} claimed the native pointer" }
            return instance
        } finally {
            current = enclosing
        }
    }

    /**
     * The pointer waiting for an instance of [type] on this thread, handed out once; `null` when there is none, which
     * means the caller is being constructed from Kotlin and has no native object yet.
     */
    public fun claim(type: KClass<*>): COpaquePointer? {
        val pending = current ?: return null
        if (pending.claimed || pending.type != type) return null
        pending.claimed = true
        return pending.pointer
    }
}
