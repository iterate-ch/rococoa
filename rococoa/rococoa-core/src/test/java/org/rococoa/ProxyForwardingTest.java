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
import com.sun.jna.Native;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.rococoa.internal.OCInvocationCallbacks;
import org.rococoa.test.RococoaTestCase;

import static org.junit.Assert.*;

/**
 * Messages forwarded to Java objects with <code>NSInvocation</code>
 */
public class ProxyForwardingTest extends RococoaTestCase {

    public static class Implementor {
        public String greet(String name) {
            return "Hello " + name;
        }

        public int fails() {
            throw new IllegalStateException("Expected");
        }

        /**
         * Mapped to Objective-C type but not supported as result
         */
        public char letter() {
            return 'a';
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

    @Test
    public void testFailureImplementingMethodsKeepsForwarding() {
        final OCInvocationCallbacks callbacks = new OCInvocationCallbacks(new Implementor());
        final ID proxy = Foundation.newOCProxy(callbacks, (id, c) -> {
            throw new IllegalStateException("Expected");
        });
        try {
            assertEquals("Hello World", Foundation.send(proxy, "greet:", String.class, "World"));
        }
        finally {
            Foundation.cfRelease(proxy);
        }
    }

    @Test
    public void testExceptionInMethod() {
        final OCInvocationCallbacks callbacks = new OCInvocationCallbacks(new Implementor());
        final ID proxy = Foundation.newOCProxy(callbacks, null);
        try {
            assertEquals(0, (int) Foundation.send(proxy, "fails", int.class));
            assertTrue(uncaught instanceof RococoaException);
            assertTrue(uncaught.getCause() instanceof IllegalStateException);
        }
        finally {
            Foundation.cfRelease(proxy);
        }
    }

    @Test
    public void testResultNotSupported() {
        final OCInvocationCallbacks callbacks = new OCInvocationCallbacks(new Implementor());
        final ID proxy = Foundation.newOCProxy(callbacks, null);
        try {
            Foundation.send(proxy, "letter", short.class);
            assertTrue(uncaught instanceof RococoaException);
            assertTrue(uncaught.getCause() instanceof UnsupportedOperationException);
        }
        finally {
            Foundation.cfRelease(proxy);
        }
    }
}
