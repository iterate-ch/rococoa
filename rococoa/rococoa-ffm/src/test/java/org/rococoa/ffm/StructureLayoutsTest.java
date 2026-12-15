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

import com.sun.jna.Structure;
import org.junit.Test;

import java.lang.foreign.MemoryLayout;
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
}
