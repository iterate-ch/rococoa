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

import com.sun.jna.NativeLong;
import com.sun.jna.NativeMapped;
import com.sun.jna.Pointer;
import com.sun.jna.ptr.ByReference;
import org.rococoa.Foundation;
import org.rococoa.ID;
import org.rococoa.IDByReference;
import org.rococoa.ObjCObject;
import org.rococoa.ObjCObjectByReference;
import org.rococoa.Rococoa;
import org.rococoa.RococoaException;
import org.rococoa.Selector;
import org.rococoa.SelectorByReference;

/**
 * Converts arguments and results of Java methods called from Objective-C to and from primitive values of the kinds
 * of {@link Signatures}. Matches the conversions of messages forwarded with <code>NSInvocation</code>.
 */
public final class CallbackTypes {

    /**
     * Kind of types not supported
     */
    public static final char UNSUPPORTED = 0;

    private CallbackTypes() {
    }

    /**
     * @param type   Parameter or return type of Java method
     * @param result True for return type
     * @return Kind of {@link Signatures} or {@link #UNSUPPORTED}
     */
    public static char kind(final Class<?> type, final boolean result) {
        if (type == void.class) {
            return result ? 'V' : UNSUPPORTED;
        }
        if (type == boolean.class || type == Boolean.class || type == byte.class || type == Byte.class) {
            // Cocoa BOOL is defined as signed char
            return 'B';
        }
        if (type == short.class || type == Short.class) {
            return 'S';
        }
        if (type == int.class || type == Integer.class) {
            return 'I';
        }
        if (type == long.class || type == Long.class) {
            return 'J';
        }
        if (type == float.class || type == Float.class) {
            return 'F';
        }
        if (type == double.class || type == Double.class) {
            return 'D';
        }
        if (type == String.class || ObjCObject.class.isAssignableFrom(type) || type == Pointer.class
                || NativeLong.class.isAssignableFrom(type)) {
            // Includes ID and Selector
            return 'J';
        }
        if (type == IDByReference.class || type == ObjCObjectByReference.class || type == SelectorByReference.class) {
            // Out parameters only
            return result ? UNSUPPORTED : 'J';
        }
        if (NativeMapped.class.isAssignableFrom(type)) {
            final Class<?> nativeType;
            try {
                nativeType = ((NativeMapped) newInstance(type)).nativeType();
            }
            catch (RococoaException e) {
                // No default constructor such as for enumerations
                return UNSUPPORTED;
            }
            if (nativeType == Float.class || nativeType == float.class) {
                return 'F';
            }
            if (nativeType == Double.class || nativeType == double.class) {
                return 'D';
            }
            if (nativeType == Integer.class || nativeType == int.class) {
                return 'I';
            }
            if (nativeType == Long.class || nativeType == long.class) {
                return 'J';
            }
        }
        return UNSUPPORTED;
    }

    /**
     * @param type  Parameter type of Java method
     * @param value Native value of {@link #kind(Class, boolean) kind}
     * @return Argument for Java method
     */
    @SuppressWarnings("unchecked")
    public static Object toJava(final Class<?> type, final Object value) {
        if (type == boolean.class || type == Boolean.class) {
            return (Byte) value != 0;
        }
        if (type.isPrimitive() || type.isInstance(value)) {
            // Boxed primitives
            return value;
        }
        if (NativeMapped.class.isAssignableFrom(type) && !NativeLong.class.isAssignableFrom(type)
                && !ByReference.class.isAssignableFrom(type)) {
            return ((NativeMapped) newInstance(type)).fromNative(value, null);
        }
        final long address = (Long) value;
        if (type == Selector.class) {
            // Not dereferenced as it may not be a registered selector
            return Foundation.selector(new NativeLong(address));
        }
        if (type == NativeLong.class) {
            return new NativeLong(address);
        }
        if (type == ID.class) {
            return address == 0 ? null : ID.fromLong(address);
        }
        if (NativeLong.class.isAssignableFrom(type)) {
            // Subclasses such as NSInteger, NSUInteger or CFIndex
            final NativeLong result = (NativeLong) newInstance(type);
            result.setValue(address);
            return result;
        }
        if (address == 0) {
            return null;
        }
        if (type == String.class) {
            return Foundation.toString(ID.fromLong(address));
        }
        if (ObjCObject.class.isAssignableFrom(type)) {
            return Rococoa.wrap(ID.fromLong(address), (Class<? extends ObjCObject>) type);
        }
        if (type == Pointer.class) {
            return new Pointer(address);
        }
        if (ByReference.class.isAssignableFrom(type)) {
            // Backed by the memory of the caller such that values set are visible to the caller
            final ByReference reference = (ByReference) newInstance(type);
            reference.setPointer(new Pointer(address));
            return reference;
        }
        throw new IllegalArgumentException(type.getName());
    }

    /**
     * @param type   Return type of Java method
     * @param kind   Kind of type
     * @param result Value returned from Java method
     * @return Native value of kind
     */
    public static Object toNative(final Class<?> type, final char kind, final Object result) {
        if (kind == 'V') {
            return null;
        }
        if (result == null) {
            return zero(kind);
        }
        if (result instanceof Boolean) {
            return (Boolean) result ? (byte) 1 : (byte) 0;
        }
        if (type.isPrimitive() || result instanceof Number && !(result instanceof NativeMapped)) {
            return result;
        }
        if (result instanceof String) {
            final ID string = Foundation.cfString((String) result);
            Foundation.sendReturnsID(string, "autorelease");
            return string.longValue();
        }
        if (result instanceof ObjCObject) {
            return ((ObjCObject) result).id().longValue();
        }
        if (result instanceof Pointer) {
            return Pointer.nativeValue((Pointer) result);
        }
        if (result instanceof NativeLong) {
            return ((NativeLong) result).longValue();
        }
        final Number value = (Number) ((NativeMapped) result).toNative();
        switch (kind) {
            case 'F':
                return value.floatValue();
            case 'D':
                return value.doubleValue();
            case 'I':
                return value.intValue();
            default:
                return value.longValue();
        }
    }

    /**
     * @return Zero of kind
     */
    public static Object zero(final char kind) {
        switch (kind) {
            case 'B':
                return (byte) 0;
            case 'S':
                return (short) 0;
            case 'I':
                return 0;
            case 'J':
                return 0L;
            case 'F':
                return 0f;
            case 'D':
                return 0d;
            default:
                return null;
        }
    }

    private static Object newInstance(final Class<?> type) {
        try {
            return type.getDeclaredConstructor().newInstance();
        }
        catch (ReflectiveOperationException e) {
            throw new RococoaException("Could not instantiate " + type, e);
        }
    }
}
