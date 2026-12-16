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

import com.sun.jna.NativeLong;
import com.sun.jna.Pointer;
import com.sun.jna.Structure;
import org.junit.Test;

import java.lang.foreign.MemoryLayout;
import java.lang.foreign.PaddingLayout;
import java.lang.foreign.SequenceLayout;
import java.lang.foreign.StructLayout;
import java.lang.foreign.ValueLayout;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.*;

public class StructureLayoutsTest {

    public static class FloatPair extends Structure {
        public float a;
        public float b;

        @Override
        protected List<String> getFieldOrder() {
            return Arrays.asList("a", "b");
        }

        public static class ByReference extends FloatPair implements Structure.ByReference {
        }
    }

    public static class Inlined extends Structure implements Structure.ByValue {
        public FloatPair pair = new FloatPair();

        @Override
        protected List<String> getFieldOrder() {
            return Arrays.asList("pair");
        }
    }

    public static class Referenced extends Structure implements Structure.ByValue {
        public FloatPair.ByReference pair;

        @Override
        protected List<String> getFieldOrder() {
            return Arrays.asList("pair");
        }
    }

    @Test
    public void testNestedStructureInlined() {
        final StructLayout layout = StructureLayouts.layout(Inlined.class);
        assertNotNull(layout);
        assertEquals(8, layout.byteSize());
        final MemoryLayout member = layout.memberLayouts().get(0);
        assertTrue(member instanceof StructLayout);
    }

    @Test
    public void testNestedStructureByReferenceIsPointer() {
        final StructLayout layout = StructureLayouts.layout(Referenced.class);
        assertNotNull(layout);
        assertEquals(8, layout.byteSize());
        assertEquals(ValueLayout.JAVA_LONG.withName("pair"), layout.memberLayouts().get(0));
    }

    public static class Primitives extends Structure implements Structure.ByValue {
        public byte b;
        public short s;
        public char c;
        public int i;
        public boolean z;
        public long j;
        public float f;
        public double d;
        public Pointer pointer;
        public NativeLong nativeLong;

        @Override
        protected List<String> getFieldOrder() {
            return Arrays.asList("b", "s", "c", "i", "z", "j", "f", "d", "pointer", "nativeLong");
        }
    }

    @Test
    public void testPrimitives() {
        final StructLayout layout = StructureLayouts.layout(Primitives.class);
        assertNotNull(layout);
        assertEquals(new Primitives().size(), layout.byteSize());
        assertEquals(ValueLayout.JAVA_BYTE.withName("b"), layout.select(MemoryLayout.PathElement.groupElement("b")));
        assertEquals(ValueLayout.JAVA_SHORT.withName("s"), layout.select(MemoryLayout.PathElement.groupElement("s")));
        // wchar_t
        assertEquals(ValueLayout.JAVA_INT.withName("c"), layout.select(MemoryLayout.PathElement.groupElement("c")));
        assertEquals(ValueLayout.JAVA_INT.withName("i"), layout.select(MemoryLayout.PathElement.groupElement("i")));
        assertEquals(ValueLayout.JAVA_INT.withName("z"), layout.select(MemoryLayout.PathElement.groupElement("z")));
        assertEquals(ValueLayout.JAVA_LONG.withName("j"), layout.select(MemoryLayout.PathElement.groupElement("j")));
        assertEquals(ValueLayout.JAVA_FLOAT.withName("f"), layout.select(MemoryLayout.PathElement.groupElement("f")));
        assertEquals(ValueLayout.JAVA_DOUBLE.withName("d"), layout.select(MemoryLayout.PathElement.groupElement("d")));
        assertEquals(ValueLayout.JAVA_LONG.withName("pointer"), layout.select(MemoryLayout.PathElement.groupElement("pointer")));
        assertEquals(ValueLayout.JAVA_LONG.withName("nativeLong"), layout.select(MemoryLayout.PathElement.groupElement("nativeLong")));
    }

    public static class Padded extends Structure implements Structure.ByValue {
        public byte a;
        public int b;
        public short c;

        @Override
        protected List<String> getFieldOrder() {
            return Arrays.asList("a", "b", "c");
        }
    }

