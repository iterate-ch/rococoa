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

package org.rococoa.internal;

import org.junit.Test;
import org.rococoa.ID;
import org.rococoa.ObjCObject;
import org.rococoa.ObjCObjectByReference;
import org.rococoa.Rococoa;
import org.rococoa.cocoa.foundation.NSArray;
import org.rococoa.cocoa.foundation.NSAutoreleasePool;
import org.rococoa.cocoa.foundation.NSNumber;
import org.rococoa.test.RococoaTestCase;

import java.util.concurrent.CountDownLatch;

import static org.junit.Assert.assertEquals;

public class RococoaObjCObjectByReferenceTest extends RococoaTestCase {

    private interface TestShunt extends ObjCObject {
        NSNumber testNumberFromInt(int value);
        void testNSNumberByReference_with(ObjCObjectByReference reference, int value);
        void testNSArrayByReference_with(ObjCObjectByReference reference, int value);
        void testCallbackWithReference(ID delegate);
    }

    private interface TestShuntDelegate {
        void callback(ID reference);
    }

    @Test
    public void testArgumentInt() {
        TestShunt shunt = Rococoa.create("TestShunt", TestShunt.class);
        NSNumber value = shunt.testNumberFromInt(42);
        assertEquals(42, value.intValue());
    }

    @Test
    public void testNSNumberFromInt() {
        NSNumber nsNumber = NSNumber.CLASS.numberWithInt(42);
        assertEquals(42, nsNumber.intValue());
    }

    /**
     * Small numbers are tagged pointers without retain count
     */
    @Test
    public void testArgument() {
        NSAutoreleasePool pool = NSAutoreleasePool.CLASS.new_();
        TestShunt shunt = Rococoa.create("TestShunt", TestShunt.class);
        ObjCObjectByReference reference = new ObjCObjectByReference();
        shunt.testNSNumberByReference_with(reference, 42);
        NSNumber value = reference.getValueAs(NSNumber.class);
        assertEquals(42, value.intValue());

        pool.drain();
        assertEquals(42, value.intValue());
    }

    /**
     * Object never represented as tagged pointer returned by reference is retained
     */
    @Test
    public void testArgumentRetained() {
        NSAutoreleasePool pool = NSAutoreleasePool.new_();
        TestShunt shunt = Rococoa.create("TestShunt", TestShunt.class);
        ObjCObjectByReference reference = new ObjCObjectByReference();
        shunt.testNSArrayByReference_with(reference, 42);
        NSArray value = reference.getValueAs(NSArray.class);
        assertEquals(1, value.count().intValue());

        // we better have retained the result by the time it gets back
        assertEquals(3, value.retainCount().intValue());
        pool.drain();
        assertEquals(2, value.retainCount().intValue());
    }

    @Test
    public void testDelegate() {
        NSAutoreleasePool pool = NSAutoreleasePool.CLASS.new_();
        TestShunt shunt = Rococoa.create("TestShunt", TestShunt.class);
        final CountDownLatch count = new CountDownLatch(1);
        final ObjCObject callback = Rococoa.proxy(new TestShuntDelegate() {
            public void callback(ID reference) {
                // Success
                count.countDown();
            }
        });
        final ID delegate = callback.id();
        shunt.testCallbackWithReference(delegate);
        assertEquals("Callback to delegate failed", 0, count.getCount());
        pool.drain();
    }
}
