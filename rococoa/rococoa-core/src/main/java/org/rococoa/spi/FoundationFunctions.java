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

/**
 * Plain C functions from Core Foundation and the Objective-C runtime used by {@link org.rococoa.Foundation}
 * on hot paths (object ownership and string conversion). Pointers (<code>CFTypeRef</code>, <code>id</code>,
 * <code>Class</code>, <code>SEL</code>) and <code>CFIndex</code> are passed as <code>long</code>.
 * <p>
 * The built-in implementation binds with JNA interface mapping. Faster implementations are provided by a
 * {@link NativeBackend} such as <code>rococoa-direct</code> (JNA direct mapping) or <code>rococoa-ffm</code>
 * (Panama FFM).
 */
public interface FoundationFunctions {

    /**
     * <code>CFStringCreateWithBytes(NULL, bytes, bytes.length, encoding, false)</code>
     *
     * @return New CFString to be released by the caller
     */
    long CFStringCreateWithBytes(byte[] bytes, int encoding);

    /**
     * @param buffer Filled with the nul-terminated string in the given encoding
     * @return False if the conversion failed or the buffer is too small
     */
    boolean CFStringGetCString(long string, byte[] buffer, int encoding);

    /**
     * @return Number of UTF-16 code units
     */
    long CFStringGetLength(long string);

    long CFRetain(long cf);

    void CFRelease(long cf);

    long CFGetRetainCount(long cf);

    /**
     * @return Class or 0 if not found
     */
    long objc_getClass(String name);

    /**
     * @return Class of object without sending a message
     */
    long object_getClass(long object);

    long sel_registerName(String name);
}
