// Port to kogot of the Bunnymark harness in utopia-rise/godot-kotlin-jvm (MIT, see mi-juego-prueba/bunnymark/LICENSE).
// Same data holders, random number generators and call sequence as the GDScript and Kotlin/JVM versions.
// Method names are snake_case because Benchmarker.gd calls them by name. They return a Boolean nobody reads
// only because the KSP processor rejects @ExportMethod functions returning Unit.
@file:OptIn(ExperimentalForeignApi::class, ExperimentalGodotKotlin::class)
@file:Suppress("FunctionName")

import io.github.kingg22.godot.api.ExperimentalGodotKotlin
import io.github.kingg22.godot.api.annotations.ExportMethod
import io.github.kingg22.godot.api.annotations.Godot
import io.github.kingg22.godot.api.builtin.Vector2
import io.github.kingg22.godot.api.builtin.toGodotString
import io.github.kingg22.godot.api.builtin.toStringName
import io.github.kingg22.godot.api.core.node.Label
import io.github.kingg22.godot.api.core.node.Node2D
import io.github.kingg22.godot.api.core.node.Sprite2D
import io.github.kingg22.godot.api.core.refcounted.RandomNumberGenerator
import io.github.kingg22.godot.api.core.refcounted.Texture2D
import io.github.kingg22.godot.api.singleton.ResourceLoader
import io.github.kingg22.godot.binding.instantiate
import io.github.kingg22.godot.castTo
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private const val GRAVITY = 500.0
private const val SPAWN_SEED = 20260921uL
private const val BOUNCE_SEED = 20260922uL

private fun loadBunnyTexture(): Texture2D =
    ResourceLoader.instance.load("res://bunnymark/images/godot_bunny.png".toGodotString()).castTo()

private fun RandomNumberGenerator.launchSpeed(): Vector2 {
    val angle = randfRange((PI * 0.25).toFloat(), (PI * 0.75).toFloat()).toDouble()
    val speed = randfRange(50f, 250f).toDouble()
    return Vector2(cos(angle) * speed, sin(angle) * speed)
}

/** Position and speed of one bunny. Reused between frames, so stepping it does not allocate on the Kotlin heap. */
private open class Motion(var position: Vector2, var speed: Vector2)

/** Advances a bunny [delta] seconds of falling and bouncing. */
private fun Motion.step(screen: Vector2, delta: Double, bounce: RandomNumberGenerator) {
    var pos = Vector2(position.x + speed.x * delta, position.y + speed.y * delta)
    var speed = Vector2(speed.x.toDouble(), speed.y + GRAVITY * delta)

    if (pos.x > screen.x) {
        speed = speed.copy(x = -speed.x)
        pos = pos.copy(x = screen.x)
    }
    if (pos.x < 0) {
        speed = speed.copy(x = -speed.x)
        pos = pos.copy(x = 0f)
    }
    if (pos.y > screen.y) {
        pos = pos.copy(y = screen.y)
        speed = if (bounce.randf() > 0.5f) {
            speed.copy(y = -(bounce.randi() % 1100u + 50u).toFloat())
        } else {
            speed.copy(y = speed.y * -0.85f)
        }
    }
    if (pos.y < 0) {
        speed = speed.copy(y = 0f)
        pos = pos.copy(y = 0f)
    }
    position = pos
    this.speed = speed
}

@Godot class BunnymarkComputationKogot(nativePtr: COpaquePointer) : Node2D(nativePtr) {
    private class Bunny(
        var position: Vector2,
        val center: Vector2,
        var phase: Double,
        val frequency: Double,
        val radius: Vector2,
    )

    private val bunnies = mutableListOf<Bunny>()
    private val bunnyTexture = loadBunnyTexture()
    private val spawnRandom = RandomNumberGenerator()
    private var screenSize = Vector2.ZERO

    override fun _ready() {
        spawnRandom.seed = SPAWN_SEED
    }

    override fun _draw() {
        for (bunny in bunnies) drawTexture(bunnyTexture, bunny.position)
    }

    override fun _process(delta: Double) {
        screenSize = getViewportRect().size
        for (bunny in bunnies) {
            bunny.phase += bunny.frequency * delta
            val phase = bunny.phase

            val offsetX = sin(phase) * bunny.radius.x
            val offsetY = cos(phase * 1.7) * bunny.radius.y
            val distance = sqrt(offsetX * offsetX + offsetY * offsetY)
            val angle = fastAtan2(offsetY, offsetX) + sin(phase * 0.5) * 0.75

            bunny.position = Vector2(bunny.center.x + cos(angle) * distance, bunny.center.y + sin(angle) * distance)
        }
        queueRedraw()
    }

