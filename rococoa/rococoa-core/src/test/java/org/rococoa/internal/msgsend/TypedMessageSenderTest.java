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

package org.rococoa.internal.msgsend;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.rococoa.Foundation;
import org.rococoa.ID;
import org.rococoa.cocoa.CFRange;
import org.rococoa.cocoa.foundation.NSObject;
import org.rococoa.cocoa.foundation.NSNumber;
import org.rococoa.cocoa.foundation.NSString;
import org.rococoa.cocoa.foundation.NSUInteger;
import org.rococoa.test.RococoaTestCase;

import java.util.Arrays;
import java.util.Collection;

import static org.junit.Assert.*;

@RunWith(Parameterized.class)
public class TypedMessageSenderTest extends RococoaTestCase {

    @Parameterized.Parameters(name = "{0}")
    public static Collection<Object[]> senders() {
        return Arrays.asList(
                new Object[]{"direct", new DirectMappingMessageSender()},
                new Object[]{"ffm", new FfmMessageSender()});
    }

    private final MessageSender sender;

    public TypedMessageSenderTest(final String name, final MessageSender sender) {
        this.sender = sender;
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
        // Structure by value
        assertSame(MessageSender.UNHANDLED, send(CFRange.class, string.id(), "rangeOfString:", "World"));
        // Variadic
        assertSame(MessageSender.UNHANDLED, sender.send(ID.class, string.id(), Foundation.selector("stringWithFormat:"), true, new Object[]{"%@", string}));
    }

    @Test
    public void testNilReceiverIsLeftToGenericPath() {
        assertSame(MessageSender.UNHANDLED, sender.send(String.class, null, Foundation.selector("description"), false, null));
        assertNull(Foundation.send(null, "description", String.class));
    }

    @Test
    public void testSignatureKey() {
        assertEquals("VJJ", TypedMessageSender.key(1L));
        assertEquals("IJJ", TypedMessageSender.key(4L));
        // Return D, arguments B J F
        assertEquals("DJJBJF", TypedMessageSender.key(((7L << 3 | 2L) << 3 | 5L) << 3 | 6L));
    }
}
