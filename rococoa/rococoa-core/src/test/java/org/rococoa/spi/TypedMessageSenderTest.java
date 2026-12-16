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

package org.rococoa.spi;

import org.junit.Test;
import org.rococoa.Foundation;
import org.rococoa.ID;
import org.rococoa.RococoaException;
import org.rococoa.Selector;
import org.rococoa.spi.AbstractMessageSenderTest.CGRect;

import java.io.IOException;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Collections;

import static org.junit.Assert.*;

public class TypedMessageSenderTest {

    /**
     * Never sends a message but binds handles returning zero or throwing
     */
    private static class FakeSender extends TypedMessageSender {
        boolean variadic;
        boolean structures;
        /**
         * Thrown by bound handles or null to return zero
         */
        Throwable failure;
        /**
         * Thrown by {@link #bindStructures(Class[])}
         */
        RuntimeException bindFailure;
        boolean bindNull;

        @Override
        protected MethodHandle bind(final String key) {
            return handle(Signatures.methodType(key));
        }

        @Override
        protected boolean supportsVariadic() {
            return variadic;
        }

        @Override
        protected MethodHandle bindVariadic(final String key, final int fixed) {
            return handle(Signatures.methodType(key));
        }

        @Override
        protected boolean supportsStructures() {
            return structures;
        }

        @Override
        protected MethodHandle bindStructures(final Class<?>[] types) {
            if (bindFailure != null) {
                throw bindFailure;
            }
            if (bindNull) {
                return null;
            }
            final Class<?>[] parameters = new Class<?>[types.length - 1];
            System.arraycopy(types, 1, parameters, 0, parameters.length);
            return handle(MethodType.methodType(types[0], parameters));
        }

        private MethodHandle handle(final MethodType type) {
            final MethodHandle result;
            if (failure != null) {
                result = MethodHandles.insertArguments(MethodHandles.throwException(type.returnType(), Throwable.class), 0, failure);
            }
            else if (type.returnType() == void.class) {
                result = MethodHandles.constant(Object.class, null).asType(MethodType.methodType(void.class));
            }
            else if (type.returnType().isPrimitive()) {
                result = MethodHandles.constant(type.returnType(),
                        TypedMessageSender.zero(Signatures.kind(type.returnType())));
            }
            else {
                result = MethodHandles.constant(type.returnType(), null);
            }
            return MethodHandles.dropArguments(result, 0, type.parameterList());
        }
    }

    /**
     * Receiver never messaged by fake sender
     */
    private static final ID RECEIVER = ID.fromLong(1);

    @Test
    public void testSignatureKey() {
        assertEquals("VJJ", TypedMessageSender.key(1L));
        assertEquals("IJJ", TypedMessageSender.key(4L));
        // Return D, arguments B J F
        assertEquals("DJJBJF", TypedMessageSender.key(((7L << 3 | 2L) << 3 | 5L) << 3 | 6L));
    }

    @Test
    public void testSignatureKinds() {
        for (char kind : "VBSIJFD".toCharArray()) {
            assertEquals(kind, Signatures.kind(Signatures.type(kind)));
        }
        assertThrows(IllegalArgumentException.class, () -> Signatures.kind(boolean.class));
        assertThrows(IllegalArgumentException.class, () -> Signatures.type('Z'));
    }

    @Test
    public void testZero() {
        assertEquals((byte) 0, TypedMessageSender.zero('B'));
        assertEquals((short) 0, TypedMessageSender.zero('S'));
        assertEquals(0, TypedMessageSender.zero('I'));
        assertEquals(0L, TypedMessageSender.zero('J'));
        assertEquals(0f, TypedMessageSender.zero('F'));
        assertEquals(0d, TypedMessageSender.zero('D'));
        assertNull(TypedMessageSender.zero('V'));
    }

    @Test
    public void testPromote() {
        assertEquals('I', TypedMessageSender.promote('B'));
        assertEquals('I', TypedMessageSender.promote('S'));
        assertEquals('D', TypedMessageSender.promote('F'));
        assertEquals('J', TypedMessageSender.promote('J'));
        assertEquals(1, TypedMessageSender.promote((Object) (byte) 1));
        assertEquals(1, TypedMessageSender.promote((Object) (short) 1));
        assertEquals(1.5d, TypedMessageSender.promote((Object) 1.5f));
        assertEquals(1L, TypedMessageSender.promote((Object) 1L));
    }

    @Test
    public void testFixedArguments() {
        assertEquals(0, TypedMessageSender.fixedArguments(Foundation.selector("description")));
        assertEquals(2, TypedMessageSender.fixedArguments(Foundation.selector("a:b:")));
        // Name not known
        assertEquals(-1, TypedMessageSender.fixedArguments(new Selector(null, 0)));
    }

    @Test
    public void testBindDefaultsNotSupported() {
        final TypedMessageSender sender = new TypedMessageSender() {
            @Override
            protected MethodHandle bind(final String key) {
                throw new UnsupportedOperationException();
            }
        };
        assertFalse(sender.supportsVariadic());
        assertFalse(sender.supportsStructures());
        assertThrows(UnsupportedOperationException.class, () -> sender.bindVariadic("VJJ", 0));
        assertThrows(UnsupportedOperationException.class, () -> sender.bindStructures(new Class<?>[]{void.class, long.class, long.class}));
    }

