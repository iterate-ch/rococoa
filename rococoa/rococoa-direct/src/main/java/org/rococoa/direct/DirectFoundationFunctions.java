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

package org.rococoa.direct;

import com.sun.jna.Native;
import com.sun.jna.NativeLibrary;
import org.rococoa.spi.FoundationFunctions;

/**
 * Binds with JNA direct mapping ({@link Native#register(Class, NativeLibrary)}).
 */
public final class DirectFoundationFunctions implements FoundationFunctions {

    private static final class Natives {
        static {
            Native.register(Natives.class, NativeLibrary.getInstance("Foundation"));
        }

        static native long CFStringCreateWithBytes(long allocator, byte[] bytes, long numBytes, int encoding, byte isExternalRepresentation);

        static native byte CFStringGetCString(long string, byte[] buffer, long bufferSize, int encoding);

        static native long CFStringGetLength(long string);

        static native long CFRetain(long cf);

        static native void CFRelease(long cf);

        static native long CFGetRetainCount(long cf);

        /**
         * String converted with <code>jna.encoding</code> (UTF-8, set by Foundation)
         */
        static native long objc_getClass(String name);

        static native long object_getClass(long object);

        static native long sel_registerName(String name);
    }

    @Override
    public long CFStringCreateWithBytes(final byte[] bytes, final int encoding) {
        return Natives.CFStringCreateWithBytes(0L, bytes, bytes.length, encoding, (byte) 0);
    }

    @Override
    public boolean CFStringGetCString(final long string, final byte[] buffer, final int encoding) {
        return Natives.CFStringGetCString(string, buffer, buffer.length, encoding) != 0;
    }

    @Override
    public long CFStringGetLength(final long string) {
        return Natives.CFStringGetLength(string);
    }

    @Override
    public long CFRetain(final long cf) {
        return Natives.CFRetain(cf);
    }

    @Override
    public void CFRelease(final long cf) {
        Natives.CFRelease(cf);
    }

    @Override
    public long CFGetRetainCount(final long cf) {
        return Natives.CFGetRetainCount(cf);
    }

    @Override
    public long objc_getClass(final String name) {
        return Natives.objc_getClass(name);
    }

    @Override
    public long object_getClass(final long object) {
        return Natives.object_getClass(object);
    }

    @Override
    public long sel_registerName(final String name) {
        return Natives.sel_registerName(name);
    }
}