    @Test
    public void testPadding() {
        final StructLayout layout = StructureLayouts.layout(Padded.class);
        assertNotNull(layout);
        assertEquals(12, layout.byteSize());
        assertEquals(4, layout.byteAlignment());
        // Padding after a and at end
        assertTrue(layout.memberLayouts().get(1) instanceof PaddingLayout);
        assertTrue(layout.memberLayouts().get(4) instanceof PaddingLayout);
        assertEquals(4, layout.byteOffset(MemoryLayout.PathElement.groupElement("b")));
    }

    public static class ArrayFields extends Structure implements Structure.ByValue {
        public int[] values = new int[3];
        public FloatPair[] pairs = (FloatPair[]) new FloatPair().toArray(2);

        @Override
        protected List<String> getFieldOrder() {
            return Arrays.asList("values", "pairs");
        }
    }

    @Test
    public void testArrays() {
        final StructLayout layout = StructureLayouts.layout(ArrayFields.class);
        assertNotNull(layout);
        assertEquals(28, layout.byteSize());
        final SequenceLayout values = (SequenceLayout) layout.select(MemoryLayout.PathElement.groupElement("values"));
        assertEquals(3, values.elementCount());
        assertEquals(ValueLayout.JAVA_INT, values.elementLayout());
        final SequenceLayout pairs = (SequenceLayout) layout.select(MemoryLayout.PathElement.groupElement("pairs"));
        assertEquals(2, pairs.elementCount());
        assertTrue(pairs.elementLayout() instanceof StructLayout);
    }

    public static class Strings extends Structure implements Structure.ByValue {
        public String name;

        @Override
        protected List<String> getFieldOrder() {
            return Arrays.asList("name");
        }
    }

    public static class StringArray extends Structure implements Structure.ByValue {
        public String[] names = new String[2];

        @Override
        protected List<String> getFieldOrder() {
            return Arrays.asList("names");
        }
    }

    public static class NestedNotSupported extends Structure implements Structure.ByValue {
        public Strings nested = new Strings();

        @Override
        protected List<String> getFieldOrder() {
            return Arrays.asList("nested");
        }
    }

    public static class NoDefaultConstructor extends Structure implements Structure.ByValue {
        public int value;

        public NoDefaultConstructor(final int value) {
            this.value = value;
        }

        @Override
        protected List<String> getFieldOrder() {
            return Arrays.asList("value");
        }
    }

    @Test
    public void testNotSupported() {
        // Pointer to C string
        assertNull(StructureLayouts.layout(Strings.class));
        assertNull(StructureLayouts.layout(StringArray.class));
        assertNull(StructureLayouts.layout(NestedNotSupported.class));
        assertNull(StructureLayouts.layout(NoDefaultConstructor.class));
        assertNull(StructureLayouts.newInstance(NoDefaultConstructor.class));
    }

    public static class Boxed extends Structure implements Structure.ByValue {
        public Byte b;
        public Short s;
        public Character c;
        public Integer i;
        public Boolean z;
        public Long j;
        public Float f;
        public Double d;

        @Override
        protected List<String> getFieldOrder() {
            return Arrays.asList("b", "s", "c", "i", "z", "j", "f", "d");
        }
    }

    @Test
    public void testBoxed() {
        final StructLayout layout = StructureLayouts.layout(Boxed.class);
        assertNotNull(layout);
        assertEquals(new Boxed().size(), layout.byteSize());
    }

    public static class NullElements extends Structure implements Structure.ByValue {
        public FloatPair[] pairs = new FloatPair[2];

        @Override
        protected List<String> getFieldOrder() {
            return Arrays.asList("pairs");
        }
    }

    @Test
    public void testArrayOfStructuresNotInitialized() {
        final StructLayout layout = StructureLayouts.layout(NullElements.class);
        assertNotNull(layout);
        assertEquals(16, layout.byteSize());
    }

    public static class Packed extends Structure implements Structure.ByValue {
        public byte a;
        public int b;

        public Packed() {
            super(ALIGN_NONE);
        }

        @Override
        protected List<String> getFieldOrder() {
            return Arrays.asList("a", "b");
        }
    }

    @Test
    public void testPackedNotSupported() {
        // Size differs from natural alignment
        assertNull(StructureLayouts.layout(Packed.class));
    }
}
