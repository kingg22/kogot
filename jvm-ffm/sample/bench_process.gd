# Cost of the engine calling a `_process` implemented by an extension class:
#   godot --headless --path <project> --script res://bench_process.gd -- <ClassName> <nodes>
# Compare against the plain "Node" class, which has no `_process`: the difference is the callback.
extends SceneTree

const WARMUP_FRAMES := 300
const MEASURED_FRAMES := 1000

var _frames := 0
var _start := 0


func _initialize() -> void:
	# Headless sleeps 6.9 ms between frames by default, which would hide the callbacks.
	OS.low_processor_usage_mode = false
	OS.low_processor_usage_mode_sleep_usec = 0
	var args := OS.get_cmdline_user_args()
	for i in int(args[1]):
		root.add_child(ClassDB.instantiate(args[0]))


func _process(_delta: float) -> bool:
	_frames += 1
	if _frames == WARMUP_FRAMES:
		_start = Time.get_ticks_usec()
	elif _frames == WARMUP_FRAMES + MEASURED_FRAMES:
		print("RESULT ", float(Time.get_ticks_usec() - _start) / MEASURED_FRAMES)
		return true
	return false
