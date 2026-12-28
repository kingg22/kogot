// Shared stand-in for the generated Godot API (see GodotNative.kt): the real engine class hierarchy.
package io.github.kingg22.godot.api.core

import io.github.kingg22.godot.api.GodotNative
import io.github.kingg22.godot.api.internal.GodotClass

@GodotClass("Object")
open class GodotObject : GodotNative
@GodotClass("Node")
open class Node : GodotObject()
@GodotClass("CanvasItem")
open class CanvasItem : Node()
@GodotClass("Node2D")
open class Node2D : CanvasItem()
@GodotClass("Sprite2D")
open class Sprite2D : Node2D()
@GodotClass("RefCounted")
open class RefCounted : GodotObject()
@GodotClass("Resource")
open class Resource : RefCounted()
