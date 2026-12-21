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

import com.sun.jna.FromNativeContext;
import com.sun.jna.NativeMapped;
import com.sun.jna.Structure;
import org.junit.Test;
import org.rococoa.Foundation;
import org.rococoa.ObjCObject;
import org.rococoa.Rococoa;
import org.rococoa.RococoaException;
import org.rococoa.test.RococoaTestCase;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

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

    public static class Reordered extends Structure implements Structure.ByValue {
        public double second;
        public int first;

        @Override
        protected List<String> getFieldOrder() {
            return Arrays.asList("first", "second");
        }
    }

    public static class MissingField extends Structure implements Structure.ByValue {
        public int first;
        public int second;

        @Override
        protected List<String> getFieldOrder() {
            return Arrays.asList("first");
        }
    }

    public static class Base extends Structure {
        public int base;
        int notPublic;

        public Base(int base) {
            this.base = base;
        }

        @Override
        protected List<String> getFieldOrder() {
            return Arrays.asList("base");
        }
    }

    /**
     * No default constructor
     */
    public static class Derived extends Base {
        public static int STATIC;
        public double derived;

        public Derived(int base) {
            super(base);
        }

        @Override
        protected List<String> getFieldOrder() {
            return Arrays.asList("base", "derived");
        }
    }

    @Structure.FieldOrder({"first", "second"})
    public static class Annotated extends Structure {
        public double second;
        public int first;

        public Annotated(int first) {
            this.first = first;
        }
    }

    public static class Inner extends Structure {
        public double x;
        public double y;

        public Inner() {
        }

        public Inner(double x, double y) {
            this.x = x;
            this.y = y;
        }

        public static class ByReference extends Inner implements Structure.ByReference {
        }

        @Override
        protected List<String> getFieldOrder() {
            return Arrays.asList("x", "y");
        }
    }

    public static class Outer extends Structure implements Structure.ByValue {
        public int tag;
        public Inner inner = new Inner();
        public Inner.ByReference reference;

        public Outer() {
        }

        public Outer(int tag, Inner inner) {
            this.tag = tag;
            this.inner = inner;
        }

        @Override
        protected List<String> getFieldOrder() {
            return Arrays.asList("tag", "inner", "reference");
        }
    }

    /**
     * Order from <code>getFieldOrder()</code> without default constructor
     */
    public static class ReorderedWithoutDefaultConstructor extends Structure implements Structure.ByValue {
        public double second;
        public int first;

        public ReorderedWithoutDefaultConstructor(int first) {
            this.first = first;
        }

        @Override
        protected List<String> getFieldOrder() {
            return Arrays.asList("first", "second");
        }
    }

    /**
     * Public field not listed in field order
     */
    @Structure.FieldOrder({"a", "b"})
    public static class Unlisted extends Structure {
        public int a;
        public int b;
        public double c;

        public Unlisted(int a) {
            this.a = a;
        }
    }

    @Structure.FieldOrder({"value", "next"})
    public static class Node extends Structure {
        public int value;
        public Node.ByReference next;

        public static class ByReference extends Node implements Structure.ByReference {
        }
    }

    @Structure.FieldOrder({"data", "length"})
    public static class WithArray extends Structure implements Structure.ByValue {
        public byte[] data = new byte[4];
        public int length;
    }

    @Structure.FieldOrder({"data"})
    public static class WithArrayWithoutDefaultConstructor extends Structure {
        public byte[] data;

        public WithArrayWithoutDefaultConstructor(int length) {
            data = new byte[length];
        }
    }

    /**
     * Native type supported by JNA without Objective-C type
     */
    public static class ShortMapped implements NativeMapped {
        @Override
        public Object fromNative(Object nativeValue, FromNativeContext context) {
            return this;
        }

        @Override
        public Object toNative() {
            return (short) 0;
        }

        @Override
        public Class<?> nativeType() {
            return short.class;
        }
    }

    @Structure.FieldOrder({"value"})
    public static class WithUnmappable extends Structure {
        public ShortMapped value = new ShortMapped();
    }

    public static class Implementation {
        public Outer swap(Outer value) {
            return new Outer(value.tag + 1, new Inner(value.inner.y, value.inner.x));
        }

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
    public void testFieldsInGetFieldOrder() {
        final List<Field> fields = NSInvocationStructureMapper.collectStructFields(Reordered.class);
        assertEquals("first", fields.get(0).getName());
        assertEquals("second", fields.get(1).getName());
        assertEquals("{Reordered=id}", NSInvocationMapperLookup.stringForType(Reordered.class));
    }

    @Test
    public void testFieldOrderNotMatchingFields() {
        try {
            NSInvocationStructureMapper.collectStructFields(MissingField.class);
            fail();
        } catch (Error e) {
            // Thrown by JNA when calculating the size
            assertTrue(e.getMessage().contains("getFieldOrder()"));
        }
    }

    @Test
    public void testFallbackWithoutDefaultConstructor() {
        final List<Field> fields = NSInvocationStructureMapper.collectStructFields(Derived.class);
        assertEquals(2, fields.size());
        assertEquals("base", fields.get(0).getName());
        assertEquals("derived", fields.get(1).getName());
    }

    @Test
    public void testFallbackWithFieldOrderAnnotation() {
        final List<Field> fields = NSInvocationStructureMapper.collectStructFields(Annotated.class);
        assertEquals(2, fields.size());
        assertEquals("first", fields.get(0).getName());
        assertEquals("second", fields.get(1).getName());
    }

    @Test
    public void testFallbackWithGetFieldOrderWithoutDefaultConstructor() {
        assertEquals("{ReorderedWithoutDefaultConstructor=id}",
                NSInvocationMapperLookup.stringForType(ReorderedWithoutDefaultConstructor.class));
    }

    @Test(expected = RococoaException.class)
    public void testFieldNotListedInFieldOrder() {
        NSInvocationStructureMapper.collectStructFields(Unlisted.class);
    }

    @Test
    public void testSelfReferentialStructure() {
        assertEquals("^{Node=i^{ByReference}}", NSInvocationMapperLookup.stringForType(Node.class));
        assertEquals("^{ByReference=i^{ByReference}}", NSInvocationMapperLookup.stringForType(Node.ByReference.class));
    }

    @Test
    public void testArrayField() {
        assertEquals("{WithArray=[4c]i}", NSInvocationMapperLookup.stringForType(WithArray.class));
    }

    @Test(expected = RococoaException.class)
    public void testArrayFieldWithoutDefaultConstructor() {
        NSInvocationMapperLookup.stringForType(WithArrayWithoutDefaultConstructor.class);
    }

    @Test
    public void testUnmappableField() {
        try {
            NSInvocationMapperLookup.stringForType(WithUnmappable.class);
            fail();
        } catch (RococoaException e) {
            assertTrue(e.getMessage().contains("value"));
        }
    }

    @Test
    public void testNestedStructureInline() {
        assertEquals("{Outer=i{Inner=dd}^{ByReference}}", NSInvocationMapperLookup.stringForType(Outer.class));
    }

    @Test
    public void testPassAndReturnNestedStructureToProxiedJavaMethod() {
        final ObjCObject proxy = Rococoa.proxy(new Implementation());
        final Outer result = Foundation.send(proxy.id(), "swap:", Outer.class, new Outer(41, new Inner(1.5, 2.5)));
        assertEquals(42, result.tag);
        assertEquals(2.5, result.inner.x, 0);
        assertEquals(1.5, result.inner.y, 0);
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
