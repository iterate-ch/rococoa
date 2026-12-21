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

package org.rococoa.ffm;

import com.sun.jna.Callback;
import com.sun.jna.FromNativeContext;
import com.sun.jna.Native;
import com.sun.jna.NativeMapped;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.rococoa.Foundation;
import org.rococoa.ID;
import org.rococoa.internal.OCInvocationCallbacks;
import org.rococoa.spi.AbstractMessageSenderTest.CGPoint;
import org.rococoa.spi.AbstractMessageSenderTest.CGRect;
import org.rococoa.spi.CallbackTypes;
import org.rococoa.test.RococoaTestCase;

import java.lang.ref.Reference;
import java.lang.ref.WeakReference;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.logging.Logger;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

public class FfmProxyMethodsTest extends RococoaTestCase {

    /**
     * Mapping failing when the kind of a parameter is determined while creating the Objective-C class. Mapped once for
     * the method to be selected as the mapper for <code>NSInvocation</code> is cached.
     */
    public static class BrokenNativeMapped implements NativeMapped {
        private static final AtomicBoolean mapped = new AtomicBoolean();

        @Override
        public Object fromNative(final Object nativeValue, final FromNativeContext context) {
            return this;
        }

        @Override
        public Object toNative() {
            return 0;
        }

        @Override
        public Class<?> nativeType() {
            if (mapped.compareAndSet(false, true)) {
                return long.class;
            }
            throw new IllegalStateException("Expected");
        }
    }

    public static class BrokenMapping {
        public void broken(final BrokenNativeMapped value) {
        }
    }

    public static class Implementor {
        public Object arg;

        public String greet_name(String greeting, String name) {
            return greeting + " " + name;
        }

        public void record(int value) {
            arg = value;
        }

        public CGRect inset_by(CGRect rect, double amount) {
            final CGRect result = new CGRect();
            result.origin.x = rect.origin.x + amount;
            result.origin.y = rect.origin.y + amount;
            result.size.width = rect.size.width - 2 * amount;
            result.size.height = rect.size.height - 2 * amount;
            return result;
        }

        public CGRect nothing() {
            return null;
        }

        /**
         * Structure passed by reference not implemented on proxy class
         */
        public double sum(CGPoint point) {
            return point.x + point.y;
        }

        public final CountDownLatch called = new CountDownLatch(1);

        public void background(ID object) {
            arg = Foundation.toString(object);
            called.countDown();
        }

        public int fails() {
            throw new IllegalStateException("Expected");
        }

        /**
         * Implemented by NSObject and therefore never called
         */
        public String description() {
            return "Java";
        }

        /**
         * Structure returned by reference not implemented on proxy class
         */
        public CGPoint origin() {
            final CGPoint point = new CGPoint();
            point.x = 1;
            return point;
        }

        public void failsVoid() {
            throw new IllegalStateException("Expected");
        }

        public CGRect failsRect() {
            throw new IllegalStateException("Expected");
        }

        /**
         * Type without default constructor not supported
         */
        public void mode(Mode mode) {
            arg = mode;
        }
    }

    public enum Mode implements NativeMapped {
        on, off;

        @Override
        public Object fromNative(Object nativeValue, FromNativeContext context) {
            return values()[(Integer) nativeValue];
        }

        @Override
        public Object toNative() {
            return ordinal();
        }

        @Override
        public Class<?> nativeType() {
            return Integer.class;
        }
    }

    private final Callback.UncaughtExceptionHandler handler = Native.getCallbackExceptionHandler();
    private Throwable uncaught;

    @Before
    public void captureExceptions() {
        Native.setCallbackExceptionHandler((callback, e) -> uncaught = e);
    }

    @After
    public void restoreExceptions() {
        Native.setCallbackExceptionHandler(handler);
    }

    /**
     * @return Proxy owned by caller with methods implemented by FFM regardless of backend selected
     */
    private static ID proxy(final OCInvocationCallbacks callbacks) {
        final ID proxy = Foundation.newOCProxy(callbacks);
        if (!FfmProxyMethods.className(proxy).startsWith("RococoaProxy_")) {
            new FfmProxyMethods().bind(proxy, callbacks);
        }
        return proxy;
    }

    private static boolean implemented(final ID proxy, final String selector) {
        final ID objcClass = Foundation.sendReturnsID(proxy, "class");
        return Foundation.send(objcClass, "instancesRespondToSelector:", boolean.class, Foundation.selector(selector));
    }

