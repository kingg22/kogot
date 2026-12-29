package io.github.kingg22.godot.internal.bridge

import java.lang.foreign.MemorySegment

/** The `Node` virtual methods the spike dispatches to Kotlin. */
interface NodeVirtuals {
    /** The engine object this instance implements, before any other callback. */
    fun attached(owner: MemorySegment) {}

    fun ready() {}

    fun process(delta: Double) {}

    /** The engine destroyed the object. */
    fun freed() {}
}
