package io.github.kingg22.godot.internal.spike

import io.github.kingg22.godot.internal.bridge.ClassDBBridge
import io.github.kingg22.godot.internal.bridge.EngineCalls
import io.github.kingg22.godot.internal.bridge.NodeVirtuals
import java.lang.foreign.MemorySegment
import java.util.concurrent.atomic.AtomicInteger

/** Hand-written user class of the spike: what `class SpikeNode : Node()` will look like from the engine's side. */
class SpikeNode(private val engine: EngineCalls) : NodeVirtuals {
    private var owner: MemorySegment = MemorySegment.NULL

    // Only the first instance logs, so a benchmark with thousands of nodes stays quiet.
    private val logs = created.getAndIncrement() == 0
    private var frames = 0L
    private var elapsed = 0.0

    override fun attached(owner: MemorySegment) {
        this.owner = owner
    }

    override fun ready() {
        if (!logs) return
        println("[Java] SpikeNode._ready")
        engine.setProcessPriority(owner, 7)
        println("[Java] SpikeNode children=${engine.getChildCount(owner)} priority=${engine.getProcessPriority(owner)}")
        if (System.getenv("KOGOT_SPIKE_BENCH") != null) benchmarkCalls()
    }

    private fun benchmarkCalls() {
        var checksum = 0L
        measure("get_child_count") { checksum += engine.getChildCount(owner) }
        measure("get_process_priority") { checksum += engine.getProcessPriority(owner) }
        measure("set_process_priority") { engine.setProcessPriority(owner, 7) }
        measure("node_new_destroy") { engine.destroy(engine.newObject("Node")) }
        println("[Java] checksum $checksum")
    }

    /** Prints the median cost of [call] over the rounds that run after the JIT has warmed up. */
    private inline fun measure(name: String, call: () -> Unit) {
        val rounds = DoubleArray(ROUNDS) {
            val start = System.nanoTime()
            repeat(CALLS_PER_ROUND) { call() }
            (System.nanoTime() - start).toDouble() / CALLS_PER_ROUND
        }
        val warm = rounds.copyOfRange(ROUNDS / 2, ROUNDS).apply { sort() }
        println("CALL $name ${warm[warm.size / 2]}")
    }

    override fun process(delta: Double) {
        frames++
        elapsed += delta
    }

    override fun freed() {
        if (logs) println("[Java] SpikeNode freed after $frames _process calls ($elapsed s)")
    }

    companion object {
        private const val ROUNDS = 11
        private const val CALLS_PER_ROUND = 1_000_000
        private val created = AtomicInteger()

        @JvmStatic
        fun definition(engine: EngineCalls) = ClassDBBridge.ClassDefinition("SpikeNode", "Node") { SpikeNode(engine) }
    }
}