    @Test
    public void testMethodsImplementedOnClass() {
        final Implementor implementor = new Implementor();
        final OCInvocationCallbacks callbacks = new OCInvocationCallbacks(implementor);
        final ID proxy = proxy(callbacks);
        try {
            assertTrue(FfmProxyMethods.className(proxy).startsWith("RococoaProxy_Implementor_"));
            assertTrue(implemented(proxy, "greet:name:"));
            assertTrue(implemented(proxy, "record:"));
            assertTrue(implemented(proxy, "inset:by:"));
            // Forwarded
            assertFalse(implemented(proxy, "sum:"));
            // Not mapped
            assertFalse(implemented(proxy, "hashCode"));
            assertFalse(implemented(proxy, "toString"));

            assertEquals("Hello World", Foundation.send(proxy, "greet:name:", String.class, "Hello", "World"));
            Foundation.send(proxy, "record:", void.class, 42);
            assertEquals(42, implementor.arg);

            final CGRect rect = new CGRect();
            rect.origin.x = 1;
            rect.origin.y = 2;
            rect.size.width = 100;
            rect.size.height = 50.5;
            final CGRect inset = Foundation.send(proxy, "inset:by:", CGRect.class, rect, 10d);
            assertEquals(11, inset.origin.x, 0);
            assertEquals(12, inset.origin.y, 0);
            assertEquals(80, inset.size.width, 0);
            assertEquals(30.5, inset.size.height, 0);
            final CGRect zero = Foundation.send(proxy, "nothing", CGRect.class);
            assertEquals(0, zero.size.width, 0);

            final CGPoint point = new CGPoint();
            point.x = 1.5;
            point.y = 2;
            assertEquals(3.5, Foundation.send(proxy, "sum:", double.class, point), 0);
        }
        finally {
            Foundation.cfRelease(proxy);
        }
    }

    /**
     * Failure creating the Objective-C class is thrown for every proxy instead of silently forwarding all messages
     */
    @Test
    public void testFailureCreatingClassThrown() {
        // Not cached as a class falling back to forwarding
        for (int i = 0; i < 2; i++) {
            final OCInvocationCallbacks callbacks = new OCInvocationCallbacks(new BrokenMapping());
            final int before = FfmProxyMethods.instances();
            final IllegalStateException failure = assertThrows(IllegalStateException.class,
                    () -> new FfmProxyMethods().bind(ID.fromLong(0), callbacks));
            assertEquals("Expected", failure.getMessage());
            assertEquals(before, FfmProxyMethods.instances());
        }
    }

    @Test
    public void testUnsupportedTypeDoesNotDisableClass() {
        assertEquals(CallbackTypes.UNSUPPORTED, CallbackTypes.kind(Mode.class, false));
        final ID proxy = proxy(new OCInvocationCallbacks(new Implementor()));
        try {
            assertTrue(FfmProxyMethods.className(proxy).startsWith("RococoaProxy_Implementor_"));
            assertTrue(implemented(proxy, "greet:name:"));
            assertFalse(implemented(proxy, "mode:"));
        }
        finally {
            Foundation.cfRelease(proxy);
        }
    }

    @Test
    public void testStructureReturnedAfterCollection() {
        // Strongly referenced as the proxy does not keep the Java object
        final OCInvocationCallbacks callbacks = new OCInvocationCallbacks(new Implementor());
        final ID proxy = proxy(callbacks);
        try {
            final CGRect rect = new CGRect();
            rect.size.width = 100;
            rect.size.height = 50;
            for (int i = 0; i < 1000; i++) {
                if (i % 100 == 0) {
                    System.gc();
                }
                final CGRect inset = Foundation.send(proxy, "inset:by:", CGRect.class, rect, (double) i % 10);
                assertEquals(100 - 2 * (i % 10), inset.size.width, 0);
            }
        }
        finally {
            Foundation.cfRelease(proxy);
            Reference.reachabilityFence(callbacks);
        }
    }

    @Test
    public void testCalledOnNativeThread() throws Exception {
        final Implementor implementor = new Implementor();
        final ID proxy = proxy(new OCInvocationCallbacks(implementor));
        try {
            assertTrue(implemented(proxy, "background:"));
            Foundation.send(proxy, "performSelectorInBackground:withObject:", void.class,
                    Foundation.selector("background:"), Foundation.cfString("native"));
            assertTrue(implementor.called.await(10, TimeUnit.SECONDS));
            assertEquals("native", implementor.arg);
        }
        finally {
            Foundation.cfRelease(proxy);
        }
    }

    @Test
    public void testRespondsToSelector() {
        final ID proxy = proxy(new OCInvocationCallbacks(new Implementor()));
        try {
            for (int i = 0; i < 2; i++) {
                // Cached on second iteration
                assertTrue(Foundation.send(proxy, "respondsToSelector:", boolean.class, Foundation.selector("greet:name:")));
                assertTrue(Foundation.send(proxy, "respondsToSelector:", boolean.class, Foundation.selector("sum:")));
                assertTrue(Foundation.send(proxy, "respondsToSelector:", boolean.class, Foundation.selector("hash")));
                assertTrue(Foundation.send(proxy, "respondsToSelector:", boolean.class, Foundation.selector("isEqual:")));
                assertFalse(Foundation.send(proxy, "respondsToSelector:", boolean.class, Foundation.selector("greet:")));
                assertFalse(Foundation.send(proxy, "respondsToSelector:", boolean.class, Foundation.selector("count")));
            }
        }
        finally {
            Foundation.cfRelease(proxy);
        }
    }

