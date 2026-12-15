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

import com.sun.jna.Pointer;
import org.rococoa.spi.TypedMessageSender;

import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;

/**
 * Binds <code>objc_msgSend</code> once per signature with a Panama Foreign Function &amp; Memory API downcall handle.
 */
public class FfmMessageSender extends TypedMessageSender {

    private final Linker linker = Linker.nativeLinker();
    private final MemorySegment function = MemorySegment.ofAddress(
            Pointer.nativeValue(library.getFunction("objc_msgSend")));

    @Override
    protected MethodHandle bind(final String key) {
        return linker.downcallHandle(function, descriptor(key));
    }

    @Override
    protected boolean supportsVariadic() {
        return true;
    }

    @Override
    protected MethodHandle bindVariadic(final String key, final int fixed) {
        // Receiver and selector precede the fixed arguments
        return linker.downcallHandle(function, descriptor(key), Linker.Option.firstVariadicArg(2 + fixed));
    }

    private static FunctionDescriptor descriptor(final String key) {
        final MemoryLayout[] arguments = new MemoryLayout[key.length() - 1];
        for (int i = 1; i < key.length(); i++) {
            arguments[i - 1] = layout(key.charAt(i));
        }
        return key.charAt(0) == 'V'
                ? FunctionDescriptor.ofVoid(arguments)
                : FunctionDescriptor.of(layout(key.charAt(0)), arguments);
    }

    private static MemoryLayout layout(final char kind) {
        switch (kind) {
            case 'B':
                return ValueLayout.JAVA_BYTE;
            case 'S':
                return ValueLayout.JAVA_SHORT;
            case 'I':
                return ValueLayout.JAVA_INT;
            case 'J':
                return ValueLayout.JAVA_LONG;
            case 'F':
                return ValueLayout.JAVA_FLOAT;
            case 'D':
                return ValueLayout.JAVA_DOUBLE;
            default:
                throw new IllegalArgumentException(String.valueOf(kind));
        }
    }
}
