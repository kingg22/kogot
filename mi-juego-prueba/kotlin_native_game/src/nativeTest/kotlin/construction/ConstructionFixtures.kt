package io.github.kingg22.godot.test.construction

import io.github.kingg22.godot.api.annotations.Godot
import io.github.kingg22.godot.api.core.Node
import io.github.kingg22.godot.api.core.node.Label
import io.github.kingg22.godot.api.core.refcounted.Image
import io.github.kingg22.godot.api.core.refcounted.Resource
import io.github.kingg22.godot.binding.instantiate

@Godot
open class ConstructionChild : Node() {
    val idAtConstruction = getInstanceId()
}

@Godot
class ConstructionGrandChild : ConstructionChild()

@Godot
class ConstructionResource : Resource()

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

/** A `Control` builds its theme cache on `NOTIFICATION_POSTINITIALIZE`, which shows whether the engine got it. */
@Godot
class ConstructionLabel : Label()
