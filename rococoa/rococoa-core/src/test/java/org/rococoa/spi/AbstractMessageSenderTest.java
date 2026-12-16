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

import org.junit.Test;
import com.sun.jna.NativeLong;
import com.sun.jna.Structure;
import org.rococoa.Foundation;
import org.rococoa.ID;
import org.rococoa.ObjCClass;
import org.rococoa.ObjCObject;
import org.rococoa.Rococoa;
import org.rococoa.internal.CFIndex;
import org.rococoa.test.RococoaTestCase;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

/**
 * Tests for {@link MessageSender} implementations of a {@link NativeBackend}.
 */
public abstract class AbstractMessageSenderTest extends RococoaTestCase {

    public abstract static class NSObject implements ObjCObject {
    }

    public abstract static class NSNumber extends NSObject {
        public static final _Class CLASS = Rococoa.createClass("NSNumber", _Class.class);

        public interface _Class extends ObjCClass {
            NSNumber numberWithInt(int value);

            NSNumber numberWithDouble(double value);
        }
    }

    public abstract static class NSString extends NSObject {
        public static final _Class CLASS = Rococoa.createClass("NSString", _Class.class);

        public interface _Class extends ObjCClass {
            NSString stringWithString(String string);
        }

        public static NSString stringWithString(String string) {
            return CLASS.stringWithString(string);
        }

        @Override
        public String toString() {
            return Foundation.toString(id());
        }
    }

    public static class NSUInteger extends NativeLong {
        public NSUInteger() {
        }

        public NSUInteger(long value) {
            super(value);
        }
    }

    public static class CFRange extends Structure implements Structure.ByValue {
        public CFIndex location;
        public CFIndex length;

        @Override
        protected List<String> getFieldOrder() {
            return Arrays.asList("location", "length");
        }
    }

    public static class CGPoint extends Structure {
        public double x;
        public double y;

        @Override
        protected List<String> getFieldOrder() {
            return Arrays.asList("x", "y");
        }
    }

    public static class CGSize extends Structure {
        public double width;
        public double height;

        @Override
        protected List<String> getFieldOrder() {
            return Arrays.asList("width", "height");
        }
    }

    /**
     * Larger than 16 bytes with nested structures
     */
    public static class CGRect extends Structure implements Structure.ByValue {
        public CGPoint origin = new CGPoint();
        public CGSize size = new CGSize();

        @Override
        protected List<String> getFieldOrder() {
            return Arrays.asList("origin", "size");
        }
    }

    private final MessageSender sender = create();

    protected abstract MessageSender create();

    /**
     * @return True if the sender handles variadic methods
     */
    protected boolean supportsVariadic() {
        return false;
    }

    private Object sendVariadic(Class<?> returnType, ID receiver, String selector, Object... args) {
        return sender.send(returnType, receiver, Foundation.selector(selector), true, args);
    }

    /**
     * @return True if the sender handles structures by value
     */
    protected boolean supportsStructures() {
        return false;
    }

    private Object send(Class<?> returnType, ID receiver, String selector, Object... args) {
        return sender.send(returnType, receiver, Foundation.selector(selector), false, args);
    }

    @Test
    public void testPrimitiveReturns() {
        final NSNumber number = NSNumber.CLASS.numberWithDouble(42.5);
        assertEquals(42, send(int.class, number.id(), "intValue"));
        assertEquals(42L, send(long.class, number.id(), "longValue"));
        assertEquals((short) 42, send(short.class, number.id(), "shortValue"));
        assertEquals(42.5d, (Double) send(double.class, number.id(), "doubleValue"), 0d);
        assertEquals(42.5f, (Float) send(Float.class, number.id(), "floatValue"), 0f);
        assertEquals(Boolean.TRUE, send(boolean.class, number.id(), "boolValue"));
        assertEquals(Boolean.FALSE, send(Boolean.class, NSNumber.CLASS.numberWithInt(0).id(), "boolValue"));
    }

