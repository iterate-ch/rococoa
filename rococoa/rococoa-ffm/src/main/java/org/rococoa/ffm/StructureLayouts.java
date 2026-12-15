/*
 * Copyright 2026 iterate GmbH
 *
 * This file is part of Rococoa, a library to allow Java to talk to Cocoa.
 *
 * Rococoa is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Rococoa is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with Rococoa.  If not, see <http://www.gnu.org/licenses/>.
 */

package org.rococoa.ffm;

import com.sun.jna.NativeMapped;
import com.sun.jna.NativeMappedConverter;
import com.sun.jna.Pointer;
import com.sun.jna.Structure;

import java.lang.foreign.MemoryLayout;
import java.lang.foreign.StructLayout;
import java.lang.foreign.ValueLayout;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * Memory layouts of JNA structures required to classify structures passed by value according to the C calling
 * convention.
 */
final class StructureLayouts {

    private static final Method FIELD_ORDER;

    static {
        try {
            FIELD_ORDER = Structure.class.getDeclaredMethod("getFieldOrder");
            FIELD_ORDER.setAccessible(true);
        }
        catch (NoSuchMethodException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private StructureLayouts() {
    }

    /**
     * @return Layout with natural alignment matching the size of the structure in JNA or null if a field type is not
     * supported
     */
    static StructLayout layout(final Class<? extends Structure> type) {
        final Structure prototype = newInstance(type);
        if (prototype == null) {
            return null;
        }
        final StructLayout layout = layout(prototype);
        if (layout == null || layout.byteSize() != prototype.size()) {
            return null;
        }
        return layout;
    }

    static Structure newInstance(final Class<? extends Structure> type) {
        try {
            return type.getDeclaredConstructor().newInstance();
        }
        catch (InstantiationException | IllegalAccessException | NoSuchMethodException | InvocationTargetException e) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static StructLayout layout(final Structure structure) {
        final List<String> order;
        try {
            order = (List<String>) FIELD_ORDER.invoke(structure);
        }
        catch (IllegalAccessException | InvocationTargetException e) {
            return null;
        }
        final List<MemoryLayout> members = new ArrayList<>();
        long offset = 0;
        long alignment = 1;
        for (String name : order) {
            final MemoryLayout member = member(structure, name);
            if (member == null) {
                return null;
            }
            final long padding = (member.byteAlignment() - offset % member.byteAlignment()) % member.byteAlignment();
            if (padding > 0) {
                members.add(MemoryLayout.paddingLayout(padding));
            }
            members.add(member.withName(name));
            offset += padding + member.byteSize();
            alignment = Math.max(alignment, member.byteAlignment());
        }
        final long padding = (alignment - offset % alignment) % alignment;
        if (padding > 0) {
            members.add(MemoryLayout.paddingLayout(padding));
        }
        return MemoryLayout.structLayout(members.toArray(new MemoryLayout[0]));
    }

    private static MemoryLayout member(final Structure structure, final String name) {
        final Field field = field(structure.getClass(), name);
        if (field == null) {
            return null;
        }
        final Object value;
        try {
            field.setAccessible(true);
            value = field.get(structure);
        }
        catch (IllegalAccessException | RuntimeException e) {
            return null;
        }
        return member(field.getType(), value);
    }

    private static MemoryLayout member(final Class<?> type, final Object value) {
        if (type.isArray()) {
            if (value == null) {
                return null;
            }
            final int length = Array.getLength(value);
            final MemoryLayout element = member(type.getComponentType(), length > 0 ? Array.get(value, 0) : null);
            return element == null || length == 0 ? null : MemoryLayout.sequenceLayout(length, element);
        }
        if (Structure.ByReference.class.isAssignableFrom(type)) {
            // Nested structures by reference are pointers
            return ValueLayout.JAVA_LONG;
        }
        if (Structure.class.isAssignableFrom(type)) {
            // Nested structures are inlined
            final Structure nested = value != null ? (Structure) value : newInstance(type.asSubclass(Structure.class));
            return nested == null ? null : layout(nested);
        }
        if (NativeMapped.class.isAssignableFrom(type)) {
            return value(NativeMappedConverter.getInstance(type).nativeType());
        }
        if (Pointer.class.isAssignableFrom(type)) {
            return ValueLayout.JAVA_LONG;
        }
        return value(type);
    }

    private static MemoryLayout value(final Class<?> type) {
        if (type == byte.class || type == Byte.class) {
            return ValueLayout.JAVA_BYTE;
        }
        if (type == short.class || type == Short.class) {
            return ValueLayout.JAVA_SHORT;
        }
        if (type == char.class || type == Character.class) {
            // JNA maps char to wchar_t
            return ValueLayout.JAVA_INT;
        }
        if (type == int.class || type == Integer.class || type == boolean.class || type == Boolean.class) {
            // JNA maps boolean to a 32-bit integer
            return ValueLayout.JAVA_INT;
        }
        if (type == long.class || type == Long.class) {
            return ValueLayout.JAVA_LONG;
        }
        if (type == float.class || type == Float.class) {
            return ValueLayout.JAVA_FLOAT;
        }
        if (type == double.class || type == Double.class) {
            return ValueLayout.JAVA_DOUBLE;
        }
        return null;
    }

    private static Field field(final Class<?> type, final String name) {
        for (Class<?> c = type; c != null && c != Structure.class; c = c.getSuperclass()) {
            try {
                return c.getDeclaredField(name);
            }
            catch (NoSuchFieldException e) {
                // Continue with superclass
            }
        }
        return null;
    }
}
