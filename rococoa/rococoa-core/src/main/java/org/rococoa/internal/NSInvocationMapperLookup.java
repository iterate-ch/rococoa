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
import com.sun.jna.NativeLong;
import com.sun.jna.NativeMapped;
import com.sun.jna.Pointer;
import com.sun.jna.Structure;
import com.sun.jna.ptr.ByReference;
import org.rococoa.Foundation;
import org.rococoa.ID;
import org.rococoa.IDByReference;
import org.rococoa.ObjCObject;
import org.rococoa.ObjCObjectByReference;
import org.rococoa.Rococoa;
import org.rococoa.RococoaException;
import org.rococoa.Selector;
import org.rococoa.SelectorByReference;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Look up how to map from and from NSInvocation and Java objects.
 *
 * @author duncan
 */
public final class NSInvocationMapperLookup {
    private static final int NATIVE_POINTER_SIZE = Native.POINTER_SIZE;
    private static final int NATIVE_LONG_SIZE = Native.LONG_SIZE;

    private static final String NATIVE_LONG_ENCODING = NATIVE_LONG_SIZE == 4 ? "l" : "q";
    private static final String NSINTEGER_ENCODING = NATIVE_LONG_SIZE == 4 ? "i" : "q";
    private static final String NSUINTEGER_ENCODING = NATIVE_LONG_SIZE == 4 ? "I" : "Q";

    private static final Map<Class<?>, NSInvocationMapper> classToMapperLookup = new ConcurrentHashMap<>();

    private NSInvocationMapperLookup() {
        //
    }

    public static NSInvocationMapper mapperForType(Class<?> type) {
        // first check if we have a direct hit in the classToMapperLookup
        NSInvocationMapper directMatch = classToMapperLookup.get(type);
        if (directMatch != null) {
            return directMatch;
        }
        // Now if it is any subclass of NSObject, then the generic mapper will do
        if (OCOBJECT.type.isAssignableFrom(type)) {
            return OCOBJECT;
        }
        if (NATIVE_LONG.type.equals(type)) {
            return NATIVE_LONG;
        }
        // Subclasses of NativeLong such as NSInteger, NSUInteger or CFIndex
        if (NATIVE_LONG.type.isAssignableFrom(type)) {
            NSInvocationMapper result = new NativeLongSubclassMapper(type);
            addToLookup(result);
            return result;
        }
        // Other types mapping to a native primitive such as CGFloat
        if (NativeMapped.class.isAssignableFrom(type)) {
            NSInvocationMapper result = NativeMappedMapper.forType(type);
            if (result != null) {
                addToLookup(result);
                return result;
            }
        }
        // finally if it's a structure (that wasn't found in classToMapperLookup)
        // create a mapper for the actual type and add it for next time
        if (Structure.class.isAssignableFrom(type)) {
            NSInvocationStructureMapper result = new NSInvocationStructureMapper(type);
            addToLookup(result);
            return result;
        }
        return null;
    }

    public static String stringForType(Class<?> type) {
        return mapperForType(type).typeString();
    }

