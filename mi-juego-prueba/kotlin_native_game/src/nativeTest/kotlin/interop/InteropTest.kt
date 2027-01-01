@file:OptIn(ExperimentalGodotKotlin::class)

package io.github.kingg22.godot.test.interop

import io.github.kingg22.godot.api.ExperimentalGodotKotlin
import io.github.kingg22.godot.api.GodotError
import io.github.kingg22.godot.api.builtin.toGodotString
import io.github.kingg22.godot.api.builtin.toStringName
import io.github.kingg22.godot.api.core.Node
import io.github.kingg22.godot.api.core.SceneTree
import io.github.kingg22.godot.api.core.refcounted.GDScript
import io.github.kingg22.godot.api.singleton.Engine
import io.github.kingg22.godot.test.assertKnownBug
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Every value that crosses the Kotlin/GDScript boundary, checked from the GDScript side (ported from the former
 * `InteropCheck` scene). The GDScript source below is compiled at runtime and attached to a node in the live
 * SceneTree; each `t_*` function is one check and returns `""` when it passed, or the failure detail.
 *
 * Not ported (they need frames): the `await get_tree().process_frame` clean-up after the calls, and the check
 * "MultiplayerAPIExtension: the engine polls Kotlin every frame" (`pollCount() > 0` after one frame).
 */
class InteropTest {
    // region metadata (#246)

    @Test fun variantParameterIsRegisteredAsVariant() = gd("t_variant_param_metadata")

    @Test fun variantReturnAndPropertyAreRegisteredAsVariant() = gd("t_variant_return_metadata")

    @Test fun onlyObjectsHaveAClassName() = gd("t_class_name_metadata")

    @Test fun typedReceiverPassesAnyValueToAVariantParameter() = gd("t_typed_variant_call")

    // endregion

    // region statically typed calls: Godot takes the ptrcall path (#245)

    @Test fun typedPrimitives() = gd("t_typed_primitives")

    @Test fun typedEveryBuiltinTypeRoundTrips() = gd("t_typed_type_echo")

    @Test fun typedCollections() = gd("t_typed_collections")

    @Test fun typedObjects() = gd("t_typed_objects")

    @Test fun typedRefCountedRoundTripKeepsItsCount() = gd("t_typed_resource_round_trip")

    @Test fun typedCallsWithoutArguments() = gd("t_typed_without_arguments")

    // endregion

    // region primitives and builtin value types

    @Test fun intArgumentAndReturn() = gd("t_int")

    @Test fun int64Return() = gd("t_int64")

    @Test fun floatArgumentAndReturn() = gd("t_float")

    @Test fun boolArgumentAndReturn() = gd("t_bool")

    @Test fun stringWithNonAscii() = gd("t_string")

    @Test fun vector2ArgumentAndReturn() = gd("t_vector2")

    @Test fun vector3ArgumentsAndReturn() = gd("t_vector3")

    @Test fun colorArgumentAndReturn() = gd("t_color")

    @Test fun int64AndDoubleArguments() = gd("t_wide_numbers")

    @Test fun shortArgumentAndReturn() = gd("t_short")

    @Test fun vector2iAndStringNameArguments() = gd("t_vector2i_string_name")

    @Test fun variantReturn() = gd("t_variant_return")

    @Test fun everyBuiltinParameterTypeRoundTrips() = gd("t_type_echo")

    @Test fun nullableBuiltinParametersTakeNull() = gd("t_nullable_builtins")

    // endregion

    // region collections

    @Test fun untypedArrayArgument() = gd("t_array_untyped")

    @Test fun typedArrayArgument() = gd("t_array_typed")

    @Test fun arrayReturn() = gd("t_array_return")

    @Test fun arraySizeReturnedAfterKotlinAppends() = gd("t_array_size")

    @Test fun arrayIsPassedByReference() = gd("t_array_reference")

    @Test fun dictionaryArgument() = gd("t_dictionary_argument")

    @Test fun dictionaryReturn() = gd("t_dictionary_return")

    @Test fun packedInt32ArrayArgumentAndReturn() = gd("t_packed_int32")

    // endregion

    // region objects and Variant parameters

    @Test fun objectArgument() = gd("t_object_argument")

    @Test fun nullObjectArgument() = gd("t_object_null")

    @Test fun kotlinReceivesTheSameInstanceAsItsParent() = gd("t_identity_same")

    @Test fun anotherObjectIsNotTheParent() = gd("t_identity_other")

    @Test fun typedObjectParameter() = gd("t_typed_object")

    @Test fun nullableObjectParameter() = gd("t_nullable_object")

    @Test fun objectReturnKeepsIdentity() = gd("t_object_return")

    @Test fun refCountedRoundTripKeepsItsCount() = gd("t_resource_round_trip")

    @Test fun objectMetadataNamesTheClass() = gd("t_object_metadata")

