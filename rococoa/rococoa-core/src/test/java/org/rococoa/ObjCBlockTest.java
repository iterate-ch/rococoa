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

package org.rococoa;

import com.sun.jna.Callback;
import com.sun.jna.NativeLong;
import com.sun.jna.Pointer;
import org.junit.Test;
import org.rococoa.test.RococoaTestCase;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

public class ObjCBlockTest extends RococoaTestCase {

    public interface IntBinaryBlock extends Callback {
        int callback(Pointer block, int a, int b);
    }

    public interface EnumerationBlock extends Callback {
        void callback(Pointer block, ID obj, NativeLong idx, Pointer stop);
    }

    public interface VoidBlock extends Callback {
        void callback(Pointer block);
    }

    public interface ObjectBlock extends Callback {
        ID callback(Pointer block, ID obj);
    }

    @Test
    public void testInvokeFromJava() {
        try (ObjCBlock block = ObjCBlock.create((IntBinaryBlock) (literal, a, b) -> a + b)) {
            assertEquals(5, (int) block.invoke(int.class, 2, 3));
        }
    }

    @Test
    public void testEnumerateObjectsUsingBlock() {
        final ID array = Foundation.sendReturnsID(Foundation.getClass("NSMutableArray"), "array");
        for(String s : new String[]{"a", "b", "c"}) {
            Foundation.sendReturnsVoid(array, "addObject:", Foundation.cfString(s));
        }
        final List<String> values = new ArrayList<String>();
        try (ObjCBlock block = ObjCBlock.create("v@?@Q^c", (EnumerationBlock) (literal, obj, idx, stop) -> {
            values.add(idx.intValue() + Foundation.toString(obj));
            if(idx.intValue() == 1) {
                stop.setByte(0, (byte) 1);
            }
        })) {
            Foundation.sendReturnsVoid(array, "enumerateObjectsUsingBlock:", block.id());
        }
        assertEquals(2, values.size());
        assertEquals("0a", values.get(0));
        assertEquals("1b", values.get(1));
    }

    @Test
    public void testCopiedByObjectiveC() {
        final AtomicInteger invocations = new AtomicInteger();
        final ID pool = Foundation.sendReturnsID(Foundation.getClass("NSAutoreleasePool"), "new");
        final ID operation = Foundation.sendReturnsID(Foundation.getClass("NSBlockOperation"), "new");
        final WeakReference<ObjCBlock> reference = addExecutionBlock(operation, invocations);
        // No reference from Java. Retained by operation
        gc();
        assertNotNull(reference.get());
        assertTrue(reference.get().isAlive());
        Foundation.sendReturnsVoid(operation, "start");
        assertEquals(1, invocations.get());
        Foundation.sendReturnsVoid(operation, "release");
        Foundation.sendReturnsVoid(pool, "drain");
        final ObjCBlock block = reference.get();
        if(block != null) {
            assertFalse(block.isAlive());
        }
    }

    private static WeakReference<ObjCBlock> addExecutionBlock(final ID operation, final AtomicInteger invocations) {
        final ObjCBlock block = ObjCBlock.create((VoidBlock) literal -> invocations.incrementAndGet());
        Foundation.sendReturnsVoid(operation, "addExecutionBlock:", block.id());
        block.close();
        return new WeakReference<ObjCBlock>(block);
    }

    @Test
    public void testNotCopied() {
        final ObjCBlock block = ObjCBlock.create((VoidBlock) literal -> {
        });
        assertTrue(block.isAlive());
        block.close();
        assertFalse(block.isAlive());
        // Close is idempotent
        block.close();
        assertFalse(block.isAlive());
    }

    @Test
    public void testWrap() {
        final ObjCBlock block = ObjCBlock.create((ObjectBlock) (literal, obj) ->
                Foundation.sendReturnsID(Foundation.cfString(Foundation.toString(obj) + " World"), "autorelease"));
        final ObjCBlock copy = ObjCBlock.wrap(block.id());
        assertNotEquals(block.id(), copy.id());
        block.close();
        // Retained by copy
        assertTrue(block.isAlive());
        final ID result = copy.invoke(ID.class, Foundation.sendReturnsID(Foundation.cfString("Hello"), "autorelease"));
        assertEquals("Hello World", Foundation.toString(result));
        // String arguments and return values are converted as for method calls
        assertEquals("Hi World", copy.invoke(String.class, "Hi"));
        copy.close();
        assertFalse(block.isAlive());
    }

    @Test(expected = IllegalStateException.class)
    public void testInvokeAfterClose() {
        final ObjCBlock block = ObjCBlock.create((VoidBlock) literal -> {
        });
        block.close();
        block.invokeVoid();
    }

    @Test(expected = IllegalStateException.class)
    public void testIdAfterClose() {
        final ObjCBlock block = ObjCBlock.create((VoidBlock) literal -> {
        });
        block.close();
        block.id();
    }

    @Test
    public void testCloseWrappedDuringInvoke() {
        final AtomicInteger invocations = new AtomicInteger();
        final ObjCBlock[] copy = new ObjCBlock[1];
        try (ObjCBlock block = ObjCBlock.create((VoidBlock) literal -> {
            // Release deferred until invocation returns
            copy[0].close();
            invocations.incrementAndGet();
        })) {
            copy[0] = ObjCBlock.wrap(block.id());
            copy[0].invokeVoid();
            assertEquals(1, invocations.get());
            // Copy released after invocation
            block.close();
            assertFalse(block.isAlive());
        }
    }

    @Test(expected = IllegalArgumentException.class)
    public void testWrapNull() {
        ObjCBlock.wrap(ID.fromLong(0));
    }
}
