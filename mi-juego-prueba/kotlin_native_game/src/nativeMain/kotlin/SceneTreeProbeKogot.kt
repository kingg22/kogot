// Times each binding call BunnymarkSceneTree makes, one operation at a time, against mi-juego-prueba/bunnymark/probe.gd.
@file:OptIn(
    InternalBinding::class,
    ExperimentalForeignApi::class,
    NativeRuntimeApi::class,
    ExperimentalStdlibApi::class,
)

import io.github.kingg22.godot.api.annotations.ExportMethod
import io.github.kingg22.godot.api.annotations.Godot
import io.github.kingg22.godot.api.builtin.Vector2
import io.github.kingg22.godot.api.builtin.toGodotString
import io.github.kingg22.godot.api.core.Node
import io.github.kingg22.godot.api.core.node.Label
import io.github.kingg22.godot.api.core.node.Node2D
import io.github.kingg22.godot.api.core.node.Sprite2D
import io.github.kingg22.godot.internal.binding.InternalBinding
import kotlinx.cinterop.ExperimentalForeignApi
import kotlin.native.runtime.GC
import kotlin.native.runtime.NativeRuntimeApi
import kotlin.time.TimeSource

private const val ROUNDS = 30

@Godot class SceneTreeProbeKogot : Node2D() {
    private var sink = 0.0

    /** Does nothing: called from GDScript to time the exported method trampoline. */
    @ExportMethod
    fun noop() = Unit

    @ExportMethod
    @Suppress("ktlint:standard:function-naming")
    fun run_probe(count: Int) {
        val parent = Node2D()
        addChild(node = parent)
        val label = Label()
        addChild(node = label)
        val own = List(count) { Sprite2D().also { parent.addChild(node = it) } }
        val nodes: List<Node> = own

        time("get_viewport_rect().size", count) { for (i in 0 until count) sink += getViewportRect().size.x }
        time("get_child_count()", count) { for (i in 0 until count) sink += parent.getChildCount() }
        time("label.text = String", count) {
            for (i in 0 until count) label.text = "Bunnies: $count".toGodotString()
        }
        time("get_children() per child", count) { sink += parent.getChildren().size() }
        val children = parent.getChildren()
        time(
            "children[i]",
            count,
        ) { for (i in 0 until count) sink += if (children[i].rawPtr.rawValue.toLong() == 0L) 1 else 0 }
        time("cast to Sprite2D", count) { for (node in nodes) sink += (node as Sprite2D).let { 1 } }
        time(
            "get_child(i)",
            count,
        ) {
            for (i in 0 until count) {
                sink +=
                    if (parent
                            .getChild(i)
                            .rawPtr.rawValue
                            .toLong() == 0L
                    ) {
                        1
                    } else {
                        0
                    }
            }
        }
        time("position get", count) { for (sprite in own) sink += sprite.position.x }
        val target = Vector2(1f, 2f)
        time("position set", count) { for (sprite in own) sprite.position = target }

        time("LOOP get_children + [i] as", count) {
            val all = parent.getChildren()
            for (i in 0 until all.size().toInt()) move(all[i] as Sprite2D)
        }
        time("LOOP get_child(i) as", count) {
            for (i in 0 until parent.getChildCount()) move(parent.getChild(i) as Sprite2D)
        }
        time("LOOP own list", count) { for (sprite in own) move(sprite) }

        parent.queueFree()
        label.queueFree()
        check(sink != -1.0)
    }

    private fun move(sprite: Sprite2D) {
        val pos = sprite.position
        sprite.position = Vector2(pos.x + 1f, pos.y + 1f)
    }

    /** Prints the mean nanoseconds per element of [block], which handles [count] elements, and the collections it caused. */
    private inline fun time(name: String, count: Int, block: () -> Unit) {
        block()
        val before = GC.lastGCInfo?.epoch ?: 0L
        val start = TimeSource.Monotonic.markNow()
        repeat(ROUNDS) { block() }
        val nanos = start.elapsedNow().inWholeNanoseconds.toDouble() / (ROUNDS.toLong() * count)
        println("PROBE\tkogot\t$name\t$nanos\t${(GC.lastGCInfo?.epoch ?: 0L) - before}")
    }
}