    @Test fun exportedMethodReturningNothing() = gd("t_void_method")

    @Test fun variantParameterInt() = gd("t_variant_int")

    @Test fun variantParameterString() = gd("t_variant_string")

    @Test fun variantParameterVector2() = gd("t_variant_vector2")

    @Test fun variantParameterArray() = gd("t_variant_array")

    @Test fun variantParameterNull() = gd("t_variant_null")

    // endregion

    // region Kotlin to GDScript, @Export

    @Test fun kotlinCallsAGdScriptMethodAndGetsItsReturn() = gd("t_call_parent")

    @Test fun kotlinSignalReachesAGdScriptHandler() = gd("t_signal")

    @Test fun exportIntDefault() = gd("t_export_default")

    @Test fun exportIntSetAndGet() = gd("t_export_int")

    @Test fun exportStringSetAndGet() = gd("t_export_string")

    @Test fun exportFloatSetAndGet() = gd("t_export_float")

    // endregion

    // endregion

    // region other ways to call, and calls that must fail

    @Test fun callCallvCallableAndSignalReachTheMethod() = gd("t_dynamic_call_styles")

    @Test fun typedReceiverPassesUntypedArguments() = gd("t_typed_receiver_untyped_arguments")

    @Test fun wrongArgumentCountIsRejected() = gd("t_reject_argument_count")

    @Test fun wrongTypeOrOrderIsRejected() = gd("t_reject_argument_types")

    @Test fun freedObjectIsRejectedByAnUntypedCall() = gd("t_reject_freed_object")

    @Test fun typedCallsThatCannotCompileAreRejected() = gd("t_reject_at_compile_time")

    @Test fun nullForANonNullableObjectInATypedCallReturnsTheDefault() = gd("t_typed_null_object")

    // region method shapes

    @Test fun supportedFunctionShapes() = gd("t_method_shapes")

    @Test fun methodOfAnInterfaceIsExposed() = gd("t_method_interface")

    @Test fun gdScriptLambdaIsReceivedAsCallable() = gd("t_method_callable")

    @Test fun nullableValueParametersTakeNull() = gd("t_method_nullable_untyped")

    @Test fun nullReturnOfANullableValueIsTheDefaultInATypedCall() = gd("t_method_nullable_typed")

    // endregion

    // region vararg: not supported, these document the current behavior

    @Test fun varargIsRegisteredAsOneArgument() = gd("t_vararg_metadata")

    @Test fun varargMethodTakesExactlyOneValue() = gd("t_vararg_untyped")

    @Test fun varargMethodTakesExactlyOneValueInATypedCall() = gd("t_vararg_typed")

    // endregion

    // region GDScript inheriting a Kotlin class

    /** A GDScript subclass of a Kotlin class calls the inherited Kotlin method with typed arguments (#245). */
    @Test fun gdScriptSubclassCallsInheritedKotlinMethod() = gd("t_child_calls_kotlin")

    @Test fun gdScriptSubclassIsStillTheKotlinClass() = gd("t_child_is_class")

    // endregion

    // region ImageFormatLoaderExtension

    @Test fun imageFormatLoaderKotlinLoadsTheImage() = gd("t_image_loads")

    @Test fun imageFormatLoaderPixelsKotlinWrote() = gd("t_image_pixels")

    @Test fun imageFormatLoaderCalledOnce() = gd("t_image_called_once")

    // endregion

    // region MultiplayerAPIExtension

    @Test fun multiplayerGetUniqueId() = gd("t_mp_unique_id")

    @Test fun multiplayerGetPeers() = gd("t_mp_peers")

    @Test fun multiplayerGetRemoteSenderId() = gd("t_mp_sender_id")

    @Test fun multiplayerRpcReturnsTheErrorFromKotlin() = gd("t_mp_rpc_error_ok")

    @Test fun multiplayerKotlinReceivesTheCall() = gd("t_mp_rpc_received")

    @Test fun multiplayerKotlinForwardsTheArgumentsToGdScript() = gd("t_mp_rpc_forwards")

    @Test fun multiplayerErrorCodeFromKotlinReachesGdScript() = gd("t_mp_rpc_fail")

    // endregion

    // region StreamPeerExtension

    @Test fun streamPeerGetAvailableBytes() = gd("t_stream_available")

    /**
     * #249 is open: the raw-pointer `_get_data` virtual is never dispatched to Kotlin, so `getDataCount()` stays 0.
     * Passes while that holds; see [assertKnownBug].
     */
    @Test fun streamPeerGetDataDoesNotReachTheKotlinOverride_249() = assertKnownBug("#249") { gd("t_stream_get_data") }

    // endregion

