package io.github.kingg22.godot.internal.bridge

/** The `Node` virtual methods the spike dispatches to Kotlin. */
interface NodeVirtuals {
    fun ready() {}

    fun process(delta: Double) {}

    /** The engine destroyed the object. */
    fun freed() {}
}
