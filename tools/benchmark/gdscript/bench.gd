extends Node2D
# Same protocol as SpriteBench.kt: 20,000 sprites, 100 warm-up frames, 1,000 measured frames, one KOGOT_BENCH line.
# KOGOT_BENCH_MODE: unset = full movement, "empty" = empty _process, "none" = plain Sprite2D without script.

const FRAME_COUNT := 1000
const START_FRAME := 100
const SPRITE_COUNT := 20000

var frame_times := PackedFloat64Array()
var current_frame := 0
var frame_index := 0
var wall_start_usec := 0


func _ready() -> void:
	frame_times.resize(FRAME_COUNT)
	var mode := OS.get_environment("KOGOT_BENCH_MODE")
	var script: GDScript = null
	if mode != "none":
		script = load("res://sprite_empty.gd" if mode == "empty" else "res://sprite.gd")
	var icon: Texture2D = load("res://icon.svg")
	var window_size := Vector2(get_tree().root.size)
	for i in SPRITE_COUNT:
		var sprite = Sprite2D.new()
		if script != null:
			sprite.set_script(script)
			sprite.half_size = icon.get_size() / 2.0
			sprite.window_size = window_size
			sprite.pos = window_size / 2.0
		sprite.position = window_size / 2.0
		sprite.texture = icon
		add_child(sprite)


func _process(delta: float) -> void:
	current_frame += 1
	if current_frame < START_FRAME:
		return
	if frame_index == 0:
		wall_start_usec = Time.get_ticks_usec()
	if frame_index == FRAME_COUNT:
		var ms := PackedFloat64Array()
		var total := 0.0
		for t in frame_times:
			ms.append(t * 1000.0)
			total += t * 1000.0
		ms.sort()
		print("KOGOT_BENCH ", JSON.stringify({
			"mean_ms": total / FRAME_COUNT, "p50_ms": ms[500], "p95_ms": ms[949], "p99_ms": ms[989], "gcs": 0, "wall_mean_ms": (Time.get_ticks_usec() - wall_start_usec) / 1000.0 / FRAME_COUNT,
		}))
		get_tree().quit()
	elif frame_index < FRAME_COUNT:
		frame_times[frame_index] = delta
	frame_index += 1
