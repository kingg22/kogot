package io.github.kingg22.godot.internal.bridge;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Caches StringName values created via GDExtension. */
final class StringNameCache {
    // A StringName is one pointer to the interned data: two equal names hold the same value.
    private static final long STRING_NAME_BYTES = ValueLayout.ADDRESS.byteSize();

    private final GodotFFI ffi;
    private final Arena arena;
    private final Map<String, MemorySegment> cache = new ConcurrentHashMap<>();

    StringNameCache(final GodotFFI ffi, final Arena arena) {
        this.ffi = ffi;
        this.arena = arena;
    }

    MemorySegment get(final String value) {
        return cache.computeIfAbsent(value, key -> {
            final var stringName = arena.allocate(STRING_NAME_BYTES, STRING_NAME_BYTES);
            final var cString = arena.allocateFrom(key);
            ffi.stringNameNewWithUtf8Chars(stringName, cString);
            return stringName;
        });
    }

    /** The whole pointer a StringName holds: equal names give the same id, different names different ids. */
    long idOf(final MemorySegment stringName) {
        return stringName.reinterpret(STRING_NAME_BYTES).get(ValueLayout.JAVA_LONG, 0);
    }
}