    /**
     * Compiles [GDSCRIPT] as a real `GDScript`, attaches it to a fresh node of the live SceneTree (some checks need
     * `get_tree()`, a parent and `add_child`), runs [function] and asserts it returned `""`.
     */
    private fun gd(function: String) {
        val script = GDScript()
        script.sourceCode = GDSCRIPT.toGodotString()
        // Not an assertion: a script that does not compile must not be mistaken for a known bug (see assertKnownBug).
        check(script.reload() == GodotError.OK) { "the GDScript did not compile" }
        val node = Node()
        node.setScript(script)
        (Engine.instance.getMainLoop() as SceneTree).root.addChild(node = node)
        val failure = function.toStringName().use { name -> node.call(name).use { it.toString() } }
        assertEquals("", failure, "$function failed")
    }

    private companion object {
        /** GDScript side of the checks, one `t_*` function per check. */
        const val GDSCRIPT = """
extends Node

signal poke

var pings := []
var received := []


func ok(cond: bool, detail = null) -> String:
	return "" if cond else "FAIL: %s" % str(detail)


# Called by Kotlin (TestInteropTarget.callParent).
func gd_triple(value: int) -> int:
	return value * 3


# Reached through Node.rpc(), routed by the Kotlin MultiplayerAPIExtension.
func gd_receive(a, b, c) -> void:
	received = [a, b, c]


func _on_ping(value: int, text: String) -> void:
	pings.append([value, text])


# A GDScript class that extends a Kotlin class.
class GdChild extends TestInteropTarget:
	func gd_sum_via_kotlin(a: int, b: int) -> int:
		return addInts(a, b) + 1


func method_info(cls: StringName, method: String) -> Dictionary:
	for m in ClassDB.class_get_method_list(cls, true):
		if m["name"] == method:
			return m
	return {}


# No return type on purpose: the calls of the untyped checks go through `call_func`.
func target():
	var t = ClassDB.instantiate(&"TestInteropTarget")
	add_child(t)
	return t


func t_variant_param_metadata():
	var info := method_info("TestInteropTarget", "variantType")
	var arg: Dictionary = info["args"][0]
	return ok(is_variant(arg) and arg["class_name"] == &"", arg)


func is_variant(info: Dictionary) -> bool:
	return info["type"] == TYPE_NIL and info["usage"] & PROPERTY_USAGE_NIL_IS_VARIANT != 0


func t_variant_return_metadata():
	var returned: Dictionary = method_info("TestInteropTarget", "echoVariant")["return"]
	var property := {}
	for p in ClassDB.class_get_property_list("TestInteropTarget", true):
		if p["name"] == "payload":
			property = p
	if property.is_empty() or not is_variant(property) or property["class_name"] != &"":
		return ok(false, property)
	return ok(is_variant(returned) and returned["class_name"] == &"", returned)


func t_class_name_metadata():
	var add := method_info("TestInteropTarget", "addInts")
	var infos: Array = add["args"] + [add["return"]]
	infos += method_info("TestInteropTarget", "variantType")["args"]
	for property in ClassDB.class_get_property_list("TestInteropTarget", true):
		infos.append(property)
	var named := infos.filter(func(info): return info["class_name"] != &"")
	return ok(named.is_empty(), named)


func typed_target() -> TestInteropTarget:
	var t := TestInteropTarget.new()
	add_child(t)
	return t


func t_typed_variant_call():
	var t := typed_target()
	var seen := [t.variantType(42), t.variantType(Color.RED), t.variantType([1])]
	return ok(seen == ["INT", "COLOR", "ARRAY"], seen)


func t_typed_primitives():
	var t := typed_target()
	var sum: int = t.addInts(2, 3)
	var longs: int = t.addLongs(5000000000, 1)
	var half: float = t.half(5.0)
	var doubles: float = t.addDoubles(0.1, 0.2)
	var negated: bool = t.negate(true)
	var short: int = t.nextShort(41)
	var greeting: String = t.greet("Ñandú 🐧")
	var scaled: Vector2 = t.scale(Vector2(1.5, -2), 2.0)
	var crossed: Vector3 = t.cross(Vector3(1, 0, 0), Vector3(0, 1, 0))
	var inverted: Color = t.invert(Color(0.25, 0.5, 1.0, 0.75))
	var swapped: Vector2i = t.swapAxes(Vector2i(1, 2))
	var upper: StringName = t.upper(&"abc")
	var got := [sum, longs, half, doubles, negated, short, greeting, scaled, crossed, inverted, swapped, upper]
	var expected := [5, 5000000001, 2.5, 0.1 + 0.2, false, 42, "Hola, Ñandú 🐧, desde Kotlin", Vector2(3, -4),
			Vector3(0, 0, 1), Color(0.75, 0.5, 0.0, 0.75), Vector2i(2, 1), &"ABC"]
	return ok(got == expected, got)


# One script per type, so that both the argument and the return value are statically typed.
func t_typed_type_echo():
	var typed: Array[int] = [4, 5]
	var typed_dictionary: Dictionary[String, int] = {"a": 1}
	var cases := [
		["StringName", "StringName", &"a"], ["NodePath", "NodePath", ^"a/b"],
		["Vector2", "Vector2", Vector2(1, 2)], ["Vector2i", "Vector2i", Vector2i(1, 2)],
		["Vector3", "Vector3", Vector3(1, 2, 3)], ["Vector3i", "Vector3i", Vector3i(1, 2, 3)],
		["Vector4", "Vector4", Vector4(1, 2, 3, 4)], ["Vector4i", "Vector4i", Vector4i(1, 2, 3, 4)],
		["Rect2", "Rect2", Rect2(1, 2, 3, 4)], ["Rect2i", "Rect2i", Rect2i(1, 2, 3, 4)],
		["Transform2D", "Transform2D", Transform2D(1.0, Vector2(2, 3))],
		["Transform3D", "Transform3D", Transform3D(Basis(), Vector3(1, 2, 3))],
		["Plane", "Plane", Plane(Vector3.UP, 2.0)], ["Quaternion", "Quaternion", Quaternion(Vector3.UP, 1.0)],
		["AABB", "AABB", AABB(Vector3.ONE, Vector3.ONE)], ["Basis", "Basis", Basis(Vector3.UP, 1.0)],
		["Projection", "Projection", Projection.create_perspective(60.0, 1.0, 0.1, 10.0)],
		["Color", "Color", Color(0.25, 0.5, 1.0)], ["RID", "RID", RID()],
		["Callable", "Callable", Callable(self, "gd_triple")], ["Signal", "Signal", tree_entered],
		["Array", "Array", [1, "a"]], ["TypedArray", "Array[int]", typed],
		["Dictionary", "Dictionary[String, int]", typed_dictionary],
		["PackedByteArray", "PackedByteArray", PackedByteArray([1, 2])],
		["PackedInt32Array", "PackedInt32Array", PackedInt32Array([1, 2])],
		["PackedInt64Array", "PackedInt64Array", PackedInt64Array([1, 2])],
		["PackedFloat32Array", "PackedFloat32Array", PackedFloat32Array([1.5])],
		["PackedFloat64Array", "PackedFloat64Array", PackedFloat64Array([1.5])],
		["PackedStringArray", "PackedStringArray", PackedStringArray(["a"])],
		["PackedVector2Array", "PackedVector2Array", PackedVector2Array([Vector2.ONE])],
		["PackedVector3Array", "PackedVector3Array", PackedVector3Array([Vector3.ONE])],
		["PackedVector4Array", "PackedVector4Array", PackedVector4Array([Vector4.ONE])],
		["PackedColorArray", "PackedColorArray", PackedColorArray([Color.RED])],
		["GodotString", "String", "texto"],
	]
	var echo: Object = ClassDB.instantiate(&"TestTypeEcho")
	var failures := []
	for case in cases:
		var script := GDScript.new()
		script.source_code = ("extends RefCounted\n" \
				+ "func f(echo: TestTypeEcho, value: %s) -> %s:\n" \
				+ "\tvar result: %s = echo.echo%s(value)\n" \
				+ "\treturn result\n") % [case[1], case[1], case[1], case[0]]
		if script.reload() != OK:
			failures.append("%s: does not compile" % case[0])
			continue
		var result = script.new().f(echo, case[2])
		if typeof(result) != typeof(case[2]) or result != case[2]:
			failures.append("%s: %s" % [case[0], result])
	echo.free()
	return ok(failures.is_empty(), failures)


func t_typed_collections():
	var t := typed_target()
	var shared := [1, 2, 3]
	var typed: Array[int] = [4, 5]
	var map := {"b": 2, "a": 1}
	var packed := PackedInt32Array([1, 2, 3])
	var sum: int = t.sumArray(shared)
	var typed_sum: int = t.sumTyped(typed)
	var new_size: int = t.appendTo(shared)
	var made: Array = t.makeArray(3)
	var described: String = t.describe(map)
	var dictionary: Dictionary = t.makeDictionary()
	var doubled: PackedInt32Array = t.doubled(packed)
	var got := [sum, typed_sum, new_size, shared, made, described, dictionary, doubled]
	var expected := [6, 9, 4, [1, 2, 3, 99], [0, 1, 2, "end"], "a=1,b=2", {"uno": 1, "dos": 2},
			PackedInt32Array([2, 4, 6])]
	return ok(got == expected, got)


func t_typed_objects():
	var t := typed_target()
	var node: Node = self
	var none: Node = null
	var typed_name: String = t.typedName(node)
	var names := [t.nameOrNull(node), t.nameOrNull(none)]
	var same: Node = t.echoNode(node)
	var nothing: Node = t.echoNode(none)
	var parent: Node = t.parentNode()
	var passed: bool = typed_name == String(name) and names == [String(name), "<null>"]
	return ok(passed and is_same(same, self) and nothing == null and is_same(parent, self), [typed_name, names, same])


func t_typed_resource_round_trip():
	var t := typed_target()
	var resource := Resource.new()
	for i in 10:
		var echoed: Resource = t.echoResource(resource)
		if not is_same(echoed, resource):
			return "not the same resource"
	var settled := resource.get_reference_count()
	for i in 100:
		var echoed: Resource = t.echoResource(resource)
		if not is_same(echoed, resource):
			return "not the same resource"
	# A returned reference that is the only one left must keep the object alive.
	var kept: Resource = t.echoResource(Resource.new())
	var none: Resource = null
	var nothing: Resource = t.echoResource(none)
	var passed: bool = is_instance_valid(kept) and kept.get_reference_count() >= 1 and nothing == null
	return ok(passed and resource.get_reference_count() == settled, "%d -> %d" % [settled, resource.get_reference_count()])


func t_typed_without_arguments():
	var t := typed_target()
	var big: int = t.bigNumber()
	t._set_counter(7)
	var counter: int = t._get_counter()
	t.resetCounter()
	var reset: int = t._get_counter()
	t.payload = "texto"
	var payload: Variant = t._get_payload()
	var got := [big, counter, reset, payload]
	return ok(got == [5000000001, 7, 0, "texto"], got)


func t_dynamic_call_styles():
	var t = target()
	var got := [t.call("addInts", 2, 3), t.callv("addInts", [2, 3]), Callable(t, "addInts").call(2, 3),
			Callable(t, "addInts").bind(3).call(2)]
	t.counter = 7
	poke.connect(t.resetCounter)
	poke.emit()
	poke.disconnect(t.resetCounter)
	got.append(t.counter)
	return ok(got == [5, 5, 5, 5, 0], got)


# The declared types are unknown until run time, so GDScript takes the `call_func` path with a typed receiver.
func t_typed_receiver_untyped_arguments():
	var t := typed_target()
	var a = 2
	var b = 3
	var sum: int = t.addInts(a, b)
	return ok(sum == 5, sum)


# `callv` does not stop the script on a rejected call: it prints the error and returns `null`.
func accepted_calls(cases: Array) -> Array:
	var t = target()
	return cases.filter(func(case): return t.callv(case[0], case[1]) != null)


func t_reject_argument_count():
	var accepted := accepted_calls([["addInts", [1]], ["addInts", []], ["addInts", [1, 2, 3]], ["bigNumber", [1]]])
	return ok(accepted.is_empty(), accepted)


func t_reject_argument_types():
	var accepted := accepted_calls([
		["addInts", ["a", 2]], ["scale", [2.0, Vector2.ONE]], ["typedName", [null]],
		["typedName", [Resource.new()]], ["greet", [1]],
	])
	return ok(accepted.is_empty(), accepted)


# The `call_func` path carries the instance id, so a freed object is rejected, even by a nullable parameter.
func t_reject_freed_object():
	var t = target()
	var freed := Node.new()
	freed.free()
	var got := [t.callv("typedName", [freed]), t.callv("nameOrNull", [freed]), t.callv("echoNode", [freed])]
	return ok(got == [null, null, null], got)


func compiles(call: String) -> bool:
	var script := GDScript.new()
	script.source_code = "extends Node\nfunc f(t: TestInteropTarget):\n\t%s\n" % call
	return script.reload() == OK


func t_reject_at_compile_time():
	if not compiles("t.addInts(1, 2)"):
		return "a valid call does not compile"
	var accepted := ["t.addInts(1)", "t.addInts(1, 2, 3)", "t.addInts('a', 2)", "t.scale(2.0, Vector2.ONE)",
			"t.typedName(Resource.new())", "t.addInts(a = 1, b = 2)"].filter(compiles)
	return ok(accepted.is_empty(), accepted)


# A ptrcall cannot fail: the error is printed, the method does not run and the script goes on with the default.
func t_typed_null_object():
	var t := typed_target()
	var none: Node = null
	var name_of_none: String = t.typedName(none)
	return ok(name_of_none == "", name_of_none)


func shapes() -> TestMethodShapes:
	var s := TestMethodShapes.new()
	add_child(s)
	return s


func t_method_shapes():
	var s := shapes()
	var got := [s.expressionBody(), s.plus(1), s.times(4), s.inlined(), s.countDown(3), s.internalMethod()]
	return ok(got == [42, 2, 8, 3, 100, 5], got)


func t_method_interface():
	var got: String = shapes().fromInterface()
	return ok(got == "interface", got)


func t_method_callable():
	var s := shapes()
	var got: int = s.applyTo(func(value): return value * 10, 4)
	return ok(got == 40, got)


func t_method_nullable_untyped():
	var s = ClassDB.instantiate(&"TestMethodShapes")
	add_child(s)
	var got := [s.maybeNumber(7), s.maybeNumber(null), s.maybeText("a"), s.maybeText(null)]
	return ok(got == [7, null, "a", null], got)


# A ptrcall return value already has its declared type, so it cannot hold `null`: the untyped call gives `null`.
func t_method_nullable_typed():
	var typed := shapes()
	var untyped = ClassDB.instantiate(&"TestMethodShapes")
	add_child(untyped)
	var number = typed.noNumber()
	var text = typed.noText()
	var got := [number, text, untyped.noNumber(), untyped.noText()]
	return ok(got == [0, "", null, null], got)


func t_vararg_metadata():
	var info := method_info("TestInteropTarget", "sumVararg")
	var args: Array = info["args"]
	var is_vararg: bool = info["flags"] & METHOD_FLAG_VARARG != 0
	return ok(args.size() == 1 and args[0]["type"] == TYPE_INT and not is_vararg, info)


func t_vararg_untyped():
	var t = target()
	var one = t.sumVararg(5)
	var others := accepted_calls([["sumVararg", []], ["sumVararg", [1, 2]], ["sumVararg", [[1, 2]]]])
	return ok(one == 5 and others.is_empty(), [one, others])


func t_vararg_typed():
	var t := typed_target()
	var one: int = t.sumVararg(5)
	var accepted := ["t.sumVararg()", "t.sumVararg(1, 2)"].filter(compiles)
	return ok(one == 5 and accepted.is_empty(), [one, accepted])


func t_int():
	var sum = target().addInts(2, 3)
	return ok(sum == 5 and typeof(sum) == TYPE_INT, sum)


func t_int64():
	var big = target().bigNumber()
	return ok(big == 5_000_000_001 and typeof(big) == TYPE_INT, big)


func t_float():
	var half = target().half(5.0)
	return ok(is_equal_approx(half, 2.5) and typeof(half) == TYPE_FLOAT, half)


func t_bool():
	var t = target()
	return ok(t.negate(true) == false and t.negate(false) == true)


func t_string():
	var greeting = target().greet("Ñandú 🐧")
	return ok(greeting == "Hola, Ñandú 🐧, desde Kotlin" and typeof(greeting) == TYPE_STRING, greeting)


func t_vector2():
	var scaled = target().scale(Vector2(1.5, -2), 2.0)
	return ok(scaled == Vector2(3, -4), scaled)


func t_vector3():
	var crossed = target().cross(Vector3(1, 0, 0), Vector3(0, 1, 0))
	return ok(crossed == Vector3(0, 0, 1), crossed)


func t_color():
	var inverted = target().invert(Color(0.25, 0.5, 1.0, 0.75))
	return ok(inverted.is_equal_approx(Color(0.75, 0.5, 0.0, 0.75)), inverted)


func t_wide_numbers():
	var t = target()
	var sum = t.addLongs(5000000000, 1)
	return ok(sum == 5000000001 and t.addDoubles(0.1, 0.2) == 0.1 + 0.2, [sum, t.addDoubles(0.1, 0.2)])


func t_short():
	var next = target().nextShort(41)
	return ok(next == 42, next)


func t_vector2i_string_name():
	var t = target()
	var swapped = t.swapAxes(Vector2i(1, 2))
	var upper = t.upper(&"abc")
	return ok(swapped == Vector2i(2, 1) and upper == &"ABC" and typeof(upper) == TYPE_STRING_NAME, [swapped, upper])


func t_variant_return():
	var t = target()
	return ok(t.echoVariant(42) == 42 and t.echoVariant("texto") == "texto" and t.echoVariant(null) == null, t.echoVariant(42))


func t_type_echo():
	# A typed collection parameter only takes a typed container.
	var typed: Array[int] = [4, 5]
	var typed_dictionary: Dictionary[String, int] = {"a": 1}
	var values := {
		"StringName": &"a", "NodePath": ^"a/b",
		"Vector2": Vector2(1, 2), "Vector2i": Vector2i(1, 2), "Vector3": Vector3(1, 2, 3), "Vector3i": Vector3i(1, 2, 3),
		"Vector4": Vector4(1, 2, 3, 4), "Vector4i": Vector4i(1, 2, 3, 4),
		"Rect2": Rect2(1, 2, 3, 4), "Rect2i": Rect2i(1, 2, 3, 4),
		"Transform2D": Transform2D(1.0, Vector2(2, 3)), "Transform3D": Transform3D(Basis(), Vector3(1, 2, 3)),
		"Plane": Plane(Vector3.UP, 2.0), "Quaternion": Quaternion(Vector3.UP, 1.0), "AABB": AABB(Vector3.ONE, Vector3.ONE),
		"Basis": Basis(Vector3.UP, 1.0), "Projection": Projection.create_perspective(60.0, 1.0, 0.1, 10.0),
		"Color": Color(0.25, 0.5, 1.0), "RID": RID(), "Callable": Callable(self, "gd_triple"), "Signal": tree_entered,
		"Array": [1, "a"], "TypedArray": typed, "Dictionary": typed_dictionary,
		"PackedByteArray": PackedByteArray([1, 2]), "PackedInt32Array": PackedInt32Array([1, 2]),
		"PackedInt64Array": PackedInt64Array([1, 2]), "PackedFloat32Array": PackedFloat32Array([1.5]),
		"PackedFloat64Array": PackedFloat64Array([1.5]), "PackedStringArray": PackedStringArray(["a"]),
		"PackedVector2Array": PackedVector2Array([Vector2.ONE]), "PackedVector3Array": PackedVector3Array([Vector3.ONE]),
		"PackedVector4Array": PackedVector4Array([Vector4.ONE]), "PackedColorArray": PackedColorArray([Color.RED]),
		"GodotString": "texto",
	}
	var echo: Object = ClassDB.instantiate(&"TestTypeEcho")
	var failures := []
	for type in values:
		var result = echo.call("echo" + type, values[type])
		if typeof(result) != typeof(values[type]) or result != values[type]:
			failures.append("%s: %s" % [type, result])
	echo.free()
	return ok(failures.is_empty(), failures)


func t_nullable_builtins():
	var echo: Object = ClassDB.instantiate(&"TestTypeEcho")
	var nulls = echo.orNone(null, null)
	var values = echo.orNone(Color.RED, 1)
	echo.free()
	return ok(nulls == "true,true" and values == "false,false", [nulls, values])


func t_array_untyped():
	return ok(target().sumArray([1, 2, 3]) == 6)


func t_array_typed():
	var typed: Array[int] = [4, 5]
	return ok(target().sumTyped(typed) == 9)


func t_array_return():
	var made = target().makeArray(3)
	return ok(made == [0, 1, 2, "end"], made)


func t_array_size():
	var shared := [1, 2, 3]
	var new_size = target().appendTo(shared)
	return ok(new_size == 4, new_size)


func t_array_reference():
	var shared := [1, 2, 3]
	target().appendTo(shared)
	return ok(shared == [1, 2, 3, 99], shared)


func t_dictionary_argument():
	var t = target()
	return ok(t.describe({"b": 2, "a": 1}) == "a=1,b=2", t.describe({"b": 2, "a": 1}))


func t_dictionary_return():
	var dict = target().makeDictionary()
	return ok(dict == {"uno": 1, "dos": 2} and typeof(dict) == TYPE_DICTIONARY, dict)


func t_packed_int32():
	var doubled = target().doubled(PackedInt32Array([1, 2, 3]))
	return ok(doubled == PackedInt32Array([2, 4, 6]), doubled)


func t_object_argument():
	var t = target()
	return ok(t.nodeName(self) == String(name), t.nodeName(self))


func t_object_null():
	var t = target()
	return ok(t.nodeName(null) == "<null>", t.nodeName(null))


func t_typed_object():
	var t = target()
	return ok(t.typedName(self) == String(name), t.typedName(self))


func t_nullable_object():
	var t = target()
	return ok(t.nameOrNull(null) == "<null>" and t.nameOrNull(self) == String(name), t.nameOrNull(null))


func t_object_return():
	var t = target()
	return ok(is_same(t.echoNode(self), self) and t.echoNode(null) == null and is_same(t.parentNode(), self), "not the same object")


func t_resource_round_trip():
	var t = target()
	var resource := Resource.new()
	for i in 10:
		if not is_same(t.echoResource(resource), resource):
			return "not the same resource"
	# What the wrapper and this function still hold after a few calls must not grow with more of them.
	var settled := resource.get_reference_count()
	for i in 100:
		if not is_same(t.echoResource(resource), resource):
			return "not the same resource"
	return ok(resource.get_reference_count() == settled, "%d -> %d" % [settled, resource.get_reference_count()])


func t_object_metadata():
	for method in target().get_method_list():
		if method.name == "echoNode":
			return ok(method.args[0]["class_name"] == &"Node" and method["return"]["class_name"] == &"Node", str(method))
	return "echoNode is not listed"


func t_void_method():
	var t = target()
	t.counter = 7
	t.resetCounter()
	return ok(t.counter == 0, str(t.counter))


func t_identity_same():
	return ok(target().isParent(self) == true)


func t_identity_other():
	return ok(target().isParent(Resource.new()) == false)


func t_variant_int():
	var t = target()
	return ok(t.variantType(42) == "INT" and t.stringify(42) == "42", [t.variantType(42), t.stringify(42)])


func t_variant_string():
	var t = target()
	return ok(t.variantType("texto") == "STRING" and t.stringify("texto") == "texto", t.variantType("texto"))


func t_variant_vector2():
	var t = target()
	return ok(t.variantType(Vector2(1, 2)) == "VECTOR2" and t.stringify(Vector2(1, 2)) == str(Vector2(1, 2)), t.stringify(Vector2(1, 2)))


func t_variant_array():
	var t = target()
	return ok(t.variantType([1, "a"]) == "ARRAY", t.variantType([1, "a"]))


func t_variant_null():
	var t = target()
	return ok(t.variantType(null) == "NIL", t.variantType(null))


func t_call_parent():
	var t = target()
	return ok(t.callParent("gd_triple", 7) == 21, t.callParent("gd_triple", 7))


func t_signal():
	var t = target()
	t.pinged.connect(_on_ping)
	t.emitPing(5, "hola")
	return ok(pings == [[5, "hola"]], pings)


func t_export_default():
	var t = target()
	return ok(t.counter == 0, t.counter)


func t_export_int():
	var t = target()
	t.counter = 7
	return ok(t.counter == 7 and t.get("counter") == 7, t.counter)


func t_export_string():
	var t = target()
	t.label = "desde gd"
	return ok(t.label == "desde gd", t.label)


func t_export_float():
	var t = target()
	t.ratio = 0.25
	return ok(is_equal_approx(t.ratio, 0.25), t.ratio)


func t_child_calls_kotlin():
	var child = GdChild.new()
	add_child(child)
	return ok(child.gd_sum_via_kotlin(2, 3) == 6, child.gd_sum_via_kotlin(2, 3))


func t_child_is_class():
	var child = GdChild.new()
	add_child(child)
	return ok(child.is_class("TestInteropTarget") and child is TestInteropTarget)


# Writes a 3x2 .kimg (RGBA 10, 20, 30, 255), registers the Kotlin loader and loads it.
func load_kimg() -> Array:
	var loader = TestKotlinImageLoader.new()
	loader.add_format_loader()
	var path := "user://interop_probe.kimg"
	var file := FileAccess.open(path, FileAccess.WRITE)
	file.store_32(3)
	file.store_32(2)
	for byte in [10, 20, 30, 255]:
		file.store_8(byte)
	file.close()
	var image := Image.load_from_file(path)
	return [loader, image]


func t_image_loads():
	var loaded := load_kimg()
	var image = loaded[1]
	loaded[0].remove_format_loader()
	return ok(image != null and image.get_size() == Vector2i(3, 2), image)


func t_image_pixels():
	var loaded := load_kimg()
	var image = loaded[1]
	loaded[0].remove_format_loader()
	if image == null:
		return ok(false, "no image")
	return ok(image.get_pixel(2, 1).is_equal_approx(Color8(10, 20, 30, 255)), image.get_pixel(2, 1))


func t_image_called_once():
	var loaded := load_kimg()
	var loader = loaded[0]
	var count = loader.loadCount()
	loader.remove_format_loader()
	return ok(count == 1, count)


# Installs the Kotlin multiplayer in this node's SceneTree.
func install_mp():
	var mp = TestKotlinMultiplayer.new()
	get_tree().set_multiplayer(mp)
	return mp


func t_mp_unique_id():
	install_mp()
	return ok(multiplayer.get_unique_id() == 4242, multiplayer.get_unique_id())


func t_mp_peers():
	install_mp()
	return ok(multiplayer.get_peers() == PackedInt32Array([1, 7]), multiplayer.get_peers())


func t_mp_sender_id():
	install_mp()
	return ok(multiplayer.get_remote_sender_id() == 9, multiplayer.get_remote_sender_id())


func t_mp_rpc_error_ok():
	install_mp()
	var err := rpc("gd_receive", 3, "dato", Vector2(1, 2))
	return ok(err == OK, err)


func t_mp_rpc_received():
	var mp = install_mp()
	rpc("gd_receive", 3, "dato", Vector2(1, 2))
	return ok(mp.lastRpc() == "0:gd_receive:3", mp.lastRpc())


func t_mp_rpc_forwards():
	install_mp()
	rpc("gd_receive", 3, "dato", Vector2(1, 2))
	return ok(received == [3, "dato", Vector2(1, 2)], received)


func t_mp_rpc_fail():
	install_mp()
	return ok(rpc_id(7, "fail") == ERR_UNAVAILABLE)


func t_stream_available():
	var peer = TestKotlinStreamPeer.new()
	return ok(peer.get_available_bytes() == 5, peer.get_available_bytes())


func t_stream_get_data():
	var peer = TestKotlinStreamPeer.new()
	peer.get_data(2)
	return ok(peer.getDataCount() == 1, peer.getDataCount())
"""
    }
}