    @Test
    public void testUnhandled() {
        final FakeSender sender = new FakeSender();
        sender.variadic = true;
        sender.structures = true;
        // No selector
        assertSame(MessageSender.UNHANDLED, sender.send(int.class, RECEIVER, null, false, null));
        // Return type not supported
        assertSame(MessageSender.UNHANDLED, sender.send(char.class, RECEIVER, Foundation.selector("a"), false, null));
        // Structure returned from variadic method
        assertSame(MessageSender.UNHANDLED, sender.send(CGRect.class, RECEIVER, Foundation.selector("a:"), true, new Object[]{1}));
        // Structure passed to variadic method
        assertSame(MessageSender.UNHANDLED, sender.send(int.class, RECEIVER, Foundation.selector("a:"), true, new Object[]{1, new CGRect()}));
        // Too many arguments
        assertSame(MessageSender.UNHANDLED, sender.send(int.class, RECEIVER, Foundation.selector("a:"), false,
                Collections.nCopies(TypedMessageSender.MAX_ARGUMENTS + 1, 1).toArray()));
        // Unknown number of fixed arguments
        assertSame(MessageSender.UNHANDLED, sender.send(int.class, RECEIVER, new Selector(null, 0), true, null));
        // Missing fixed argument with no arguments at all
        assertSame(MessageSender.UNHANDLED, sender.send(int.class, RECEIVER, Foundation.selector("a:"), true, null));
        // Argument not supported
        assertSame(MessageSender.UNHANDLED, sender.send(int.class, RECEIVER, Foundation.selector("a:"), false, new Object[]{'c'}));
        // Argument not supported with structure
        assertSame(MessageSender.UNHANDLED, sender.send(int.class, RECEIVER, Foundation.selector("a:b:"), false, new Object[]{new CGRect(), 'c'}));
        // Structure returned with nil receiver
        assertSame(MessageSender.UNHANDLED, sender.send(CGRect.class, null, Foundation.selector("a"), false, null));
        assertSame(MessageSender.UNHANDLED, sender.send(CGRect.class, ID.fromLong(0), Foundation.selector("a"), false, null));
    }

    @Test
    public void testSend() {
        final FakeSender sender = new FakeSender();
        sender.variadic = true;
        sender.structures = true;
        assertEquals(0, sender.send(int.class, RECEIVER, Foundation.selector("a:"), false, new Object[]{1}));
        assertEquals(0, sender.send(int.class, RECEIVER, Foundation.selector("a:"), true, new Object[]{1, 2f}));
        assertNull(sender.send(void.class, RECEIVER, Foundation.selector("a:"), false, new Object[]{new CGRect()}));
        assertEquals(0d, sender.send(double.class, RECEIVER, Foundation.selector("a:b:"), false, new Object[]{new CGRect(), 1}));
        assertNull(sender.send(CGRect.class, RECEIVER, Foundation.selector("a"), false, null));
    }

    @Test
    public void testStructuresNotSupportedByBackend() {
        final FakeSender sender = new FakeSender();
        sender.structures = true;
        sender.bindNull = true;
        assertSame(MessageSender.UNHANDLED, sender.send(int.class, RECEIVER, Foundation.selector("a:"), false, new Object[]{new CGRect()}));
        // Failure binding is not propagated
        sender.bindNull = false;
        sender.bindFailure = new IllegalArgumentException("Expected");
        assertSame(MessageSender.UNHANDLED, sender.send(long.class, RECEIVER, Foundation.selector("a:"), false, new Object[]{new CGRect()}));
        // Structures not supported
        sender.structures = false;
        assertSame(MessageSender.UNHANDLED, sender.send(short.class, RECEIVER, Foundation.selector("a:"), false, new Object[]{new CGRect()}));
    }

    @Test
    public void testExceptions() {
        final IOException checked = new IOException("Expected");
        final FakeSender sender = new FakeSender();
        sender.structures = true;
        sender.failure = checked;
        assertSame(checked, assertThrows(RococoaException.class,
                () -> sender.send(int.class, RECEIVER, Foundation.selector("a"), false, null)).getCause());
        assertSame(checked, assertThrows(RococoaException.class,
                () -> sender.send(int.class, RECEIVER, Foundation.selector("a:"), false, new Object[]{new CGRect()})).getCause());
        final IllegalStateException unchecked = new IllegalStateException("Expected");
        final FakeSender other = new FakeSender();
        other.structures = true;
        other.failure = unchecked;
        assertSame(unchecked, assertThrows(IllegalStateException.class,
                () -> other.send(int.class, RECEIVER, Foundation.selector("a"), false, null)));
        assertSame(unchecked, assertThrows(IllegalStateException.class,
                () -> other.send(int.class, RECEIVER, Foundation.selector("a:"), false, new Object[]{new CGRect()})));
    }
}
