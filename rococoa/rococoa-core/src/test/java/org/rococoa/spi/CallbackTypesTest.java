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

package org.rococoa.spi;

import com.sun.jna.FromNativeContext;
import com.sun.jna.Memory;
import com.sun.jna.NativeLong;
import com.sun.jna.NativeMapped;
import com.sun.jna.Pointer;
import org.junit.Test;
import org.rococoa.Foundation;
import org.rococoa.ID;
import org.rococoa.IDByReference;
import org.rococoa.ObjCObject;
import org.rococoa.ObjCObjectByReference;
import org.rococoa.Rococoa;
import org.rococoa.Selector;
import org.rococoa.SelectorByReference;
import org.rococoa.test.RococoaTestCase;

import static org.junit.Assert.*;
import static org.rococoa.spi.CallbackTypes.UNSUPPORTED;

public class CallbackTypesTest extends RococoaTestCase {

    /**
     * Maps to a native number of type
     */
    public abstract static class Mapped implements NativeMapped {
        Number value;

        @Override
        public Object fromNative(final Object nativeValue, final FromNativeContext context) {
            final Mapped result = newInstance();
            result.value = (Number) nativeValue;
            return result;
        }

        @Override
        public Object toNative() {
            return value;
        }

        abstract Mapped newInstance();
    }

    public static class FloatMapped extends Mapped {
        @Override
        public Class<?> nativeType() {
            return Float.class;
        }

        @Override
        Mapped newInstance() {
            return new FloatMapped();
        }
    }

    public static class DoubleMapped extends Mapped {
        @Override
        public Class<?> nativeType() {
            return double.class;
        }

        @Override
        Mapped newInstance() {
            return new DoubleMapped();
        }
    }

    public static class IntMapped extends Mapped {
        @Override
        public Class<?> nativeType() {
            return int.class;
        }

        @Override
        Mapped newInstance() {
            return new IntMapped();
        }
    }

    public static class LongMapped extends Mapped {
        @Override
        public Class<?> nativeType() {
            return Long.class;
        }

        @Override
        Mapped newInstance() {
            return new LongMapped();
        }
    }

    /**
     * Maps to native type given by subclass
     */
    public abstract static class TypeMapped extends Mapped {
        private final Class<?> type;

        TypeMapped(final Class<?> type) {
            this.type = type;
        }

        @Override
        public Class<?> nativeType() {
            return type;
        }

        @Override
        Mapped newInstance() {
            throw new UnsupportedOperationException();
        }
    }

    public static class PrimitiveFloatMapped extends TypeMapped {
        public PrimitiveFloatMapped() {
            super(float.class);
        }
    }

    public static class BoxedDoubleMapped extends TypeMapped {
        public BoxedDoubleMapped() {
            super(Double.class);
        }
    }

    public static class BoxedIntegerMapped extends TypeMapped {
        public BoxedIntegerMapped() {
            super(Integer.class);
        }
    }

    public static class PrimitiveLongMapped extends TypeMapped {
        public PrimitiveLongMapped() {
            super(long.class);
        }
    }

    public static class ShortMapped extends Mapped {
        @Override
        public Class<?> nativeType() {
            return short.class;
        }

        @Override
        Mapped newInstance() {
            return new ShortMapped();
        }
    }

    public enum Mode implements NativeMapped {
        on;

        @Override
        public Object fromNative(final Object nativeValue, final FromNativeContext context) {
            return on;
        }

        @Override
        public Object toNative() {
            return 0;
        }

        @Override
        public Class<?> nativeType() {
            return Integer.class;
        }
    }

    public static class Count extends NativeLong {
    }

    @Test
    public void testKind() {
        assertEquals('V', CallbackTypes.kind(void.class, true));
        assertEquals(UNSUPPORTED, CallbackTypes.kind(void.class, false));
        for (Class<?> type : new Class<?>[]{boolean.class, Boolean.class, byte.class, Byte.class}) {
            assertEquals('B', CallbackTypes.kind(type, false));
        }
        assertEquals('S', CallbackTypes.kind(short.class, false));
        assertEquals('S', CallbackTypes.kind(Short.class, false));
        assertEquals('I', CallbackTypes.kind(int.class, false));
        assertEquals('I', CallbackTypes.kind(Integer.class, false));
        assertEquals('J', CallbackTypes.kind(long.class, false));
        assertEquals('J', CallbackTypes.kind(Long.class, false));
        assertEquals('F', CallbackTypes.kind(float.class, false));
        assertEquals('F', CallbackTypes.kind(Float.class, false));
        assertEquals('D', CallbackTypes.kind(double.class, false));
        assertEquals('D', CallbackTypes.kind(Double.class, false));
        for (Class<?> type : new Class<?>[]{String.class, ObjCObject.class, Pointer.class, NativeLong.class, ID.class, Selector.class, Count.class}) {
            assertEquals('J', CallbackTypes.kind(type, true));
        }
        for (Class<?> type : new Class<?>[]{IDByReference.class, ObjCObjectByReference.class, SelectorByReference.class}) {
            assertEquals('J', CallbackTypes.kind(type, false));
            assertEquals(UNSUPPORTED, CallbackTypes.kind(type, true));
        }
        assertEquals('F', CallbackTypes.kind(FloatMapped.class, false));
        assertEquals('D', CallbackTypes.kind(DoubleMapped.class, false));
        assertEquals('I', CallbackTypes.kind(IntMapped.class, false));
        assertEquals('J', CallbackTypes.kind(LongMapped.class, false));
        assertEquals('F', CallbackTypes.kind(PrimitiveFloatMapped.class, false));
        assertEquals('D', CallbackTypes.kind(BoxedDoubleMapped.class, false));
        assertEquals('I', CallbackTypes.kind(BoxedIntegerMapped.class, false));
        assertEquals('J', CallbackTypes.kind(PrimitiveLongMapped.class, false));
        assertEquals(UNSUPPORTED, CallbackTypes.kind(ShortMapped.class, false));
        // No default constructor
        assertEquals(UNSUPPORTED, CallbackTypes.kind(Mode.class, false));
        assertEquals(UNSUPPORTED, CallbackTypes.kind(char.class, false));
        assertEquals(UNSUPPORTED, CallbackTypes.kind(Object.class, false));
    }