    @ExportMethod
    fun add_bunny(): Boolean {
        bunnies.add(
            Bunny(
                Vector2.ZERO,
                Vector2(spawnRandom.randf().toDouble() * screenSize.x, spawnRandom.randf().toDouble() * screenSize.y),
                spawnRandom.randf().toDouble() * 6.283185307179586,
                spawnRandom.randf().toDouble() * 2.0 + 0.5,
                Vector2(
                    spawnRandom.randf().toDouble() * screenSize.x / 8,
                    spawnRandom.randf().toDouble() * screenSize.y / 8,
                ),
            ),
        )
        return true
    }

    @ExportMethod
    fun remove_bunny(): Boolean {
        bunnies.removeLastOrNull()
        return true
    }

    @ExportMethod
    fun finish(): Boolean = emitSignal("benchmark_finished".toStringName(), bunnies.size).let { true }

    private fun atanUnit(z: Double): Double {
        val z2 = z * z
        return z * (0.9998660 + z2 * (-0.3302995 + z2 * (0.1801410 + z2 * (-0.0851330 + z2 * 0.0208351))))
    }

    private fun fastAtan2(y: Double, x: Double): Double {
        val ax = abs(x)
        val ay = abs(y)
        var a = if (ax >= ay) atanUnit(if (ax == 0.0) 0.0 else ay / ax) else PI * 0.5 - atanUnit(ax / ay)
        if (x < 0.0) a = PI - a
        return if (y < 0.0) -a else a
    }
}

@Godot class BunnymarkDrawTextureKogot(nativePtr: COpaquePointer) : Node2D(nativePtr) {
    private class Bunny(position: Vector2, speed: Vector2) : Motion(position, speed)

    private val bunnies = mutableListOf<Bunny>()
    private val bunnyTexture = loadBunnyTexture()
    private val spawnRandom = RandomNumberGenerator()
    private val bounceRandom = RandomNumberGenerator()
    private var screenSize = Vector2.ZERO

    override fun _ready() {
        spawnRandom.seed = SPAWN_SEED
        bounceRandom.seed = BOUNCE_SEED
    }

    override fun _draw() {
        for (bunny in bunnies) drawTexture(bunnyTexture, bunny.position)
    }

    override fun _process(delta: Double) {
        screenSize = getViewportRect().size
        for (bunny in bunnies) bunny.step(screenSize, delta, bounceRandom)
        queueRedraw()
    }

    @ExportMethod
    fun add_bunny(): Boolean {
        bunnies.add(Bunny(Vector2(screenSize.x / 2, screenSize.y / 2), spawnRandom.launchSpeed()))
        return true
    }

    @ExportMethod
    fun remove_bunny(): Boolean {
        bunnies.removeLastOrNull()
        return true
    }

    @ExportMethod
    fun finish(): Boolean = emitSignal("benchmark_finished".toStringName(), bunnies.size).let { true }
}

@Godot class BunnymarkSceneTreeKogot(nativePtr: COpaquePointer) : Node2D(nativePtr) {
    private val bunnySpeeds = mutableListOf<Vector2>()
    private val label = Label()
    private val bunnies = Node2D()
    private val bunnyTexture = loadBunnyTexture()
    private val spawnRandom = RandomNumberGenerator()
    private val bounceRandom = RandomNumberGenerator()
    private var screenSize = Vector2.ZERO
    private val motion = Motion(Vector2.ZERO, Vector2.ZERO)

    override fun _ready() {
        spawnRandom.seed = SPAWN_SEED
        bounceRandom.seed = BOUNCE_SEED
        addChild(node = bunnies)
        label.setPosition(Vector2(0f, 20f))
        addChild(node = label)
    }

    override fun _process(delta: Double) {
        screenSize = getViewportRect().size
        label.text = "Bunnies: ${bunnies.getChildCount()}".toGodotString()

        val children = bunnies.getChildren()
        for (i in 0 until children.size().toInt()) {
            val bunny: Sprite2D = children[i].castTo()
            motion.position = bunny.position
            motion.speed = bunnySpeeds[i]
            motion.step(screenSize, delta, bounceRandom)
            bunny.position = motion.position
            bunnySpeeds[i] = motion.speed
        }
    }