    static {
        addToLookup(new NSInvocationMapper("v", void.class) {
            @Override
            public Object readFrom(Memory buffer, Class<?> type) {
                throw new IllegalStateException("Should not have to read void");
            }

            @Override
            public Memory bufferForResult(Object methodCallResult) {
                return new Memory(0);
            }
        });
        addToLookup(new NSInvocationMapper("c", boolean.class) {
            // Cocoa BOOL is defined as signed char
            @Override
            public Object readFrom(Memory buffer, Class<?> type) {
                byte character = buffer.getByte(0);
                return character == 0 ? java.lang.Boolean.FALSE : java.lang.Boolean.TRUE;
            }

            @Override
            public Memory bufferForResult(Object methodCallResult) {
                Memory result = new Memory(1);
                result.setByte(0, ((Boolean) methodCallResult) ? (byte) 1 : (byte) 0);
                return result;
            }
        });
        addToLookup(new NSInvocationMapper("c", byte.class) {
            @Override
            public Object readFrom(Memory buffer, Class<?> type) {
                return buffer.getByte(0);
            }

            @Override
            public Memory bufferForResult(Object methodCallResult) {
                Memory result = new Memory(1);
                result.setByte(0, ((Byte) methodCallResult).byteValue());
                return result;
            }
        });
        addToLookup(new NSInvocationMapper("s", char.class) {
            @Override
            public Object readFrom(Memory buffer, Class<?> type) {
                throw new UnsupportedOperationException("Don't yet support char, while I think what to do");
                // TODO - think what to do
            }

            @Override
            public Memory bufferForResult(Object methodCallResult) {
                throw new UnsupportedOperationException("Don't yet support char, while I think what to do");
                // TODO - think what to do
            }
        });
        addToLookup(new NSInvocationMapper("s", short.class) {
            @Override
            public Object readFrom(Memory buffer, Class<?> type) {
                return buffer.getShort(0);
            }

            @Override
            public Memory bufferForResult(Object methodCallResult) {
                Memory result = new Memory(2);
                result.setShort(0, ((Short) methodCallResult));
                return result;
            }
        });
        addToLookup(new NSInvocationMapper("i", int.class) {
            @Override
            public Object readFrom(Memory buffer, Class<?> type) {
                return buffer.getInt(0);
            }

            @Override
            public Memory bufferForResult(Object methodCallResult) {
                Memory result = new Memory(4);
                result.setInt(0, ((Integer) methodCallResult));
                return result;
            }
        });
        addToLookup(new NSInvocationMapper("q", long.class) {
            @Override
            public Object readFrom(Memory buffer, Class<?> type) {
                return buffer.getLong(0);
            }

            @Override
            public Memory bufferForResult(Object methodCallResult) {
                Memory result = new Memory(8);
                result.setLong(0, (Long) methodCallResult);
                return result;
            }

            ;
        });
        addToLookup(new NSInvocationMapper("f", float.class) {
            @Override
            public Object readFrom(Memory buffer, Class<?> type) {
                return buffer.getFloat(0);
            }

            @Override
            public Memory bufferForResult(Object methodCallResult) {
                Memory result = new Memory(4);
                result.setFloat(0, ((Float) methodCallResult));
                return result;
            }
        });
        addToLookup(new NSInvocationMapper("d", double.class) {
            @Override
            public Object readFrom(Memory buffer, Class<?> type) {
                return buffer.getDouble(0);
            }

            @Override
            public Memory bufferForResult(Object methodCallResult) {
                Memory result = new Memory(8);
                result.setDouble(0, ((Double) methodCallResult));
                return result;
            }
        });
        addToLookup(new NSInvocationMapper("@", ID.class) {
            @Override
            public Object readFrom(Memory buffer, Class<?> type) {
                ID id = ID.fromLong(buffer.getNativeLong(0).longValue());
                if (id.isNull()) {
                    return null;
                }
                return id;
            }

            @Override
            public Memory bufferForResult(Object methodCallResult) {
                Memory result = new Memory(NATIVE_POINTER_SIZE);
                result.setNativeLong(0, ((ID) methodCallResult));
                return result;
            }
        });
        addToLookup(new NSInvocationMapper("@", String.class) {
            @Override
            public Object readFrom(Memory buffer, Class<?> type) {
                ID id = ID.fromLong(buffer.getNativeLong(0).longValue());
                if (id.isNull()) {
                    return null;
                }
                return Foundation.toString(id);
            }

            @Override
            public Memory bufferForResult(Object methodCallResult) {
                Memory buffer = new Memory(NATIVE_POINTER_SIZE);
                ID idString = Foundation.cfString((String) methodCallResult);
                Foundation.sendReturnsID(idString, "autorelease");
                buffer.setNativeLong(0, idString);
                return buffer;
            }
        });
        addToLookup(new NSInvocationMapper(":", Selector.class) {
            @Override
            public Object readFrom(Memory buffer, Class<?> type) {
                return Foundation.selector(buffer.getNativeLong(0));
            }

            @Override
            public Memory bufferForResult(Object methodCallResult) {
                Memory result = new Memory(NATIVE_POINTER_SIZE);
                result.setNativeLong(0, ((Selector) methodCallResult));
                return result;
            }
        });
        addToLookup(new NSInvocationMapper("^v", Pointer.class) {
            @Override
            public Object readFrom(Memory buffer, Class<?> type) {
                return buffer.getPointer(0);
            }

            @Override
            public Memory bufferForResult(Object methodCallResult) {
                Memory result = new Memory(NATIVE_POINTER_SIZE);
                result.setPointer(0, ((Pointer) methodCallResult));
                return result;
            }
        });
        // Out parameters. The Java argument is backed by the native memory passed by the caller
        // such that values set in the Java method are visible to the caller.
        addToLookup(new ByReferenceMapper("^@", IDByReference.class) {
            @Override
            protected ByReference referenceFor(Pointer pointer) {
                IDByReference reference = new IDByReference();
                reference.setPointer(pointer);
                return reference;
            }
        });
        addToLookup(new ByReferenceMapper("^@", ObjCObjectByReference.class) {
            @Override
            protected ByReference referenceFor(Pointer pointer) {
                ObjCObjectByReference reference = new ObjCObjectByReference();
                // Out parameter only. The initial value is not read as callers are not required to initialize
                // the memory pointed to. Value set in Java method is written back in OCInvocationCallbacks
                reference.setPointer(pointer);
                return reference;
            }
        });
        addToLookup(new ByReferenceMapper("^:", SelectorByReference.class) {
            @Override
            protected ByReference referenceFor(Pointer pointer) {
                SelectorByReference reference = new SelectorByReference();
                reference.setPointer(pointer);
                return reference;
            }
        });
    }

