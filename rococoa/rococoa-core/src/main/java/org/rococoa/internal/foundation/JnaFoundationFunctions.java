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

package org.rococoa.internal.foundation;

import org.rococoa.ID;
import org.rococoa.internal.FoundationLibrary;

/**
 * Delegates to the JNA interface mapping {@link FoundationLibrary}.
 */
public final class JnaFoundationFunctions implements FoundationFunctions {

    private final FoundationLibrary library;

    public JnaFoundationFunctions(final FoundationLibrary library) {
        this.library = library;
    }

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
        return library.CFGetRetainCount(ID.fromLong(cf)).longValue();
    }

    @Override
    public long objc_getClass(final String name) {
        return library.objc_getClass(name).longValue();
    }

    @Override
    public long sel_registerName(final String name) {
        return library.sel_registerName(name).longValue();
    }
}
