# Cost of the engine creating and freeing an extension object, or its memory when many stay alive:
#   godot --headless --path <project> --script res://bench_instantiate.gd -- <ClassName> churn
#   godot --headless --path <project> --script res://bench_instantiate.gd -- <ClassName> hold <count>
# Compare against the plain "Node" class. For memory, read the peak RSS of the process.
extends SceneTree

const ROUNDS := 11
const OBJECTS_PER_ROUND := 100000


func _initialize() -> void:
	var args := OS.get_cmdline_user_args()
	if args[1] == "churn":
		_churn(args[0])
	else:
		_hold(args[0], int(args[2]))
	quit()


func _churn(type: String) -> void:
	var rounds: Array[float] = []
	for round_index in ROUNDS:
		var start := Time.get_ticks_usec()
		for i in OBJECTS_PER_ROUND:
			var object: Object = ClassDB.instantiate(type)
			object.free()
		rounds.append(float(Time.get_ticks_usec() - start) * 1000.0 / OBJECTS_PER_ROUND)
	var warm := rounds.slice(int(ROUNDS / 2.0))
	warm.sort()
	print("RESULT ", warm[int(warm.size() / 2.0)])


func _hold(type: String, count: int) -> void:
	var objects: Array[Object] = []
	for i in count:
		objects.append(ClassDB.instantiate(type))
	print("RESULT ", objects.size())
	for object in objects:
		object.free()
