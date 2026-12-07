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

import com.sun.jna.Library;
import org.rococoa.ID;

/**
 * JNA interface mapping for {@link JnaFoundationFunctions} with <code>CFIndex</code> declared as <code>long</code>
 * to match the 64-bit ABI. {@link org.rococoa.internal.FoundationLibrary} keeps its original signatures for
 * compatibility.
 */
interface CoreFoundationLibrary extends Library {

    ID CFStringCreateWithBytes(ID allocator, byte[] bytes, long numBytes, int encoding, byte isExternalRepresentation);

    byte CFStringGetCString(ID string, byte[] buffer, long bufferSize, int encoding);

    long CFStringGetLength(ID string);

    ID CFRetain(ID cf);

    void CFRelease(ID cf);

    long CFGetRetainCount(ID cf);

    ID objc_getClass(String name);

    ID object_getClass(ID object);

    ID sel_registerName(String name);
}
