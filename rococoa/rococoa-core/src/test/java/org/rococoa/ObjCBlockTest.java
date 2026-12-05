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
import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.NativeLong;
import com.sun.jna.Pointer;
import com.sun.jna.Structure;
import org.junit.Test;
import org.rococoa.test.RococoaTestCase;

import java.io.File;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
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

    public static class Size extends Structure implements Structure.ByValue {
        public double width;
        public double height;

        public Size() {
        }

        public Size(double width, double height) {
            this.width = width;
            this.height = height;
        }

        @Override
        protected List<String> getFieldOrder() {
            return Arrays.asList("width", "height");
        }
    }

    /**
     * Larger than 16 bytes requiring indirect return on x86_64
     */
    public static class Rect extends Structure implements Structure.ByValue {
        public double x;
        public double y;
        public double width;
        public double height;

        public Rect() {
        }

        public Rect(double x, double y, double width, double height) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }

        @Override
        protected List<String> getFieldOrder() {
            return Arrays.asList("x", "y", "width", "height");
        }
    }

    public interface SizeBlock extends Callback {
        Size callback(Pointer block, Size size);
    }

    public interface RectBlock extends Callback {
        Rect callback(Pointer block, Size size, Rect rect);
    }

    public interface SelectorBlock extends Callback {
        ID callback(Pointer block, Selector selector);
    }

    public interface LibC extends Library {
        LibC INSTANCE = Native.load("c", LibC.class);

        int creat(String path, int mode);

        int dup(int fd);

        int dup2(int fd, int fd2);

        int close(int fd);
    }

    private interface Action {
        void run() throws Exception;
    }

    /**
     * @return Output written to native standard error such as warnings from JNA
     */
    private static String captureStandardError(final Action action) throws Exception {
        final File file = File.createTempFile("stderr", ".log");
        file.deleteOnExit();
        final int fd = LibC.INSTANCE.creat(file.getAbsolutePath(), 0600);
        final int saved = LibC.INSTANCE.dup(2);
        LibC.INSTANCE.dup2(fd, 2);
        try {
            action.run();
        }
        finally {
            LibC.INSTANCE.dup2(saved, 2);
            LibC.INSTANCE.close(saved);
            LibC.INSTANCE.close(fd);
        }
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }

    /**
     * Run on a thread of an operation queue and wait for completion
     */
    private static void runOnQueue(final ID operation) {
        final ID queue = Foundation.sendReturnsID(Foundation.getClass("NSOperationQueue"), "new");
        Foundation.sendReturnsVoid(queue, "addOperation:", operation);
        Foundation.sendReturnsVoid(queue, "waitUntilAllOperationsAreFinished");
        Foundation.sendReturnsVoid(queue, "release");
    }

    @Test
    public void testNoDetachWarningForBlockCallingProxy() throws Exception {
        final AtomicInteger invocations = new AtomicInteger();
        final ObjCObject proxy = Rococoa.proxy((Runnable) invocations::incrementAndGet);
        final String output;
        // Java block on queue thread calling a method implemented in Java
        try (ObjCBlock block = ObjCBlock.create((VoidBlock) literal -> Foundation.sendReturnsVoid(proxy.id(), "run"))) {
            output = captureStandardError(() -> {
                final ID operation = Foundation.sendReturnsID(Foundation.getClass("NSBlockOperation"), "blockOperationWithBlock:", block.id());
                runOnQueue(operation);
            });
        }
        assertEquals(1, invocations.get());
        assertFalse(output, output.contains("could not detach"));
    }

    @Test
    public void testNoDetachWarningForCopyInProxy() throws Exception {
        final AtomicInteger invocations = new AtomicInteger();
        // Method implemented in Java on queue thread passing block to API copying it
        final ObjCObject target = Rococoa.proxy((Runnable) () -> {
            final ID operation = Foundation.sendReturnsID(Foundation.getClass("NSBlockOperation"), "new");
            try (ObjCBlock block = ObjCBlock.create((VoidBlock) literal -> invocations.incrementAndGet())) {
                Foundation.sendReturnsVoid(operation, "addExecutionBlock:", block.id());
            }
            Foundation.sendReturnsVoid(operation, "start");
            // Dispose helper called when operation releases copy of block
            Foundation.sendReturnsVoid(operation, "release");
        });
        final String output = captureStandardError(() -> {
            final ID operation = Foundation.sendReturnsID(Foundation.sendReturnsID(Foundation.getClass("NSInvocationOperation"), "alloc"),
                    "initWithTarget:selector:object:", target.id(), Foundation.selector("run"), null);
            runOnQueue(operation);
            Foundation.sendReturnsVoid(operation, "release");
        });
        assertEquals(1, invocations.get());
        assertFalse(output, output.contains("could not detach"));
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

    @Test
    public void testStructureByValue() {
        try (ObjCBlock block = ObjCBlock.create((SizeBlock) (literal, size) -> new Size(size.width * 2, size.height * 3))) {
            // Invoke the copy through the native invoke function of the block
            try (ObjCBlock copy = ObjCBlock.wrap(block.id())) {
                final Size result = copy.invoke(Size.class, new Size(10, 20));
                assertEquals(20, result.width, 0);
                assertEquals(60, result.height, 0);
            }
        }
    }

    @Test
    public void testLargeStructureByValue() {
        try (ObjCBlock block = ObjCBlock.create("{CGRect={CGPoint=dd}{CGSize=dd}}@?{CGSize=dd}{CGRect={CGPoint=dd}{CGSize=dd}}",
                (RectBlock) (literal, size, rect) -> new Rect(rect.x + 1, rect.y + 2, size.width, size.height))) {
            try (ObjCBlock copy = ObjCBlock.wrap(block.id())) {
                final Rect result = copy.invoke(Rect.class, new Size(30, 40), new Rect(1, 2, 3, 4));
                assertEquals(2, result.x, 0);
                assertEquals(4, result.y, 0);
                assertEquals(30, result.width, 0);
                assertEquals(40, result.height, 0);
            }
        }
    }

    @Test
    public void testObjectResultRetainedRegardlessOfSelectorArgument() {
        try (ObjCBlock block = ObjCBlock.create((SelectorBlock) (literal, selector) ->
                Foundation.sendReturnsID(Foundation.sendReturnsID(Foundation.getClass("NSMutableArray"), "new"), "autorelease"))) {
            // Selector named like a method returning an owned object as first argument
            final ObjCObject result = block.invoke(ObjCObject.class, Foundation.selector("copy"));
            // Autoreleased plus retained by Java wrapper
            assertEquals(2, Foundation.cfGetRetainCount(result.id()).intValue());
        }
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
