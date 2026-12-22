/*
 * Copyright 2007, 2008, 2009 Duncan McGregor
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

package org.rococoa.internal;

import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.Structure;
import org.rococoa.RococoaException;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

class NSInvocationStructureMapper extends NSInvocationMapper {

    private static final Logger logging = Logger.getLogger("org.rococoa");

    @SuppressWarnings("unchecked")
    public NSInvocationStructureMapper(Class<?> type) {
        super(encodeStruct((Class<? extends Structure>) type), type);
    }

    private static String encodeStruct(Class<? extends Structure> clas) {
        if (!(Structure.ByValue.class.isAssignableFrom(clas))) {
            return '^' + encodeLayout(clas); // pointer to
        }
        return encodeLayout(clas);
    }

    /**
     * @return Encoding of the structure laid out inline
     */
    @SuppressWarnings("unchecked")
    private static String encodeLayout(Class<? extends Structure> clas) {
        StringBuilder result = new StringBuilder();
        result.append('{').append(clas.getSimpleName()).append('=');
        Structure prototype = null;
        for (Field f : collectStructFields(clas)) {
            final Class<?> type = f.getType();
            if (type.isArray()) {
                // JNA lays out arrays inline with the length of the array the field is initialized with
                if (prototype == null) {
                    prototype = prototype(clas, f);
                }
                final Object value;
                try {
                    value = f.get(prototype);
                } catch (IllegalAccessException e) {
                    throw new RococoaException(e);
                }
                if (value == null) {
                    throw new RococoaException(String.format("Array field %s of %s not initialized", f.getName(), clas));
                }
                result.append('[').append(Array.getLength(value)).append(encodeField(clas, f, type.getComponentType())).append(']');
            } else {
                result.append(encodeField(clas, f, type));
            }
        }
        return result.append('}').toString();
    }

    /**
     * @return Encoding of field or array element type
     */
    @SuppressWarnings("unchecked")
    private static String encodeField(Class<? extends Structure> clas, Field f, Class<?> type) {
        if (Structure.class.isAssignableFrom(type)) {
            if (Structure.ByReference.class.isAssignableFrom(type)) {
                // Pointer to structure without its layout as with the Objective-C runtime avoiding endless recursion
                // for self-referential structures
                return "^{" + type.getSimpleName() + '}';
            }
            // JNA lays out nested structures inline unless declared by reference
            return encodeLayout((Class<? extends Structure>) type);
        }
        final NSInvocationMapper mapper = NSInvocationMapperLookup.mapperForType(type);
        if (mapper == null) {
            throw new RococoaException(String.format("No Objective-C type for field %s of %s with type %s",
                    f.getName(), clas, type));
        }
        return mapper.typeString();
    }

    private static Structure prototype(Class<? extends Structure> clas, Field f) {
        try {
            return Structure.newInstance(clas);
        } catch (RuntimeException e) {
            throw new RococoaException(String.format("Length of array field %s of %s requires default constructor",
                    f.getName(), clas), e);
        }
    }

    /**
     * @return Fields making up the native layout of the structure in the order used by JNA
     */
    @SuppressWarnings("unchecked")
    static List<Field> collectStructFields(Class<? extends Structure> clas) {
        final Method getFields;
        try {
            getFields = Structure.class.getDeclaredMethod("getFields", boolean.class);
            getFields.setAccessible(true);
        } catch (ReflectiveOperationException | RuntimeException e) {
            // Such as JNA in a named module not opened to Rococoa
            return collectStructFieldsByAnnotation(clas, e);
        }
        final Structure instance = instance(clas);
        if (instance == null) {
            return collectStructFieldsByAnnotation(clas, null);
        }
        try {
            return (List<Field>) getFields.invoke(instance, true);
        } catch (InvocationTargetException e) {
            // Invalid field declarations are already reported by JNA when creating the instance
            throw new RococoaException(String.format("Invalid structure %s", clas), e.getCause());
        } catch (IllegalAccessException e) {
            throw new RococoaException(e);
        }
    }

    /**
     * @return Instance to query the field order using the default constructor or else without running any
     * constructor. Null if not possible.
     */
    private static Structure instance(Class<? extends Structure> clas) {
        try {
            return Structure.newInstance(clas);
        } catch (RuntimeException e) {
            // No public default constructor
            if (logging.isLoggable(Level.FINE)) {
                logging.fine(String.format("Allocate %s without constructor to determine field order", clas));
            }
        }
        try {
            final Class<?> unsafeClass = Class.forName("sun.misc.Unsafe");
            final Field theUnsafe = unsafeClass.getDeclaredField("theUnsafe");
            theUnsafe.setAccessible(true);
            return clas.cast(unsafeClass.getMethod("allocateInstance", Class.class).invoke(theUnsafe.get(null), clas));
        } catch (ReflectiveOperationException | RuntimeException e) {
            logging.log(Level.FINE, String.format("Failure allocating %s", clas), e);
            return null;
        }
    }

    /**
     * Order fields by {@link Structure.FieldOrder} annotations as with the default implementation of
     * <code>getFieldOrder()</code> when no instance is available to query the order from JNA
     *
     * @throws RococoaException Order overridden in <code>getFieldOrder()</code> or not matching fields
     */
    @SuppressWarnings("unchecked")
    private static List<Field> collectStructFieldsByAnnotation(Class<? extends Structure> clas, Exception cause) {
        final List<String> names = new ArrayList<>();
        for (Class<?> c = clas; c != Structure.class; c = c.getSuperclass()) {
            try {
                c.getDeclaredMethod("getFieldOrder");
                throw new RococoaException(String.format("Field order of %s overridden by %s cannot be determined", clas, c), cause);
            } catch (NoSuchMethodException e) {
                // Default implementation
            }
            final Structure.FieldOrder order = c.getAnnotation(Structure.FieldOrder.class);
            if (order != null) {
                names.addAll(0, Arrays.asList(order.value()));
            }
        }
        final List<Field> fields = collectStructFields(clas, new ArrayList<>());
        if (names.isEmpty()) {
            if (fields.size() > 1) {
                logging.log(Level.WARNING, String.format("Assuming declaration order for fields of %s", clas), cause);
            }
            return fields;
        }
        final List<String> declared = new ArrayList<>();
        for (Field f : fields) {
            declared.add(f.getName());
        }
        if (names.size() != declared.size() || !new HashSet<>(names).equals(new HashSet<>(declared))) {
            // Rejected by JNA as well
            throw new RococoaException(String.format("Field order %s of %s not matching public fields %s", names, clas, declared), cause);
        }
        fields.sort(Comparator.comparingInt(f -> names.indexOf(f.getName())));
        return fields;
    }

    @SuppressWarnings("unchecked")
    private static List<Field> collectStructFields(Class<? extends Structure> clas, List<Field> list) {
        if (clas == Structure.class) {
            return list;
        }
        collectStructFields((Class<? extends Structure>) clas.getSuperclass(), list);
        for (Field f : clas.getDeclaredFields()) {
            final int modifiers = f.getModifiers();
            if (Modifier.isStatic(modifiers) || !Modifier.isPublic(modifiers)) {
                continue;
            }
            list.add(f);
        }
        return list;
    }

    @SuppressWarnings("unchecked")
    @Override
    public Object readArgumentFrom(NSInvocation invocation, int index, Class<?> type) {
        if (Structure.ByValue.class.isAssignableFrom(type)) {
            return readStructureByValue(invocation, index, (Class<? extends Structure>) type);
        } else {
            return readStructureByReference(invocation, index, (Class<? extends Structure>) type);
        }
    }

    @Override
    public Memory bufferForResult(Object methodCallResult) {
        if (methodCallResult instanceof Structure.ByValue) {
            return bufferForStructureByValue((Structure) methodCallResult);
        } else {
            return bufferForStructureByReference((Structure) methodCallResult);
        }
    }

    private Structure readStructureByValue(NSInvocation invocation, int index,
                                           Class<? extends Structure> type) {
        Structure result = newInstance(type);
        Memory buffer = new Memory(result.size());
        invocation.getArgument_atIndex(buffer, index);
        return copyBufferToStructure(buffer, result);
    }

    private Structure readStructureByReference(NSInvocation invocation, int index,
                                               Class<? extends Structure> type) {
        Memory buffer = new Memory(Native.POINTER_SIZE);
        invocation.getArgument_atIndex(buffer, index);
        Pointer pointerToResult = buffer.getPointer(0);
        Structure result = newInstance(type);
        return copyBufferToStructure(pointerToResult, result);
    }

    @SuppressWarnings("unchecked")
    private <T> T newInstance(Class<?> clas) {
        try {
            return (T) clas.newInstance();
        } catch (Exception e) {
            throw new RococoaException("Could not instantiate " + clas, e);
        }
    }

    private Structure copyBufferToStructure(Pointer buffer, Structure structure) {
        int byteCount = structure.size();
        memcpy(structure.getPointer(), buffer, byteCount);
        structure.read();
        return structure;
    }

    private Memory bufferForStructureByValue(Structure methodCallResult) {
        methodCallResult.write();
        int byteCount = methodCallResult.size();
        Memory buffer = new Memory(byteCount);
        memcpy(buffer, methodCallResult.getPointer(), byteCount);
        return buffer;
    }

    private Memory bufferForStructureByReference(Structure methodCallResult) {
        methodCallResult.write();
        Memory buffer = new Memory(Native.POINTER_SIZE);
        buffer.setPointer(0, methodCallResult.getPointer());
        return buffer;
    }

    private void memcpy(Pointer dest, Pointer src, int byteCount) {
        memcpyViaByteBuffer(dest, src, byteCount);
    }

    @SuppressWarnings("unused") // kept as naive implementation
    private void memcpyViaArray(Pointer dest, Pointer src, int byteCount) {
        byte[] structBytes = new byte[byteCount];
        src.read(0, structBytes, 0, byteCount);
        dest.write(0, structBytes, 0, byteCount);
    }

    private void memcpyViaByteBuffer(Pointer dest, Pointer src, int byteCount) {
        ByteBuffer destBuffer = dest.getByteBuffer(0, byteCount);
        ByteBuffer srcBuffer = src.getByteBuffer(0, byteCount);
        destBuffer.put(srcBuffer);
    }
}