    @Test
    public void testPrimitiveArguments() {
        final ID numberClass = Foundation.getClass("NSNumber");
        final ID i = (ID) send(ID.class, numberClass, "numberWithInt:", 7);
        assertEquals(7, send(int.class, i, "intValue"));
        final ID l = (ID) send(ID.class, numberClass, "numberWithLongLong:", Long.MAX_VALUE);
        assertEquals(Long.MAX_VALUE, send(long.class, l, "longLongValue"));
        final ID d = (ID) send(ID.class, numberClass, "numberWithDouble:", 1.25d);
        assertEquals(1.25d, (Double) send(double.class, d, "doubleValue"), 0d);
        final ID f = (ID) send(ID.class, numberClass, "numberWithFloat:", 2.5f);
        assertEquals(2.5f, (Float) send(float.class, f, "floatValue"), 0f);
        final ID b = (ID) send(ID.class, numberClass, "numberWithBool:", true);
        assertEquals(true, send(boolean.class, b, "boolValue"));
        final ID s = (ID) send(ID.class, numberClass, "numberWithShort:", (short) -3);
        assertEquals((short) -3, send(short.class, s, "shortValue"));
        final ID c = (ID) send(ID.class, numberClass, "numberWithChar:", (byte) -4);
        assertEquals((byte) -4, send(byte.class, c, "charValue"));
    }

    @Test
    public void testObjectArgumentsAndReturns() {
        final NSString string = NSString.stringWithString("Hello World");
        final NSString lower = (NSString) send(NSString.class, string.id(), "lowercaseString");
        assertEquals("hello world", lower.toString());
        assertEquals("Hello World", send(String.class, string.id(), "description"));
        assertEquals(Boolean.TRUE, send(boolean.class, string.id(), "isEqualToString:", "Hello World"));
        assertEquals(Boolean.FALSE, send(boolean.class, string.id(), "isEqualToString:", "Goodbye"));
        assertEquals(Boolean.TRUE, send(boolean.class, string.id(), "isEqual:", NSString.stringWithString("Hello World")));
        assertEquals("World", send(String.class, string.id(), "substringFromIndex:", new NSUInteger(6)));
        assertEquals(11L, ((NSUInteger) send(NSUInteger.class, string.id(), "length")).longValue());
    }

    @Test
    public void testNilReturn() {
        final ID array = (ID) send(ID.class, Foundation.getClass("NSArray"), "array");
        assertNull(send(NSNumber.class, array, "firstObject"));
        assertNull(send(String.class, array, "firstObject"));
        assertNull(send(com.sun.jna.Pointer.class, array, "firstObject"));
    }

    @Test
    public void testOwnedReturnIsNotRetainedTwice() {
        // "new" transfers ownership and must not be retained again
        final NSObject object = (NSObject) send(NSObject.class, Foundation.getClass("NSObject"), "new");
        assertEquals(1, Foundation.cfGetRetainCount(object.id()).intValue());
        final NSObject borrowed = (NSObject) send(NSObject.class, object.id(), "self");
        assertEquals(2, Foundation.cfGetRetainCount(borrowed.id()).intValue());
    }

    @Test
    public void testUnhandled() {
        final NSString string = NSString.stringWithString("Hello World");
        if (!supportsStructures()) {
            // Structure by value
            assertSame(MessageSender.UNHANDLED, send(CFRange.class, string.id(), "rangeOfString:", "World"));
        }
        if (!supportsVariadic()) {
            assertSame(MessageSender.UNHANDLED, sendVariadic(ID.class, Foundation.getClass("NSString"), "stringWithFormat:", "%@", string));
        }
    }