    @Test
    public void testExceptionReturnsZero() {
        final ID proxy = proxy(new OCInvocationCallbacks(new Implementor()));
        try {
            assertEquals(0, (int) Foundation.send(proxy, "fails", int.class));
            assertNotNull(uncaught);
            assertTrue(uncaught.getCause() instanceof IllegalStateException);
        }
        finally {
            Foundation.cfRelease(proxy);
        }
    }

    @Test
    public void testDeallocRemovesInstance() {
        final OCInvocationCallbacks callbacks = new OCInvocationCallbacks(new Implementor());
        final int before = FfmProxyMethods.instances();
        final ID proxy = proxy(callbacks);
        assertEquals(before + 1, FfmProxyMethods.instances());
        Foundation.cfRelease(proxy);
        assertEquals(before, FfmProxyMethods.instances());
    }

    @Test
    public void testJavaObjectCollected() throws Exception {
        OCInvocationCallbacks callbacks = new OCInvocationCallbacks(new Implementor());
        final ID proxy = proxy(callbacks);
        final WeakReference<OCInvocationCallbacks> reference = new WeakReference<>(callbacks);
        callbacks = null;
        for (int i = 0; i < 50 && reference.get() != null; i++) {
            System.gc();
            Thread.sleep(10);
        }
        try {
            assumeTrue(reference.get() == null);
            // Returns zero instead of calling a collected JNA callback
            assertNull(Foundation.send(proxy, "greet:name:", String.class, "Hello", "World"));
        }
        finally {
            Foundation.cfRelease(proxy);
        }
    }

    @Test
    public void testNotImplemented() {
        final OCInvocationCallbacks callbacks = new OCInvocationCallbacks(new Implementor());
        final ID proxy = proxy(callbacks);
        try {
            // Implemented by superclass
            assertNotEquals("Java", Foundation.send(proxy, "description", String.class));
            // Return type not supported
            assertFalse(implemented(proxy, "origin"));
        }
        finally {
            Foundation.cfRelease(proxy);
            Reference.reachabilityFence(callbacks);
        }
    }

    @Test
    public void testExceptionReturnsZeroForAllKinds() {
        final OCInvocationCallbacks callbacks = new OCInvocationCallbacks(new Implementor());
        final ID proxy = proxy(callbacks);
        try {
            assertTrue(Foundation.send(proxy, "failsVoid", ID.class).isNull());
            assertTrue(uncaught.getCause() instanceof IllegalStateException);
            uncaught = null;
            final CGRect rect = Foundation.send(proxy, "failsRect", CGRect.class);
            assertEquals(0, rect.size.width, 0);
            assertTrue(uncaught.getCause() instanceof IllegalStateException);
            // Exception in handler is not propagated
            Native.setCallbackExceptionHandler((callback, e) -> {
                throw new IllegalStateException("Expected");
            });
            assertEquals(0, (int) Foundation.send(proxy, "fails", int.class));
        }
        finally {
            Foundation.cfRelease(proxy);
            Reference.reachabilityFence(callbacks);
        }
    }

    @Test
    public void testInstanceWithoutJavaObject() {
        final OCInvocationCallbacks callbacks = new OCInvocationCallbacks(new Implementor());
        final ID proxy = proxy(callbacks);
        final ID objcClass = Foundation.sendReturnsID(proxy, "class");
        // Allocated by Objective-C and not bound to a Java object
        final ID instance = Foundation.sendReturnsID(Foundation.sendReturnsID(objcClass, "alloc"), "init");
        try {
            assertNull(Foundation.send(instance, "greet:name:", String.class, "Hello", "World"));
            assertTrue(Foundation.send(instance, "failsVoid", ID.class).isNull());
        }
        finally {
            Foundation.cfRelease(instance);
            Foundation.cfRelease(proxy);
            Reference.reachabilityFence(callbacks);
        }
    }

    public static class Logged {
        public int answer() {
            return 42;
        }
    }

    public static class Quiet {
        public int answer() {
            return 7;
        }
    }

    @Test
    public void testLogging() {
        final Logger logger = Logger.getLogger("org.rococoa.callback");
        final Level level = logger.getLevel();
        try {
            logger.setLevel(Level.FINEST);
            final OCInvocationCallbacks logged = new OCInvocationCallbacks(new Logged());
            final ID proxy = proxy(logged);
            try {
                assertEquals(42, (int) Foundation.send(proxy, "answer", int.class));
            }
            finally {
                Foundation.cfRelease(proxy);
                Reference.reachabilityFence(logged);
            }
            logger.setLevel(Level.INFO);
            final OCInvocationCallbacks quiet = new OCInvocationCallbacks(new Quiet());
            final ID other = proxy(quiet);
            try {
                assertEquals(7, (int) Foundation.send(other, "answer", int.class));
            }
            finally {
                Foundation.cfRelease(other);
                Reference.reachabilityFence(quiet);
            }
        }
        finally {
            logger.setLevel(level);
        }
    }
}
