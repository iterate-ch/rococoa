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
import com.sun.jna.Structure;
import org.rococoa.spi.Signatures;
import org.rococoa.spi.TypedMessageSender;

import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.foreign.SegmentAllocator;
import java.lang.foreign.StructLayout;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Arrays;

/**
 * Binds <code>objc_msgSend</code> once per signature with a Panama Foreign Function &amp; Memory API downcall handle.
 */
public class FfmMessageSender extends TypedMessageSender {

    private final Linker linker = Linker.nativeLinker();
    private final MemorySegment function = MemorySegment.ofAddress(
            Pointer.nativeValue(library.getFunction("objc_msgSend")));
    /**
     * Structures not returned in registers on x86_64 require <code>objc_msgSend_stret</code>
     */
    private final MemorySegment stret = AARCH64 ? null : MemorySegment.ofAddress(
            Pointer.nativeValue(library.getFunction("objc_msgSend_stret")));

    private static final boolean AARCH64 = "aarch64".equalsIgnoreCase(System.getProperty("os.arch").trim());
    /**
     * Structures larger than 16 bytes are returned in memory on x86_64
     */
    private static final long X86_64_MAX_REGISTER_RETURN = 16;

    private static final MethodHandle INVOKE;

    static {
        try {
            INVOKE = MethodHandles.lookup().findVirtual(StructureCall.class, "invoke",
                    MethodType.methodType(Object.class, Object[].class));
        }
        catch (NoSuchMethodException | IllegalAccessException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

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

    @Override
    protected boolean supportsStructures() {
        return true;
    }

    @Override
    protected MethodHandle bindStructures(final Class<?>[] types) {
        final MemoryLayout[] layouts = new MemoryLayout[types.length];
        for (int i = 0; i < types.length; i++) {
            if (Structure.class.isAssignableFrom(types[i])) {
                layouts[i] = StructureLayouts.layout(types[i].asSubclass(Structure.class));
                if (layouts[i] == null) {
                    return null;
                }
            }
            else if (types[i] != void.class) {
                layouts[i] = layout(Signatures.kind(types[i]));
            }
        }
        final MemoryLayout[] arguments = Arrays.copyOfRange(layouts, 1, layouts.length);
        final FunctionDescriptor descriptor = types[0] == void.class
                ? FunctionDescriptor.ofVoid(arguments) : FunctionDescriptor.of(layouts[0], arguments);
        final boolean memory = !AARCH64 && layouts[0] instanceof StructLayout
                && layouts[0].byteSize() > X86_64_MAX_REGISTER_RETURN;
        final MethodHandle downcall = linker.downcallHandle(memory ? stret : function, descriptor);
        final boolean structureReturn = Structure.class.isAssignableFrom(types[0]);
        final MethodHandle spread = downcall.asType(downcall.type().generic())
                .asSpreader(Object[].class, downcall.type().parameterCount());
        final StructureCall call = new StructureCall(spread, structureReturn ? types[0].asSubclass(Structure.class) : null,
                types.length - 1);
        return INVOKE.bindTo(call).asCollector(Object[].class, types.length - 1)
                .asType(MethodType.genericMethodType(types.length - 1));
    }

    /**
     * Converts structures to memory segments of their native memory
     */
    private static final class StructureCall {
        private final MethodHandle downcall;
        /**
         * Structure type returned or null
         */
        private final Class<? extends Structure> returnType;
        private final int count;

        StructureCall(final MethodHandle downcall, final Class<? extends Structure> returnType, final int count) {
            this.downcall = downcall;
            this.returnType = returnType;
            this.count = count;
        }

        Object invoke(final Object[] args) throws Throwable {
            // Allocator for structure returned is passed first
            final int offset = returnType != null ? 1 : 0;
            final Object[] nativeArgs = new Object[count + offset];
            for (int i = 0; i < count; i++) {
                nativeArgs[i + offset] = args[i] instanceof Structure ? segment((Structure) args[i], true) : args[i];
            }
            if (returnType == null) {
                return (Object) downcall.invokeExact(nativeArgs);
            }
            final Structure result = StructureLayouts.newInstance(returnType);
            nativeArgs[0] = SegmentAllocator.prefixAllocator(segment(result, false));
            final Object ignored = (Object) downcall.invokeExact(nativeArgs);
            result.read();
            return result;
        }

        private static MemorySegment segment(final Structure structure, final boolean write) {
            if (write) {
                structure.write();
            }
            return MemorySegment.ofAddress(Pointer.nativeValue(structure.getPointer())).reinterpret(structure.size());
        }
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