    @ExportMethod
    fun add_bunny(): Boolean {
        val bunny = Sprite2D()
        bunny.texture = bunnyTexture
        bunnies.addChild(node = bunny)
        bunny.position = Vector2(screenSize.x / 2, screenSize.y / 2)
        bunnySpeeds.add(spawnRandom.launchSpeed())
        return true
    }

    @ExportMethod
    fun remove_bunny(): Boolean {
        val childCount = bunnies.getChildCount()
        if (childCount == 0) return false
        val bunny = bunnies.getChild(childCount - 1)
        bunnies.removeChild(bunny)
        bunny.queueFree()
        bunnySpeeds.removeAt(childCount - 1)
        return true
    }

    @ExportMethod
    fun finish(): Boolean = emitSignal("benchmark_finished".toStringName(), bunnySpeeds.size).let { true }
}

@Godot class BunnyKogot(nativePtr: COpaquePointer) : Sprite2D(nativePtr) {
    var speed = Vector2.ZERO
    private val bounceRandom = RandomNumberGenerator()
    private val motion = Motion(Vector2.ZERO, Vector2.ZERO)

    fun seedBounce(seed: ULong) {
        bounceRandom.seed = seed
    }

    override fun _process(delta: Double) {
        val screen = getViewportRect().size
        motion.position = position
        motion.speed = speed
        motion.step(screen, delta, bounceRandom)
        position = motion.position
        speed = motion.speed
    }
}

@Godot class BunnymarkScriptsKogot(nativePtr: COpaquePointer) : Node2D(nativePtr) {
    private val spawnRandom = RandomNumberGenerator()
    private var spawned = 0uL
    private val bunnyTexture = loadBunnyTexture()
    private val label = Label()
    private val bunnies = Node2D()
    private var screenSize = Vector2.ZERO

    override fun _ready() {
        spawnRandom.seed = SPAWN_SEED
        addChild(node = bunnies)
        label.setPosition(Vector2(0f, 20f))
        addChild(node = label)
    }

    override fun _process(delta: Double) {
        screenSize = getViewportRect().size
        label.text = "Bunnies ${bunnies.getChildCount()}".toGodotString()
    }

    @ExportMethod
    fun add_bunny(): Boolean {
        val bunny: BunnyKogot = instantiate()
        bunny.texture = bunnyTexture
        bunnies.addChild(node = bunny)
        bunny.position = Vector2(screenSize.x / 2, screenSize.y / 2)
        bunny.speed = spawnRandom.launchSpeed()
        bunny.seedBounce(BOUNCE_SEED + spawned)
        spawned++
        return true
    }

    @ExportMethod
    fun remove_bunny(): Boolean {
        val childCount = bunnies.getChildCount()
        if (childCount == 0) return false
        val bunny = bunnies.getChild(childCount - 1)
        bunnies.removeChild(bunny)
        bunny.queueFree()
        return true
    }

    @ExportMethod
    fun finish(): Boolean = emitSignal("benchmark_finished".toStringName(), bunnies.getChildCount()).let { true }
}

@Godot class BunnymarkSpritesKogot(nativePtr: COpaquePointer) : Node2D(nativePtr) {
    private class Bunny(val sprite: Sprite2D, speed: Vector2) : Motion(Vector2.ZERO, speed)

    private val bunnies = mutableListOf<Bunny>()
    private val bunnyTexture = loadBunnyTexture()
    private val spawnRandom = RandomNumberGenerator()
    private val bounceRandom = RandomNumberGenerator()
    private var screenSize = Vector2.ZERO

    override fun _ready() {
        spawnRandom.seed = SPAWN_SEED
        bounceRandom.seed = BOUNCE_SEED
    }

    override fun _process(delta: Double) {
        screenSize = getViewportRect().size
        for (bunny in bunnies) {
            bunny.position = bunny.sprite.position
            bunny.step(screenSize, delta, bounceRandom)
            bunny.sprite.position = bunny.position
        }
    }

    @ExportMethod
    fun add_bunny(): Boolean {
        val sprite = Sprite2D()
        sprite.texture = bunnyTexture
        addChild(node = sprite)
        sprite.position = Vector2(screenSize.x / 2, screenSize.y / 2)
        bunnies.add(Bunny(sprite, spawnRandom.launchSpeed()))
        return true
    }

    @ExportMethod
    fun remove_bunny(): Boolean {
        val bunny = bunnies.removeLastOrNull() ?: return false
        removeChild(bunny.sprite)
        bunny.sprite.queueFree()
        return true
    }

    @ExportMethod
    fun finish(): Boolean = emitSignal("benchmark_finished".toStringName(), bunnies.size).let { true }
}
