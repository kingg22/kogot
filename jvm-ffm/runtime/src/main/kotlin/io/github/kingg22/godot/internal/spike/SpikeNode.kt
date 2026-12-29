package io.github.kingg22.godot.internal.spike

import io.github.kingg22.godot.internal.bridge.ClassDBBridge
import io.github.kingg22.godot.internal.bridge.NodeVirtuals
import java.util.concurrent.atomic.AtomicInteger

/** Hand-written user class of the spike: what `class SpikeNode : Node()` will look like from the engine's side. */
class SpikeNode : NodeVirtuals {
    // Only the first instance logs, so a benchmark with thousands of nodes stays quiet.
    private val logs = created.getAndIncrement() == 0
    private var frames = 0L
    private var elapsed = 0.0

    override fun ready() {
        if (logs) println("[Java] SpikeNode._ready")
    }

    override fun process(delta: Double) {
        frames++
        elapsed += delta
    }

    override fun freed() {
        if (logs) println("[Java] SpikeNode freed after $frames _process calls ($elapsed s)")
    }

    companion object {
        private val created = AtomicInteger()

        @JvmStatic
        fun definition() = ClassDBBridge.ClassDefinition("SpikeNode", "Node", ::SpikeNode)
    }
}
