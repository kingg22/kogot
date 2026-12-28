package io.github.kingg22.godot.test.construction

import io.github.kingg22.godot.api.annotations.ExportMethod
import io.github.kingg22.godot.api.annotations.Godot
import io.github.kingg22.godot.api.core.Node

/** Alone in its file, so it can be attached to a node as a `.kt` script (issue #269). */
@Godot
class ScriptProbe : Node() {
    /** Read through the engine while the instance is being constructed: the pointer is already there. */
    private val idAtConstruction = getInstanceId()

    @ExportMethod
    fun ownerIdAtConstruction(): Long = idAtConstruction.toLong()
}
