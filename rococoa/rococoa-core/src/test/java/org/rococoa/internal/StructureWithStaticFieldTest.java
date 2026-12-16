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

package org.rococoa.internal;

import com.sun.jna.Structure;
import org.junit.Test;
import org.rococoa.Foundation;
import org.rococoa.ObjCObject;
import org.rococoa.Rococoa;
import org.rococoa.test.RococoaTestCase;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;

/**
 * Structures declaring static fields (constants or fields injected by instrumentation such as JaCoCo's
 * {@code $jacocoData}) must remain mappable for methods implemented in Java.
 */
public class StructureWithStaticFieldTest extends RococoaTestCase {

    public static class StructWithConstant extends Structure {
        public static final int CONSTANT = 7;
        private static final Object IGNORED = new Object();

        public int anInt;
        public double aDouble;

        public StructWithConstant() {
        }

        public StructWithConstant(int anInt, double aDouble) {
            this.anInt = anInt;
            this.aDouble = aDouble;
        }

        public static class ByValue extends StructWithConstant implements Structure.ByValue {
            public ByValue() {
            }

            public ByValue(int anInt, double aDouble) {
                super(anInt, aDouble);
            }
        }

        @Override
        protected List<String> getFieldOrder() {
            return Arrays.asList("anInt", "aDouble");
        }
    }

    public static class Implementation {
        public StructWithConstant.ByValue increment(StructWithConstant.ByValue value) {
            return new StructWithConstant.ByValue(value.anInt + StructWithConstant.CONSTANT, value.aDouble * 2);
        }
    }

    @Test
    public void testEncodingIgnoresStaticFields() {
        assertEquals("{ByValue=id}", NSInvocationMapperLookup.stringForType(StructWithConstant.ByValue.class));
        assertEquals("^{StructWithConstant=id}", NSInvocationMapperLookup.stringForType(StructWithConstant.class));
    }

    @Test
    public void testFieldsInJnaOrder() {
        final List<Field> fields = NSInvocationStructureMapper.collectStructFields(StructWithConstant.ByValue.class);
        assertEquals(2, fields.size());
        assertEquals("anInt", fields.get(0).getName());
        assertEquals("aDouble", fields.get(1).getName());
    }

    @Test
    public void testPassAndReturnStructureToProxiedJavaMethod() {
        final ObjCObject proxy = Rococoa.proxy(new Implementation());
        final StructWithConstant.ByValue result = Foundation.send(proxy.id(), "increment:",
                StructWithConstant.ByValue.class, new StructWithConstant.ByValue(35, 1.5));
        assertEquals(42, result.anInt);
        assertEquals(3.0, result.aDouble, 0);
    }
}
