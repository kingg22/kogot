## Times each call BunnymarkSceneTree makes, in GDScript and (through SceneTreeProbeKogot) in kogot.
extends Node2D

const COUNT := 8000
const ROUNDS := 30

var sink := 0.0

class Target:
	func noop() -> bool:
		return true

func _ready() -> void:
	var kogot = ClassDB.instantiate("SceneTreeProbeKogot")
	add_child(kogot)
	kogot.run_probe(COUNT)

	var target := Target.new()
	_time("gdscript", "call noop() from GDScript", func():
		for i in COUNT:
			target.noop())
	_time("kogot", "call noop() from GDScript", func():
		for i in COUNT:
			kogot.noop())

	var parent := Node2D.new()
	add_child(parent)
	var label := Label.new()
	add_child(label)
	var own: Array[Sprite2D] = []
	for i in COUNT:
		var sprite := Sprite2D.new()
		parent.add_child(sprite)
		own.append(sprite)

	_time("gdscript", "get_viewport_rect().size", func():
		for i in COUNT:
			sink += get_viewport_rect().size.x)
	_time("gdscript", "get_child_count()", func():
		for i in COUNT:
			sink += parent.get_child_count())
	_time("gdscript", "label.text = String", func():
		for i in COUNT:
			label.text = "Bunnies: " + str(COUNT))
	_time("gdscript", "get_children() per child", func():
		sink += parent.get_children().size())
	var children := parent.get_children()
	_time("gdscript", "children[i]", func():
		for i in COUNT:
			sink += 0 if children[i] == null else 1)
	_time("gdscript", "cast to Sprite2D", func():
		for node in own:
			sink += 0 if (node as Sprite2D) == null else 1)
	_time("gdscript", "get_child(i)", func():
		for i in COUNT:
			sink += 0 if parent.get_child(i) == null else 1)
	_time("gdscript", "position get", func():
		for sprite in own:
			sink += sprite.position.x)
	_time("gdscript", "position set", func():
		for sprite in own:
			sprite.position = Vector2(1, 2))
	_time("gdscript", "LOOP get_children + [i] + cast", func():
		var all := parent.get_children()
		for i in range(0, all.size()):
			_move(all[i] as Sprite2D))
	_time("gdscript", "LOOP get_child(i) + cast", func():
		for i in parent.get_child_count():
			_move(parent.get_child(i) as Sprite2D))
	_time("gdscript", "LOOP own list", func():
		for sprite in own:
			_move(sprite))
	get_tree().quit()

func _move(sprite: Sprite2D) -> void:
	var pos := sprite.position
	sprite.position = Vector2(pos.x + 1.0, pos.y + 1.0)

func _time(language: String, what: String, block: Callable) -> void:
	block.call()
	var start := Time.get_ticks_usec()
	for r in ROUNDS:
		block.call()
	var nanos := (Time.get_ticks_usec() - start) * 1000.0 / (ROUNDS * COUNT)
	print("PROBE\t%s\t%s\t%f\t0" % [language, what, nanos])
