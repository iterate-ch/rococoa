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

import com.sun.jna.NativeLibrary;
import com.sun.jna.Pointer;
import org.rococoa.RococoaException;
import org.rococoa.spi.FoundationFunctions;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.invoke.MethodHandle;

import static java.lang.foreign.ValueLayout.*;

/**
 * Binds with Panama FFM downcall handles held in static final fields so that the JIT can inline them.
 * <p>
 * Byte arrays and strings are copied to and from native memory in a confined arena. Calls are deliberately not
 * marked critical because releasing an object or converting a string may call back into Java (e.g. for Java
 * objects proxied to Objective-C).
 */
public final class FfmFoundationFunctions implements FoundationFunctions {

    private static final NativeLibrary FOUNDATION = NativeLibrary.getInstance("Foundation");

    private static final MethodHandle CF_STRING_CREATE_WITH_BYTES = downcall("CFStringCreateWithBytes",
            FunctionDescriptor.of(JAVA_LONG, JAVA_LONG, ADDRESS, JAVA_LONG, JAVA_INT, JAVA_BYTE));
    private static final MethodHandle CF_STRING_GET_C_STRING = downcall("CFStringGetCString",
            FunctionDescriptor.of(JAVA_BYTE, JAVA_LONG, ADDRESS, JAVA_LONG, JAVA_INT));
    private static final MethodHandle CF_STRING_GET_LENGTH = downcall("CFStringGetLength",
            FunctionDescriptor.of(JAVA_LONG, JAVA_LONG));
    private static final MethodHandle CF_RETAIN = downcall("CFRetain",
            FunctionDescriptor.of(JAVA_LONG, JAVA_LONG));
    private static final MethodHandle CF_RELEASE = downcall("CFRelease",
            FunctionDescriptor.ofVoid(JAVA_LONG));
    private static final MethodHandle CF_GET_RETAIN_COUNT = downcall("CFGetRetainCount",
            FunctionDescriptor.of(JAVA_LONG, JAVA_LONG));
    private static final MethodHandle OBJC_GET_CLASS = downcall("objc_getClass",
            FunctionDescriptor.of(JAVA_LONG, ADDRESS));
    private static final MethodHandle OBJECT_GET_CLASS = downcall("object_getClass",
            FunctionDescriptor.of(JAVA_LONG, JAVA_LONG));
    private static final MethodHandle SEL_REGISTER_NAME = downcall("sel_registerName",
            FunctionDescriptor.of(JAVA_LONG, ADDRESS));

    private static MethodHandle downcall(final String name, final FunctionDescriptor descriptor) {
        return Linker.nativeLinker().downcallHandle(
                MemorySegment.ofAddress(Pointer.nativeValue(FOUNDATION.getFunction(name))), descriptor);
    }

    private static RococoaException wrap(final Throwable e) {
        if (e instanceof RuntimeException) {
            throw (RuntimeException) e;
        }
        if (e instanceof Error) {
            throw (Error) e;
        }
        return new RococoaException(e);
    }

    @Override
    public long CFStringCreateWithBytes(final byte[] bytes, final int encoding) {
        try (Arena arena = Arena.ofConfined()) {
            final MemorySegment segment = arena.allocateFrom(JAVA_BYTE, bytes);
            return (long) CF_STRING_CREATE_WITH_BYTES.invokeExact(0L, segment, (long) bytes.length, encoding, (byte) 0);
        } catch (Throwable e) {
            throw wrap(e);
        }
    }

    @Override
    public boolean CFStringGetCString(final long string, final byte[] buffer, final int encoding) {
        try (Arena arena = Arena.ofConfined()) {
            final MemorySegment segment = arena.allocate(buffer.length);
            final byte ok = (byte) CF_STRING_GET_C_STRING.invokeExact(string, segment, (long) buffer.length, encoding);
            if (ok == 0) {
                return false;
            }
            MemorySegment.copy(segment, JAVA_BYTE, 0, buffer, 0, buffer.length);
            return true;
        } catch (Throwable e) {
            throw wrap(e);
        }
    }

    @Override
    public long CFStringGetLength(final long string) {
        try {
            return (long) CF_STRING_GET_LENGTH.invokeExact(string);
        } catch (Throwable e) {
            throw wrap(e);
        }
    }

    @Override
    public long CFRetain(final long cf) {
        try {
            return (long) CF_RETAIN.invokeExact(cf);
        } catch (Throwable e) {
            throw wrap(e);
        }
    }

    @Override
    public void CFRelease(final long cf) {
        try {
            CF_RELEASE.invokeExact(cf);
        } catch (Throwable e) {
            throw wrap(e);
        }
    }

    @Override
    public long CFGetRetainCount(final long cf) {
        try {
            return (long) CF_GET_RETAIN_COUNT.invokeExact(cf);
        } catch (Throwable e) {
            throw wrap(e);
        }
    }

    @Override
    public long objc_getClass(final String name) {
        try (Arena arena = Arena.ofConfined()) {
            return (long) OBJC_GET_CLASS.invokeExact(arena.allocateFrom(name));
        } catch (Throwable e) {
            throw wrap(e);
        }
    }

    @Override
    public long object_getClass(final long object) {
        try {
            return (long) OBJECT_GET_CLASS.invokeExact(object);
        } catch (Throwable e) {
            throw wrap(e);
        }
    }

    @Override
    public long sel_registerName(final String name) {
        try (Arena arena = Arena.ofConfined()) {
            return (long) SEL_REGISTER_NAME.invokeExact(arena.allocateFrom(name));
        } catch (Throwable e) {
            throw wrap(e);
        }
    }
}
