extends Sprite2D
# Same movement as mi-juego-prueba/.../Sprite.kt.

var angle: float = randf_range(0.0, PI * 2.0)
var speed: float = randf_range(100.0, 600.0)
var pos := Vector2.ZERO
var window_size := Vector2.ZERO
var half_size := Vector2.ZERO


func _process(delta: float) -> void:
	pos += Vector2(cos(angle), sin(angle)) * speed * delta
	position = pos
	if pos.x < half_size.x or pos.x > window_size.x - half_size.x:
		angle = PI - angle
	if pos.y < half_size.y or pos.y > window_size.y - half_size.y:
		angle = -angle
