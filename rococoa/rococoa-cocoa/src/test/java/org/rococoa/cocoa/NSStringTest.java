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

package org.rococoa.cocoa;

import org.junit.Test;
import org.rococoa.cocoa.foundation.FoundationConstants;
import org.rococoa.cocoa.foundation.NSArray;
import org.rococoa.cocoa.foundation.NSComparisonResult;
import org.rococoa.cocoa.foundation.NSData;
import org.rococoa.cocoa.foundation.NSMutableString;
import org.rococoa.cocoa.foundation.NSRange;
import org.rococoa.cocoa.foundation.NSString;
import org.rococoa.cocoa.foundation.NSUInteger;
import org.rococoa.test.RococoaTestCase;

import static org.junit.Assert.assertEquals;
import static org.rococoa.cocoa.Ranges.range;

/**
 * Generated mapping of <code>NSString</code> and <code>NSMutableString</code>
 */
public class NSStringTest extends RococoaTestCase {

    @Test
    public void testStaticFactory() {
        final NSString string = NSString.stringWithString("Hello");
        assertEquals(5, string.length().intValue());
        assertEquals("Hello", string.toString());
    }

    @Test
    public void testStringReturnTypes() {
        final NSString string = NSString.stringWithString("Hello World");
        assertEquals("HELLO WORLD", string.uppercaseString());
        assertEquals("World", string.substringWithRange(range(6, 5)));
        assertEquals("/tmp/file", NSString.stringWithString("/tmp").stringByAppendingPathComponent("file"));
    }

    @Test
    public void testStructureReturn() {
        final NSString string = NSString.stringWithString("Hello World");
        final NSRange found = string.rangeOfString("World");
        assertEquals(6, found.getLocation());
        assertEquals(5, found.getLength());
        final NSRange missing = string.rangeOfString("Moon");
        assertEquals(FoundationConstants.NSNotFound, missing.getLocation());
        assertEquals(0, missing.getLength());
    }

    @Test
    public void testEnumerationReturn() {
        final NSString string = NSString.stringWithString("a");
        assertEquals(NSComparisonResult.NSOrderedAscending, string.compare("b").longValue());
        assertEquals(NSComparisonResult.NSOrderedSame, string.compare("a").longValue());
        assertEquals(NSComparisonResult.NSOrderedDescending, NSString.stringWithString("b").compare("a").longValue());
    }

    @Test
    public void testObjectReturn() {
        final NSArray components = NSString.stringWithString("a,b,c").componentsSeparatedByString(",");
        assertEquals(3, components.count().intValue());
        assertEquals("a|b|c", components.componentsJoinedByString("|"));
    }

    @Test
    public void testEncoding() {
        final NSUInteger encoding = new NSUInteger(FoundationConstants.NSUTF8StringEncoding);
        final NSData data = NSString.stringWithString("Grüezi").dataUsingEncoding(encoding);
        assertEquals("Grüezi".getBytes(java.nio.charset.StandardCharsets.UTF_8).length, data.length().intValue());
        assertEquals("Grüezi", NSString.alloc().initWithData_encoding(data, encoding).toString());
    }

    @Test
    public void testMutableString() {
        final NSMutableString string = NSMutableString.stringWithCapacity(new NSUInteger(16));
        string.appendString("World");
        string.insertString_atIndex("Hello ", new NSUInteger(0));
        assertEquals("Hello World", string.toString());
        string.deleteCharactersInRange(range(5, 6));
        assertEquals("Hello", string.toString());
    }
}
