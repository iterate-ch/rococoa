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

package org.rococoa.cocoa;

import org.junit.Test;
import org.rococoa.Rococoa;
import org.rococoa.cocoa.foundation.*;
import org.rococoa.test.RococoaTestCase;

import static org.junit.Assert.assertEquals;

public class NSDictionaryTest extends RococoaTestCase {

    @Test
    public void testDictionaryWithObjects_forKeys() {
        NSArray objects = TestMappings.nsArrayClass().arrayWithObjects(
                NSString.CLASS.stringWithString("string value"),
                NSNumber.CLASS.numberWithInt(42));
        NSArray keys = TestMappings.nsArrayClass().arrayWithObjects(
                NSString.CLASS.stringWithString("string key"),
                NSString.CLASS.stringWithString("int key"));
        NSDictionary dictionary = NSDictionary.CLASS.dictionaryWithObjects_forKeys(objects, keys);

        check(dictionary);
    }

    @Test
    public void testDictionaryWithObjectsAndKeys() {
        NSDictionary dictionary = TestMappings.nsDictionaryClass().dictionaryWithObjectsAndKeys(
                NSString.CLASS.stringWithString("string value"), NSString.CLASS.stringWithString("string key"),
                NSNumber.CLASS.numberWithInt(42), NSString.CLASS.stringWithString("int key"), null);

        check(dictionary);
    }

    @Test
    public void testMutableDictionary() {
        NSMutableDictionary dictionary = NSMutableDictionary.CLASS.dictionaryWithCapacity(new NSUInteger(5));
        assertEquals(0, dictionary.count().intValue());

        dictionary.setValue_forKey(
                NSString.CLASS.stringWithString("string value").id(), "string key");
        dictionary.setValue_forKey(
                NSNumber.CLASS.numberWithInt(42).id(), "int key");

        check(dictionary);
    }

    private void check(NSDictionary dictionary) {
        assertEquals(2, dictionary.count().intValue());

        NSString value = Rococoa.cast(
                dictionary.objectForKey(NSString.CLASS.stringWithString("string key").id()),
                NSString.class);
        assertEquals("string value", value.toString());

        NSNumber value2 = Rococoa.cast(
                dictionary.objectForKey(NSString.CLASS.stringWithString("int key").id()),
                NSNumber.class);
        assertEquals(42, value2.intValue());
    }
}
