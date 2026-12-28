package io.github.kingg22.godot

import io.github.kingg22.godot.api.core.refcounted.Resource
import io.github.kingg22.godot.api.singleton.ResourceLoader
import io.github.kingg22.godot.api.utils.GD

/**
 * Loads the resource at [path] via [ResourceLoader] and safely casts it to [T].
 *
 * [typeHint] defaults to [T]'s simple name, following the same Kotlin-class-name-as-Godot-class-name
 * convention already used by [castTo].
 *
 * Ownership (issue #114): the [Resource] that [ResourceLoader.load] returns owns the engine reference
 * that call transferred and gives it back when collected, and the cast wrapper takes and gives back its
 * own — so loading the same path repeatedly, or failing the cast, leaks nothing; the references are
 * returned as the garbage collector gets to the wrappers.
 *
 * @throws ClassCastException if the resource at [path] is not actually a [T].
 * @see ResourceLoader.load
 */
public inline fun <reified T : Resource> GD.load(
    path: String,
    typeHint: String = T::class.simpleName!!,
    cacheMode: ResourceLoader.CacheMode = ResourceLoader.CacheMode.REUSE,
): T = ResourceLoader.instance.load(path, typeHint, cacheMode).castTo<T>()

/**
 * Like [load], but returns `null` instead of throwing when the resource at [path] is not a [T].
 */
public inline fun <reified T : Resource> GD.loadOrNull(
    path: String,
    typeHint: String = T::class.simpleName!!,
    cacheMode: ResourceLoader.CacheMode = ResourceLoader.CacheMode.REUSE,
): T? = ResourceLoader.instance.load(path, typeHint, cacheMode).castToOrNull<T>()
