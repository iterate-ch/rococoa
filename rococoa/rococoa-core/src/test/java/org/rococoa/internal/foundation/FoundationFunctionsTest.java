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

package org.rococoa.internal.foundation;

import com.sun.jna.Native;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.rococoa.Foundation;
import org.rococoa.ID;
import org.rococoa.internal.FoundationLibrary;
import org.rococoa.test.RococoaTestCase;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collection;

import static org.junit.Assert.*;

@RunWith(Parameterized.class)
public class FoundationFunctionsTest extends RococoaTestCase {

    private static final int kCFStringEncodingUTF8 = 0x08000100;
    private static final int kCFStringEncodingUTF16LE = 0x14000100;

    @Parameterized.Parameters(name = "{0}")
    public static Collection<Object[]> functions() {
        return Arrays.asList(
                new Object[]{"jna", new JnaFoundationFunctions(Native.load("Foundation", FoundationLibrary.class))},
                new Object[]{"direct", new DirectFoundationFunctions()},
                new Object[]{"ffm", new FfmFoundationFunctions()});
    }

    private final FoundationFunctions functions;

    public FoundationFunctionsTest(final String name, final FoundationFunctions functions) {
        this.functions = functions;
    }

    @Test
    public void testStringRoundTrip() {
        final String value = "Hello é世界 😀";
        final long string = functions.CFStringCreateWithBytes(value.getBytes(StandardCharsets.UTF_16LE), kCFStringEncodingUTF16LE);
        assertNotEquals(0L, string);
        try {
            assertEquals(value.length(), functions.CFStringGetLength(string));
            final byte[] buffer = new byte[3 * value.length() + 1];
            assertTrue(functions.CFStringGetCString(string, buffer, kCFStringEncodingUTF8));
            assertEquals(value, Native.toString(buffer, "UTF-8"));
            // Compare with implementation in Foundation
            assertEquals(value, Foundation.toString(ID.fromLong(string)));
        } finally {
            functions.CFRelease(string);
        }
    }

    @Test
    public void testEmptyString() {
        final long string = functions.CFStringCreateWithBytes(new byte[0], kCFStringEncodingUTF16LE);
        try {
            assertEquals(0L, functions.CFStringGetLength(string));
            final byte[] buffer = new byte[1];
            assertTrue(functions.CFStringGetCString(string, buffer, kCFStringEncodingUTF8));
            assertEquals(0, buffer[0]);
        } finally {
            functions.CFRelease(string);
        }
    }

    @Test
    public void testBufferTooSmall() {
        final long string = functions.CFStringCreateWithBytes("Hello".getBytes(StandardCharsets.UTF_16LE), kCFStringEncodingUTF16LE);
        try {
            assertFalse(functions.CFStringGetCString(string, new byte[3], kCFStringEncodingUTF8));
        } finally {
            functions.CFRelease(string);
        }
    }

    @Test
    public void testRetainRelease() {
        final long object = Foundation.sendReturnsID(Foundation.getClass("NSObject"), "new").longValue();
        assertEquals(1L, functions.CFGetRetainCount(object));
        assertEquals(object, functions.CFRetain(object));
        assertEquals(2L, functions.CFGetRetainCount(object));
        functions.CFRelease(object);
        assertEquals(1L, functions.CFGetRetainCount(object));
        functions.CFRelease(object);
    }

    @Test
    public void testClassAndSelector() {
        assertEquals(Foundation.getClass("NSString").longValue(), functions.objc_getClass("NSString"));
        assertEquals(0L, functions.objc_getClass("NoSuchClassForRococoa"));
        final long selector = functions.sel_registerName("stringWithString:");
        assertNotEquals(0L, selector);
        assertEquals(selector, functions.sel_registerName("stringWithString:"));
        assertEquals(Foundation.selector("stringWithString:").longValue(), selector);
    }
}
