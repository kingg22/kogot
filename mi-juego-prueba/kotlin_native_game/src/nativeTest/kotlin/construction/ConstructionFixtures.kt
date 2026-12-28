package io.github.kingg22.godot.test.construction

import io.github.kingg22.godot.api.annotations.Godot
import io.github.kingg22.godot.api.core.Node
import io.github.kingg22.godot.api.core.refcounted.Image
import io.github.kingg22.godot.binding.instantiate

@Godot
class ConstructionChild : Node() {
    val idAtConstruction = getInstanceId()
}

/** Constructs other Godot objects from its own initializers, before and after the engine hands out its pointer. */
@Godot
class ConstructionParent : Node() {
    val idBefore = getInstanceId()
    val engineObject = Image()
    val userObject = instantiate<ConstructionChild>()
    val idAfter = getInstanceId()
}

/** An open engine class subclass that is not registered with `@Godot`. */
class UnregisteredNode : Node()
