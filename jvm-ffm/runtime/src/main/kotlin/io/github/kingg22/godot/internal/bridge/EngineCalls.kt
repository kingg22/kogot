package io.github.kingg22.godot.internal.bridge

import io.github.kingg22.godot.internal.ffm.GDExtensionInterfaceClassdbGetMethodBind
import io.github.kingg22.godot.internal.ffm.GDExtensionInterfaceObjectDestroy
import io.github.kingg22.godot.internal.ffm.GDExtensionInterfaceObjectMethodBindPtrcall
import java.lang.foreign.Arena
import java.lang.foreign.MemorySegment
import java.lang.foreign.ValueLayout.ADDRESS
import java.lang.foreign.ValueLayout.JAVA_BYTE
import java.lang.foreign.ValueLayout.JAVA_LONG

/**
 * The few engine methods the spike calls, written by hand the way a generator would emit them: a cached `MethodBind`
 * and a `ptrcall`. `ptrcall` passes every integer as 64 bits and every boolean as one byte.
 */
class EngineCalls internal constructor(private val ffi: GodotFFI, private val stringNames: StringNameCache) {
    private val getMethodBind = ffi.lookup("classdb_get_method_bind")
    private val ptrcall = ffi.lookup("object_method_bind_ptrcall")
    private val objectDestroy = ffi.lookup("object_destroy")

    private val notificationBind by lazy { methodBind("Object", "notification", 4023243586) }
    private val getChildCountBind by lazy { methodBind("Node", "get_child_count", 894402480) }
    private val setProcessPriorityBind by lazy { methodBind("Node", "set_process_priority", 1286410249) }
    private val getProcessPriorityBind by lazy { methodBind("Node", "get_process_priority", 3905245786) }

    // Argument and return slots, one set per thread. Reusing them is safe across re-entrant calls only because every
    // argument here is a value: the engine copies it before running the method.
    private val frames = ThreadLocal.withInitial(::Frame)

    private class Frame {
        private val arena = Arena.ofAuto()
        val first: MemorySegment = arena.allocate(JAVA_LONG)
        val second: MemorySegment = arena.allocate(JAVA_LONG)
        val result: MemorySegment = arena.allocate(JAVA_LONG)
        val arguments: MemorySegment = arena.allocate(ADDRESS, 2).apply {
            setAtIndex(ADDRESS, 0, first)
            setAtIndex(ADDRESS, 1, second)
        }
    }

    /** Creates an engine object of [className] that the caller owns and must [destroy]. */
    fun newObject(className: String): MemorySegment {
        val owner = ffi.classdbConstructObject2(stringNames.get(className))
        check(owner != MemorySegment.NULL) { "The engine refused to construct $className" }
        try {
            notification(owner, 0) // NOTIFICATION_POSTINITIALIZE
        } catch (t: Throwable) {
            destroy(owner)
            throw t
        }
        return owner
    }

    fun destroy(owner: MemorySegment) {
        GDExtensionInterfaceObjectDestroy.invoke(objectDestroy, owner)
    }

    fun notification(owner: MemorySegment, what: Int, reversed: Boolean = false) {
        val frame = frames.get()
        frame.first.set(JAVA_LONG, 0, what.toLong())
        frame.second.set(JAVA_BYTE, 0, if (reversed) 1 else 0)
        call(notificationBind, owner, frame.arguments, MemorySegment.NULL)
    }

    fun getChildCount(node: MemorySegment, includeInternal: Boolean = false): Int {
        val frame = frames.get()
        frame.first.set(JAVA_BYTE, 0, if (includeInternal) 1 else 0)
        call(getChildCountBind, node, frame.arguments, frame.result)
        return frame.result.get(JAVA_LONG, 0).toInt()
    }

    fun setProcessPriority(node: MemorySegment, priority: Int) {
        val frame = frames.get()
        frame.first.set(JAVA_LONG, 0, priority.toLong())
        call(setProcessPriorityBind, node, frame.arguments, MemorySegment.NULL)
    }

    fun getProcessPriority(node: MemorySegment): Int {
        val frame = frames.get()
        call(getProcessPriorityBind, node, frame.arguments, frame.result)
        return frame.result.get(JAVA_LONG, 0).toInt()
    }

    private fun call(bind: MemorySegment, owner: MemorySegment, arguments: MemorySegment, result: MemorySegment) {
        GDExtensionInterfaceObjectMethodBindPtrcall.invoke(ptrcall, bind, owner, arguments, result)
    }

    private fun methodBind(className: String, methodName: String, hash: Long): MemorySegment {
        val bind = GDExtensionInterfaceClassdbGetMethodBind.invoke(
            getMethodBind,
            stringNames.get(className),
            stringNames.get(methodName),
            hash,
        )
        check(bind != MemorySegment.NULL) { "No method bind for $className.$methodName with hash $hash" }
        return bind
    }
}