    static final NSInvocationMapper OCOBJECT = new NSInvocationMapper("@", ObjCObject.class) {
        @SuppressWarnings("unchecked")
        @Override
        public Object readFrom(Memory buffer, Class<?> type) {
            ID id = ID.fromLong(buffer.getNativeLong(0).longValue());
            if (id.isNull()) {
                return null;
            }
            return Rococoa.wrap(id, (Class<? extends ObjCObject>) type);
        }

        @Override
        public Memory bufferForResult(Object methodCallResult) {
            Memory buffer = new Memory(NATIVE_POINTER_SIZE);
            buffer.setNativeLong(0, ((ObjCObject) methodCallResult).id());
            return buffer;
        }
    };

    static final NSInvocationMapper NATIVE_LONG = new NSInvocationMapper(NATIVE_LONG_ENCODING, NativeLong.class) {
        @Override
        public Object readFrom(Memory buffer, Class<?> type) {
            return buffer.getNativeLong(0);
        }

        @Override
        public Memory bufferForResult(Object methodCallResult) {
            Memory result = new Memory(NATIVE_LONG_SIZE);
            result.setNativeLong(0, ((NativeLong) methodCallResult));
            return result;
        }
    };

    /**
     * Maps a pointer argument to a {@link ByReference} backed by the native memory pointed to.
     */
    private abstract static class ByReferenceMapper extends NSInvocationMapper {
        ByReferenceMapper(String typeString, Class<? extends ByReference> type) {
            super(typeString, type);
        }

        @Override
        public Object readFrom(Memory buffer, Class<?> type) {
            Pointer pointer = buffer.getPointer(0);
            if (pointer == null) {
                return null;
            }
            return referenceFor(pointer);
        }

        protected abstract ByReference referenceFor(Pointer pointer);

        @Override
        public Memory bufferForResult(Object methodCallResult) {
            throw new UnsupportedOperationException(String.format("Cannot return %s", type));
        }
    }

    /**
     * Maps any subclass of {@link NativeLong} (such as NSInteger, NSUInteger or CFIndex) by
     * instantiating the requested type, so that mappings need not be known to rococoa-core.
     */
    private static class NativeLongSubclassMapper extends NSInvocationMapper {
        NativeLongSubclassMapper(Class<?> type) {
            super(encodingFor(type), type);
        }