    @Test
    public void testVariadic() {
        assumeTrue(supportsVariadic());
        final ID stringClass = Foundation.getClass("NSString");
        // Without variadic arguments
        assertEquals("Hello", Foundation.toString((ID) sendVariadic(ID.class, stringClass, "stringWithFormat:", "Hello")));
        // Objects and promoted primitives
        assertEquals("Hello World 42 -7 3 2.50 1.25 9223372036854775807", Foundation.toString((ID) sendVariadic(ID.class, stringClass,
                "stringWithFormat:", "%@ %@ %d %hd %hhd %.2f %.2f %lld",
                "Hello", NSString.stringWithString("World"), 42, (short) -7, (byte) 3, 2.5f, 1.25d, Long.MAX_VALUE)));
        // Nil terminated list with first object as fixed argument
        final ID array = (ID) sendVariadic(ID.class, Foundation.getClass("NSArray"), "arrayWithObjects:",
                NSString.stringWithString("a"), NSString.stringWithString("b"), NSString.stringWithString("c"), null);
        assertEquals(3L, ((NSUInteger) send(NSUInteger.class, array, "count")).longValue());
        assertEquals("c", send(String.class, array, "lastObject"));
        // Without nil termination
        final ID unterminated = (ID) sendVariadic(ID.class, Foundation.getClass("NSArray"), "arrayWithObjects:",
                NSString.stringWithString("a"), NSString.stringWithString("b"));
        assertEquals(2L, ((NSUInteger) send(NSUInteger.class, unterminated, "count")).longValue());
        // Too few arguments for selector
        assertSame(MessageSender.UNHANDLED, sendVariadic(ID.class, stringClass, "stringWithFormat:"));
    }

    @Test
    public void testNilReceiver() {
        for (ID nil : new ID[]{null, ID.fromLong(0)}) {
            assertNull(send(String.class, nil, "description"));
            assertNull(send(NSString.class, nil, "lowercaseString"));
            assertNull(send(void.class, nil, "release"));
            assertEquals(0, send(int.class, nil, "intValue"));
            assertEquals(0L, send(long.class, nil, "longValue"));
            assertEquals((short) 0, send(short.class, nil, "shortValue"));
            assertEquals(0d, (Double) send(double.class, nil, "doubleValue"), 0d);
            assertEquals(0f, (Float) send(float.class, nil, "floatValue"), 0f);
            assertEquals(Boolean.FALSE, send(boolean.class, nil, "isEqualToString:", "Hello"));
            assertEquals(0L, ((NSUInteger) send(NSUInteger.class, nil, "length")).longValue());
            assertTrue(((ID) send(ID.class, nil, "self")).isNull());
            // Variadic
            assertTrue(((ID) sender.send(ID.class, nil, Foundation.selector("stringWithFormat:"), true,
                    new Object[]{"%@", "Hello"})).isNull());
        }
        assertNull(Foundation.send(null, "description", String.class));
    }

    @Test
    public void testStructures() {
        assumeTrue(supportsStructures());
        final NSString string = NSString.stringWithString("Hello World");
        // Returned in registers
        final CFRange range = (CFRange) send(CFRange.class, string.id(), "rangeOfString:", "World");
        assertEquals(6, range.location.intValue());
        assertEquals(5, range.length.intValue());
        // Argument
        assertEquals("Wor", send(String.class, string.id(), "substringWithRange:", range(6, 3)));
        // Mixed with primitive and object arguments
        assertEquals("Hello Earth", send(String.class, string.id(), "stringByReplacingCharactersInRange:withString:",
                range(6, 5), "Earth"));
        // Nested structures of floating point fields
        final CGRect rect = new CGRect();
        rect.origin.x = 1.5;
        rect.origin.y = -2;
        rect.size.width = 300;
        rect.size.height = 400.25;
        final ID value = (ID) send(ID.class, Foundation.getClass("NSValue"), "valueWithRect:", rect);
        final CGRect result = (CGRect) send(CGRect.class, value, "rectValue");
        assertEquals(1.5, result.origin.x, 0);
        assertEquals(-2, result.origin.y, 0);
        assertEquals(300, result.size.width, 0);
        assertEquals(400.25, result.size.height, 0);
        // Void return
        final ID mutable = (ID) send(ID.class, Foundation.getClass("NSMutableString"), "stringWithString:", "Hello World");
        assertNull(send(void.class, mutable, "deleteCharactersInRange:", range(5, 6)));
        assertEquals("Hello", send(String.class, mutable, "description"));
    }

    private static CFRange range(final int location, final int length) {
        final CFRange range = new CFRange();
        range.location = new CFIndex();
        range.location.setValue(location);
        range.length = new CFIndex();
        range.length.setValue(length);
        return range;
    }

    @Test
    public void testNilReceiverWithUnsupportedReturnIsUnhandled() {
        assertSame(MessageSender.UNHANDLED, send(CFRange.class, null, "rangeOfString:", "World"));
    }
}
