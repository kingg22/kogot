package io.github.kingg22.godot.internal.bridge

import io.github.kingg22.godot.internal.ffm.GDExtensionCallErrorType
import io.github.kingg22.godot.internal.ffm.GDExtensionClassCallVirtual
import io.github.kingg22.godot.internal.ffm.GDExtensionClassCreateInstance2
import io.github.kingg22.godot.internal.ffm.GDExtensionClassFreeInstance
import io.github.kingg22.godot.internal.ffm.GDExtensionClassGetVirtual2
import io.github.kingg22.godot.internal.ffm.GDExtensionClassMethodCall
import io.github.kingg22.godot.internal.ffm.GDExtensionClassToString
import io.github.kingg22.godot.internal.wrapper.GDExtensionCallError
import io.github.kingg22.godot.internal.wrapper.GDExtensionClassCreationInfo5
import io.github.kingg22.godot.internal.wrapper.GDExtensionClassMethodInfo
import java.lang.foreign.Arena
import java.lang.foreign.MemorySegment
import java.lang.foreign.ValueLayout
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import java.util.function.Supplier

/** High-level ClassDB registration and instance dispatch.  */
class ClassDBBridge internal constructor(
    private val ffi: GodotFFI,
    private val stringNames: StringNameCache,
    private val arena: Arena,
) : AutoCloseable {
    private val classIdGenerator = AtomicLong(1)
    private val methodIdGenerator = AtomicLong(1)
    private val classes: MutableMap<Long, ClassEntry<Any>> = ConcurrentHashMap()
    private val methods: MutableMap<Long, MethodHandler> = ConcurrentHashMap()

    // The "instance pointer" Godot hands back is a slot of this table: nothing native to allocate or free per object.
    private val instances = InstanceTable()
    private val registeredNames = ArrayDeque<MemorySegment>()

    private val methodCallStub: MemorySegment
    private val createInstanceStub: MemorySegment
    private val freeInstanceStub: MemorySegment
    private val instanceToString: MemorySegment

    val engine = EngineCalls(ffi, stringNames)
    private val getVirtualStub: MemorySegment
    private val readyStub: MemorySegment
    private val processStub: MemorySegment
    private val readyName = stringNames.idOf(stringNames.get("_ready"))
    private val processName = stringNames.idOf(stringNames.get("_process"))

    private val onMethodCall = GDExtensionClassMethodCall.Function {
            methodUserdata: MemorySegment,
            instancePtr: MemorySegment,
            args: MemorySegment,
            argCount: Long,
            returnValue: MemorySegment,
            error: MemorySegment,
        ->
        val methodId = methodUserdata.reinterpret(ValueLayout.JAVA_LONG.byteSize())
            .get(ValueLayout.JAVA_LONG, 0)
        val handler = methods[methodId]

        val instance = instances[instancePtr.address()]
        if (handler == null || instance == null) {
            GDExtensionCallError(error, GDExtensionCallErrorType.GDEXTENSION_CALL_OK, 0, 0)
            ffi.variantNewNil(returnValue)
            return@Function
        }

        try {
            handler.invoke(instance, args, argCount, returnValue, error, ffi)
        } catch (t: Throwable) {
            t.printStackTrace()
            GDExtensionCallError(error, GDExtensionCallErrorType.GDEXTENSION_CALL_ERROR_INVALID_METHOD, 0, 0)
        }
    }

    // An exception that escapes an upcall kills the whole process, so every callback catches Throwable.
    private val onCreateInstance = GDExtensionClassCreateInstance2.Function {
            classUserdata: MemorySegment,
            notifyPostInitialize: Byte,
        ->
        createInstance(classUserdata, notifyPostInitialize != 0.toByte())
    }

    /** Builds the engine object and binds a new Java instance to it, or leaves nothing behind and returns NULL. */
    private fun createInstance(classUserdata: MemorySegment, notifyPostInitialize: Boolean): MemorySegment {
        var objectPtr = MemorySegment.NULL
        var instanceId = 0L
        var bound = false
        try {
            val classId =
                classUserdata.reinterpret(ValueLayout.JAVA_LONG.byteSize()).get(ValueLayout.JAVA_LONG, 0)
            val entry = classes[classId] ?: return MemorySegment.NULL
            val instance = requireNotNull(entry.definition.factory.get()) { "Instance factory returned null" }

            objectPtr = ffi.classdbConstructObject2(entry.parentName)
            if (objectPtr == MemorySegment.NULL) return MemorySegment.NULL

            instanceId = instances.add(instance)
            ffi.objectSetInstance(objectPtr, entry.className, MemorySegment.ofAddress(instanceId))
            bound = true
            (instance as? NodeVirtuals)?.attached(objectPtr)
            if (notifyPostInitialize) engine.notification(objectPtr, NOTIFICATION_POSTINITIALIZE)
            return objectPtr
        } catch (t: Throwable) {
            t.printStackTrace()
            // Destroying a bound object also frees its slot, through free_instance.
            if (!bound && instanceId != 0L) checkNotNull(instances.remove(instanceId))
            if (objectPtr != MemorySegment.NULL) engine.destroy(objectPtr)
            return MemorySegment.NULL
        }
    }

    private val onFreeInstance = GDExtensionClassFreeInstance.Function {
            _: MemorySegment,
            instancePtr: MemorySegment,
        ->
        try {
            (instances.remove(instancePtr.address()) as? NodeVirtuals)?.freed()
        } catch (t: Throwable) {
            t.printStackTrace()
        }
    }

    private val onGetVirtual = GDExtensionClassGetVirtual2.Function {
            _: MemorySegment,
            name: MemorySegment,
            _: Int,
        ->
        when (stringNames.idOf(name)) {
            readyName -> readyStub
            processName -> processStub
            else -> MemorySegment.NULL
        }
    }

    private val onReady = GDExtensionClassCallVirtual.Function {
            instancePtr: MemorySegment,
            _: MemorySegment,
            _: MemorySegment,
        ->
        try {
            (instances[instancePtr.address()] as? NodeVirtuals)?.ready()
        } catch (t: Throwable) {
            t.printStackTrace()
        }
    }

    private val onProcess = GDExtensionClassCallVirtual.Function {
            instancePtr: MemorySegment,
            args: MemorySegment,
            _: MemorySegment,
        ->
        try {
            // args is `const void* const*`; the only argument of _process is a `double`.
            val delta = args.reinterpret(ValueLayout.ADDRESS.byteSize())
                .get(ValueLayout.ADDRESS, 0)
                .reinterpret(ValueLayout.JAVA_DOUBLE.byteSize())
                .get(ValueLayout.JAVA_DOUBLE, 0)
            (instances[instancePtr.address()] as? NodeVirtuals)?.process(delta)
        } catch (t: Throwable) {
            t.printStackTrace()
        }
    }

    private val onToString = GDExtensionClassToString.Function {
            instance: MemorySegment?,
            _: MemorySegment?,
            out: MemorySegment?,
        ->
        val target = instances[instance!!.address()]
        if (target == null) {
            System.err.println("Not found instance with address: '${instance.address()}' for toString")
            return@Function
        }
        try {
            val message = target.toString()
            ffi.stringNameNewWithUtf8Chars(out!!, arena.allocateFrom(message))
        } catch (t: Throwable) {
            t.printStackTrace()
        }
    }

    init {
        this.methodCallStub = GDExtensionClassMethodCall.allocate(this.onMethodCall, arena)
        this.createInstanceStub = GDExtensionClassCreateInstance2.allocate(this.onCreateInstance, arena)
        this.freeInstanceStub = GDExtensionClassFreeInstance.allocate(this.onFreeInstance, arena)
        this.instanceToString = GDExtensionClassToString.allocate(this.onToString, arena)
        this.getVirtualStub = GDExtensionClassGetVirtual2.allocate(this.onGetVirtual, arena)
        this.readyStub = GDExtensionClassCallVirtual.allocate(this.onReady, arena)
        this.processStub = GDExtensionClassCallVirtual.allocate(this.onProcess, arena)
    }

    /** Unregisters the classes, newest first: the engine must forget the upcall stubs before their arena closes. */
    override fun close() {
        while (registeredNames.isNotEmpty()) ffi.classdbUnregisterExtensionClass(registeredNames.removeLast())
        instances.clear()
        classes.clear()
        methods.clear()
    }

    fun <T : Any> registerClass(definition: ClassDefinition<T>) {
        println("Registering class named : '${definition.className}' with parent: ${definition.parentClassName}")
        val classId = classIdGenerator.getAndIncrement()
        val classUserdata: MemorySegment = arena.allocate(ValueLayout.JAVA_LONG)
        classUserdata.set(ValueLayout.JAVA_LONG, 0, classId)

        val className = stringNames.get(definition.className)
        val parentName = stringNames.get(definition.parentClassName)

        val creationInfo = GDExtensionClassCreationInfo5(
            isVirtual = false,
            isAbstract = false,
            isExposed = true,
            isRuntime = true,
            createInstanceFunc = createInstanceStub,
            freeInstanceFunc = freeInstanceStub,
            classUserdata = classUserdata,
            getVirtualFunc = getVirtualStub,
        )

        classes[classId] = ClassEntry(definition, className, parentName, classUserdata)
        ffi.classdbRegisterExtensionClass5(className, parentName, creationInfo)
        registeredNames.addLast(className)
    }

    fun registerMethod(className: String, methodName: String, handler: MethodHandler) {
        val methodId = methodIdGenerator.getAndIncrement()
        val methodUserdata = arena.allocate(ValueLayout.JAVA_LONG)
        methodUserdata.set(ValueLayout.JAVA_LONG, 0, methodId)
        methods[methodId] = handler

        val methodInfo = GDExtensionClassMethodInfo(
            name = stringNames.get(methodName),
            callFunc = methodCallStub,
            methodFlags = 0,
            hasReturnValue = false,
            returnValueMetadata = 0,
            argumentCount = 0,
            defaultArgumentCount = 0,
            methodUserdata = methodUserdata,
        )

        ffi.classdbRegisterExtensionClassMethod(stringNames.get(className), methodInfo)
    }

    private companion object {
        const val NOTIFICATION_POSTINITIALIZE = 0
    }

    /** Dispatches a ClassDB method call into Java.  */
    interface MethodHandler {
        fun <T> invoke(
            instance: T,
            args: MemorySegment,
            argCount: Long,
            returnValue: MemorySegment,
            error: MemorySegment,
            ffi: GodotFFI,
        )
    }

    /** Defines the ClassDB entry and the factory for creating Java instances.  */
    @JvmRecord
    data class ClassDefinition<out T>(val className: String, val parentClassName: String, val factory: Supplier<out T>)

    @JvmRecord
    private data class ClassEntry<out T>(
        val definition: ClassDefinition<T>,
        val className: MemorySegment,
        val parentName: MemorySegment,
        val classUserdata: MemorySegment,
    )
}
