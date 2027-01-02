package io.github.kingg22.godot.test.lifecycle

import io.github.kingg22.godot.api.annotations.Godot
import io.github.kingg22.godot.api.core.Node
import io.github.kingg22.godot.api.core.refcounted.Resource

/** How many Kotlin instances of the classes below were built: one Godot object must never have two. */
object LifecycleCounters {
    var nodes = 0
    var resources = 0
}

@Godot
class CountedNode : Node() {
    init {
        LifecycleCounters.nodes++
    }
}

@Godot
class CountedResource : Resource() {
    init {
        LifecycleCounters.resources++
    }
}
