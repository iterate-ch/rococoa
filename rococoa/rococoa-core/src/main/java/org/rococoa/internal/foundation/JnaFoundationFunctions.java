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

package org.rococoa.internal.foundation;

import com.sun.jna.Native;
import org.rococoa.ID;
import org.rococoa.spi.FoundationFunctions;

/**
 * Binds with JNA interface mapping ({@link CoreFoundationLibrary}).
 */
public final class JnaFoundationFunctions implements FoundationFunctions {

    private final CoreFoundationLibrary library = Native.load("Foundation", CoreFoundationLibrary.class);

    @Override
    public long CFStringCreateWithBytes(final byte[] bytes, final int encoding) {
        return library.CFStringCreateWithBytes(null, bytes, bytes.length, encoding, (byte) 0).longValue();
    }

    @Override
    public boolean CFStringGetCString(final long string, final byte[] buffer, final int encoding) {
        return library.CFStringGetCString(ID.fromLong(string), buffer, buffer.length, encoding) != 0;
    }

    @Override
    public long CFStringGetLength(final long string) {
        return library.CFStringGetLength(ID.fromLong(string));
    }

    @Override
    public long CFRetain(final long cf) {
        return library.CFRetain(ID.fromLong(cf)).longValue();
    }

    @Override
    public void CFRelease(final long cf) {
        library.CFRelease(ID.fromLong(cf));
    }

    @Override
    public long CFGetRetainCount(final long cf) {
        return library.CFGetRetainCount(ID.fromLong(cf));
    }

    @Override
    public long objc_getClass(final String name) {
        return library.objc_getClass(name).longValue();
    }

    @Override
    public long object_getClass(final long object) {
        return library.object_getClass(ID.fromLong(object)).longValue();
    }

    @Override
    public long sel_registerName(final String name) {
        return library.sel_registerName(name).longValue();
    }
}