        private static String encodingFor(Class<?> type) {
            return "NSUInteger".equals(type.getSimpleName()) ? NSUINTEGER_ENCODING : NSINTEGER_ENCODING;
        }

        @Override
        public Object readFrom(Memory buffer, Class<?> type) {
            NativeLong result = (NativeLong) newInstance(type);
            result.setValue(buffer.getNativeLong(0).longValue());
            return result;
        }

        @Override
        public Memory bufferForResult(Object methodCallResult) {
            Memory result = new Memory(NATIVE_LONG_SIZE);
            result.setNativeLong(0, ((NativeLong) methodCallResult));
            return result;
        }
    }

    /**
     * Maps {@link NativeMapped} types (such as CGFloat) with a native type of float, double,
     * int or long using {@link NativeMapped#toNative()} and {@link NativeMapped#fromNative}.
     */
    private static class NativeMappedMapper extends NSInvocationMapper {
        private final Class<?> nativeType;
        private final int size;

        private NativeMappedMapper(String typeString, Class<?> type, Class<?> nativeType, int size) {
            super(typeString, type);
            this.nativeType = nativeType;
            this.size = size;
        }

        static NativeMappedMapper forType(Class<?> type) {
            Class<?> nativeType = ((NativeMapped) newInstance(type)).nativeType();
            if (nativeType == Float.class || nativeType == float.class) {
                return new NativeMappedMapper("f", type, Float.class, 4);
            }
            if (nativeType == Double.class || nativeType == double.class) {
                return new NativeMappedMapper("d", type, Double.class, 8);
            }
            if (nativeType == Integer.class || nativeType == int.class) {
                return new NativeMappedMapper("i", type, Integer.class, 4);
            }
            if (nativeType == Long.class || nativeType == long.class) {
                return new NativeMappedMapper("q", type, Long.class, 8);
            }
            return null;
        }

        @Override
        public Object readFrom(Memory buffer, Class<?> type) {
            final Object value;
            if (nativeType == Float.class) {
                value = buffer.getFloat(0);
            }
            else if (nativeType == Double.class) {
                value = buffer.getDouble(0);
            }
            else if (nativeType == Integer.class) {
                value = buffer.getInt(0);
            }
            else {
                value = buffer.getLong(0);
            }
            return ((NativeMapped) newInstance(type)).fromNative(value, null);
        }

        @Override
        public Memory bufferForResult(Object methodCallResult) {
            Object value = ((NativeMapped) methodCallResult).toNative();
            Memory result = new Memory(size);
            if (nativeType == Float.class) {
                result.setFloat(0, ((Number) value).floatValue());
            }
            else if (nativeType == Double.class) {
                result.setDouble(0, ((Number) value).doubleValue());
            }
            else if (nativeType == Integer.class) {
                result.setInt(0, ((Number) value).intValue());
            }
            else {
                result.setLong(0, ((Number) value).longValue());
            }
            return result;
        }
    }

    private static Object newInstance(Class<?> type) {
        try {
            return type.getDeclaredConstructor().newInstance();
        }
        catch (ReflectiveOperationException e) {
            throw new RococoaException("Could not instantiate " + type, e);
        }
    }

    private static void addToLookup(NSInvocationMapper mapper) {
        Class<?> type = mapper.type;
        classToMapperLookup.put(type, mapper);
        if (type.isPrimitive() && type != void.class) {
            classToMapperLookup.put(boxTypeFor(type), mapper);
        }
    }

    private static Class<?> boxTypeFor(Class<?> type) {
        if (type == void.class) {
            return null;
        }
        if (type == boolean.class) {
            return Boolean.class;
        }
        if (type == byte.class) {
            return Byte.class;
        }
        if (type == short.class) {
            return Short.class;
        }
        if (type == char.class) {
            return Character.class;
        }
        if (type == int.class) {
            return Integer.class;
        }
        if (type == long.class) {
            return Long.class;
        }
        if (type == float.class) {
            return Float.class;
        }
        if (type == double.class) {
            return Double.class;
        }
        throw new IllegalArgumentException("Not a primitive class " + type);
    }
}