    @Test
    public void testToJava() {
        assertEquals(true, CallbackTypes.toJava(boolean.class, (byte) 1));
        assertEquals(false, CallbackTypes.toJava(Boolean.class, (byte) 0));
        assertEquals(5, CallbackTypes.toJava(int.class, 5));
        assertEquals(5, CallbackTypes.toJava(Integer.class, 5));
        assertEquals(1.5f, ((FloatMapped) CallbackTypes.toJava(FloatMapped.class, 1.5f)).value);
        // Selector not dereferenced
        assertNull(CallbackTypes.toJava(Selector.class, 0L));
        final Selector selector = Foundation.selector("description");
        assertEquals("description", ((Selector) CallbackTypes.toJava(Selector.class, selector.longValue())).getName());
        assertEquals(new NativeLong(7), CallbackTypes.toJava(NativeLong.class, 7L));
        assertNull(CallbackTypes.toJava(ID.class, 0L));
        assertEquals(ID.fromLong(5), CallbackTypes.toJava(ID.class, 5L));
        final Count count = (Count) CallbackTypes.toJava(Count.class, 0L);
        assertEquals(0, count.longValue());
        assertNull(CallbackTypes.toJava(String.class, 0L));
        assertNull(CallbackTypes.toJava(ObjCObject.class, 0L));
        final ID string = Foundation.cfString("Hello");
        try {
            assertEquals("Hello", CallbackTypes.toJava(String.class, string.longValue()));
            assertEquals(string, ((ObjCObject) CallbackTypes.toJava(ObjCObject.class, string.longValue())).id());
        }
        finally {
            Foundation.cfRelease(string);
        }
        assertEquals(new Pointer(8), CallbackTypes.toJava(Pointer.class, 8L));
        final Memory memory = new Memory(8);
        memory.setLong(0, 42);
        final IDByReference reference = (IDByReference) CallbackTypes.toJava(IDByReference.class, Pointer.nativeValue(memory));
        assertEquals(42, reference.getValue().longValue());
        assertThrows(IllegalArgumentException.class, () -> CallbackTypes.toJava(Memory.class, 1L));
    }

    @Test
    public void testToNative() {
        assertNull(CallbackTypes.toNative(void.class, 'V', null));
        assertEquals(0, CallbackTypes.toNative(int.class, 'I', null));
        assertEquals((byte) 1, CallbackTypes.toNative(boolean.class, 'B', true));
        assertEquals((byte) 0, CallbackTypes.toNative(Boolean.class, 'B', false));
        assertEquals(5, CallbackTypes.toNative(int.class, 'I', 5));
        assertEquals(5L, CallbackTypes.toNative(Long.class, 'J', 5L));
        final long string = (Long) CallbackTypes.toNative(String.class, 'J', "Hello");
        assertEquals("Hello", Foundation.toString(ID.fromLong(string)));
        final ID id = Foundation.cfString("Hello");
        try {
            assertEquals(id.longValue(), CallbackTypes.toNative(ObjCObject.class, 'J', Rococoa.wrap(id, ObjCObject.class)));
        }
        finally {
            Foundation.cfRelease(id);
        }
        assertEquals(8L, CallbackTypes.toNative(Pointer.class, 'J', new Pointer(8)));
        assertEquals(7L, CallbackTypes.toNative(NativeLong.class, 'J', new NativeLong(7)));
        assertEquals(1.5f, CallbackTypes.toNative(FloatMapped.class, 'F', mapped(new FloatMapped(), 1.5d)));
        assertEquals(1.5d, CallbackTypes.toNative(DoubleMapped.class, 'D', mapped(new DoubleMapped(), 1.5f)));
        assertEquals(3, CallbackTypes.toNative(IntMapped.class, 'I', mapped(new IntMapped(), 3L)));
        assertEquals(3L, CallbackTypes.toNative(LongMapped.class, 'J', mapped(new LongMapped(), 3)));
    }

    private static Mapped mapped(final Mapped mapped, final Number value) {
        mapped.value = value;
        return mapped;
    }

    @Test
    public void testZero() {
        assertEquals((byte) 0, CallbackTypes.zero('B'));
        assertEquals((short) 0, CallbackTypes.zero('S'));
        assertEquals(0, CallbackTypes.zero('I'));
        assertEquals(0L, CallbackTypes.zero('J'));
        assertEquals(0f, CallbackTypes.zero('F'));
        assertEquals(0d, CallbackTypes.zero('D'));
        assertNull(CallbackTypes.zero('V'));
    }
}
