/*
 * Copyright 2007, 2008 Duncan McGregor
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

package org.rococoa;

import org.junit.Test;
import org.rococoa.cocoa.TestMappings;
import org.rococoa.cocoa.foundation.*;
import org.rococoa.test.RococoaTestCase;

import java.util.Collections;
import java.util.HashSet;

import static org.junit.Assert.*;

public class RococoaTest extends RococoaTestCase {

    @Test
    public void testCreate() {
        NSNumber fortyTwo = NSNumber.CLASS.numberWithInt(42);
        assertEquals(42, fortyTwo.intValue());
    }

    @Test
    public void testEqualsWithAliases() {
        NSNumber fortyTwo = NSNumber.CLASS.numberWithInt(42);
        NSNumber fortyTwoAlias = Rococoa.wrap(fortyTwo.id(), NSNumber.class);
        NSNumber fortyThree = NSNumber.CLASS.numberWithInt(43);
        assertEquals(fortyTwo, fortyTwoAlias);
        assertEquals(fortyTwoAlias, fortyTwo);
        assertNotEquals(fortyTwo, fortyThree);
        assertNotEquals(null, fortyTwo);
    }

    @Test
    public void testEqualsMapsToIsEqual() {
        NSString s1 = NSString.CLASS.stringWithString("string");
        NSString s2 = NSString.CLASS.stringWithString(NSString.CLASS.stringWithString("STRING").lowercaseString());
        assertNotSame(s1, s2);
        assertNotEquals(s1.id(), s2.id());
        assertEquals(s1, s2);
    }

    @Test
    public void testHashCodeMapsToHash() {
        NSString s1 = NSString.CLASS.stringWithString("string");
        NSString s2 = NSString.CLASS.stringWithString(NSString.CLASS.stringWithString("STRING").lowercaseString());
        assertNotEquals(s1.id(), s2.id());
        assertEquals(s1.hashCode(), s2.hashCode());
        assertEquals(Long.hashCode(Foundation.send(s1.id(), "hash", long.class)), s1.hashCode());
        assertNotEquals(s1.hashCode(), NSString.CLASS.stringWithString("another").hashCode());
        assertTrue(new HashSet<>(Collections.singleton(s1)).contains(s2));
    }

    private interface StringInterface extends ObjCObject {
    }

    @Test
    public void testHashCodeOfInterface() {
        NSString string = NSString.CLASS.stringWithString("string");
        StringInterface alias = Rococoa.wrap(string.id(), StringInterface.class);
        assertEquals(string, alias);
        assertEquals(string.hashCode(), alias.hashCode());
    }

    @Test
    public void testHashCodeOfClass() {
        NSNumber._Class alias = Rococoa.createClass("NSNumber", NSNumber._Class.class);
        assertEquals(NSNumber.CLASS, alias);
        assertEquals(NSNumber.CLASS.hashCode(), alias.hashCode());
    }

    @Test
    public void testHashCodeOfProxy() {
        ObjCObject proxy = Rococoa.proxy(new Object());
        assertEquals(proxy.hashCode(), Rococoa.wrap(proxy.id(), ObjCObject.class).hashCode());
    }

    public static abstract class StringWithHashCode extends NSString {
        @Override
        public int hashCode() {
            return 42;
        }
    }

    @Test
    public void testHashCodeOverridden() {
        assertEquals(42, Rococoa.cast(NSString.CLASS.stringWithString("string"), StringWithHashCode.class).hashCode());
    }

    @Test
    public void testReturnTypes() {
        NSNumber e = NSNumber.CLASS.numberWithDouble(Math.E);
        assertEquals(2, e.intValue());
        assertEquals(2, e.longValue());
        assertEquals((float) Math.E, e.floatValue(), 0.001);
        assertEquals(Math.E, e.doubleValue(), 0.001);
    }

    @Test
    public void testPassOCObject() {
        NSNumber fortyTwo = NSNumber.CLASS.numberWithInt(42);
        NSNumber e = NSNumber.CLASS.numberWithDouble(Math.E);

        assertEquals(-1, e.compare(fortyTwo).intValue());
        assertEquals(0, e.compare(e).intValue());
        assertEquals(1, fortyTwo.compare(e).intValue());
    }

    @Test
    public void testStringMarshalling() {
        NSString string = NSString.CLASS.stringWithString("Hello world");
        assertTrue(string.isEqualToString("Hello world"));
        assertFalse(string.isEqualToString("Hello worldy"));
    }

    @Test
    public void testKeywordMethod() {
        // TODO - this method doesn't actually test keyword methods any more
        NSDate epoc = NSDate.CLASS.dateWithTimeIntervalSince1970(0);
        assertEquals(0, epoc.timeIntervalSince1970(), 0.000001f);
        NSDate anotherDate = NSDate.CLASS.dateWithTimeIntervalSince1970(40d);
        assertEquals(40, anotherDate.timeIntervalSince1970(), 0.000001f);
    }

    @Test
    public void testVarags() {
        NSArray array = TestMappings.nsArrayClass().arrayWithObjects(
                NSNumber.CLASS.numberWithBool(true),
                NSNumber.CLASS.numberWithInt(42),
                NSDate.CLASS.dateWithTimeIntervalSince1970(666)
        );
        assertNotNull(array);
        assertFalse(array.id().isNull());
        assertEquals(3, array.count().intValue());
    }

    @Test
    public void testFactory() {
        NSNumber._Class nsNumberClass = Rococoa.createClass("NSNumber", NSNumber._Class.class); //$NON-NLS-1$
        assertEquals(nsNumberClass.id(), Foundation.getClass("NSNumber"));
    }

    public interface OddClass extends ObjCClass {
        NSObject numberWithInt(int value);
    }

    @Test
    public void testDownCast() {
        // this is OK
        NSNumber numberAsObject = NSNumber.CLASS.numberWithInt(42);
        assertEquals(42, numberAsObject.intValue());

        // but when defined return type is NSObject, we can't cast Java objects
        OddClass nsClass = Rococoa.createClass("NSNumber", OddClass.class);
        NSObject returnAsObject = nsClass.numberWithInt(42);
        try {
            ((NSNumber) returnAsObject).intValue();
            fail();
        } catch (ClassCastException expected) {
        }

        // we need to do this
        assertEquals(42, Rococoa.cast(returnAsObject, NSNumber.class).intValue());
    }

    @Test
    public void testToString() {
        NSNumber fortyTwo = NSNumber.CLASS.numberWithInt(42);
        assertEquals("42", fortyTwo.toString());
    }

    @Test
    public void testGeneratedClassName() {
        NSString string = NSString.CLASS.stringWithString("Hello World");
        Class<? extends NSString> stringClass = string.getClass();
        assertEquals(NSString.class.getPackage().getName(), stringClass.getPackage().getName());
        assertEquals("NSString$$ByRococoa", stringClass.getSimpleName());
    }

}
