@file:OptIn(ExperimentalForeignApi::class, NativeRuntimeApi::class, ExperimentalStdlibApi::class)

import io.github.kingg22.godot.api.annotations.Godot
import io.github.kingg22.godot.api.builtin.Vector2
import io.github.kingg22.godot.api.builtin.Vector2i
import io.github.kingg22.godot.api.builtin.toGodotString
import io.github.kingg22.godot.api.core.Node
import io.github.kingg22.godot.api.core.SceneTree
import io.github.kingg22.godot.api.core.node.Node2D
import io.github.kingg22.godot.api.core.node.TextEdit
import io.github.kingg22.godot.api.core.node.Window
import io.github.kingg22.godot.api.core.refcounted.Texture2D
import io.github.kingg22.godot.api.singleton.Engine
import io.github.kingg22.godot.api.singleton.ResourceLoader
import io.github.kingg22.godot.binding.instantiate
import io.github.kingg22.godot.castTo
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.toKString
import platform.posix.getenv
import kotlin.native.runtime.GC
import kotlin.native.runtime.NativeRuntimeApi

private const val FRAME_COUNT = 1_000
private const val START_FRAME = 100
private const val SPRITE_COUNT = 20_000

/** `KOGOT_BENCH=1` makes the run unattended: one `KOGOT_BENCH {json}` stdout line, then the tree quits. */
private val benchMode = getenv("KOGOT_BENCH")?.toKString() == "1"

@Godot class SpriteBench(nativePtr: COpaquePointer) : Node2D(nativePtr) {
    private val frameTimes = DoubleArray(FRAME_COUNT) { 0.0 }
    private var currentFrame = 0
    private var frameIndex = 0
    private var windowSize: Vector2 = Vector2.ZERO
    private var gcEpochAtStart = 0L

    override fun _ready() {
        try {
            // Try to create Texture2D - but first let's test WITHOUT texture
            val icon: Texture2D = ResourceLoader.instance.load("res://icon.svg").castTo()
            // get root from the engine singleton
            val mainloop: SceneTree = Engine.instance.getMainLoop().castTo()
            // use mainloop to call the get_root from the scenetree class
            val root: Window = mainloop.root // return as object
            // use root as the object for the window class method to call get_size
            val vpwh: Vector2i = root.size // return as Vector2i

            windowSize = Vector2(from = vpwh)

            val halfSize: Vector2 = icon.getSize() / 2.0

            for (i in 0..<SPRITE_COUNT) {
                try {
                    // Prefer the top-level factory function, this is a fallback way!!
                    val sprite: Sprite = instantiate()
                    sprite.halfSize = halfSize
                    sprite.windowSize = windowSize
                    sprite.pos = windowSize / 2.0
                    sprite.position = sprite.pos
                    sprite.texture = icon
                    addChild(node = sprite)
                } catch (e: Throwable) {
                    println("[SpriteBench] === Sprite $i addChild failed ===")
                    e.printStackTrace()
                    throw e
                }
            }
        } catch (e: Throwable) {
            println("[SpriteBench] === _ready failed ===")
            e.printStackTrace()
        }
    }

    override fun _process(delta: Double) {
        try {
            currentFrame += 1

            if (currentFrame >= START_FRAME) {
                if (benchMode && frameIndex == 0) gcEpochAtStart = GC.lastGCInfo?.epoch ?: 0L
                if (benchMode && frameIndex == FRAME_COUNT) reportBenchAndQuit()
                if (!benchMode && frameIndex == FRAME_COUNT) {
                    for (child: Node in getChildren()) {
                        child.queueFree()
                    }

                    val outText = StringBuilder(FRAME_COUNT * 12)
                    for (t in frameTimes) {
                        outText.append("(").append(t).appendLine(")")
                    }
                    val edit = TextEdit()
                    edit.text = outText.toString().toGodotString()
                    edit.size = windowSize
                    addChild(node = edit)
                } else if (frameIndex < FRAME_COUNT) {
                    frameTimes[frameIndex] = delta
                }

                frameIndex += 1
            }
        } catch (e: Throwable) {
            println("[SpriteBench] === _process failed ===")
            e.printStackTrace()
        }
    }

    private fun reportBenchAndQuit() {
        val ms = DoubleArray(FRAME_COUNT) { frameTimes[it] * 1000.0 }
        val sorted = ms.sortedArray()
        fun percentile(p: Int) = sorted[(p * sorted.lastIndex + 50) / 100]
        println(
            "KOGOT_BENCH {\"mean_ms\":${ms.average()},\"p50_ms\":${percentile(50)},\"p95_ms\":${percentile(95)}," +
                "\"p99_ms\":${percentile(99)},\"gcs\":${(GC.lastGCInfo?.epoch ?: 0L) - gcEpochAtStart}}",
        )
        val tree: SceneTree = Engine.instance.getMainLoop().castTo()
        tree.quit()
    }
}
