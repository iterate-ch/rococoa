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

package org.rococoa.generator;

import java.util.Objects;

/**
 * Java type referenced from generated code identified by its qualified name
 */
public final class JType {

    private static final String FOUNDATION = "org.rococoa.cocoa.foundation.";

    public static final JType VOID = new JType("void");
    public static final JType BOOLEAN = new JType("boolean");
    public static final JType BYTE = new JType("byte");
    public static final JType CHAR = new JType("char");
    public static final JType SHORT = new JType("short");
    public static final JType INT = new JType("int");
    public static final JType LONG = new JType("long");
    public static final JType FLOAT = new JType("float");
    public static final JType DOUBLE = new JType("double");

    public static final JType STRING = new JType("java.lang.String");
    public static final JType ID = new JType("org.rococoa.ID");
    public static final JType SELECTOR = new JType("org.rococoa.Selector");
    public static final JType OBJC_CLASS = new JType("org.rococoa.ObjCClass");
    public static final JType OBJC_OBJECT = new JType("org.rococoa.ObjCObject");
    public static final JType OBJC_OBJECT_BY_REFERENCE = new JType("org.rococoa.ObjCObjectByReference");

    public static final JType NSOBJECT = new JType(FOUNDATION + "NSObject");
    public static final JType NSSTRING = new JType(FOUNDATION + "NSString");
    public static final JType NSINTEGER = new JType(FOUNDATION + "NSInteger");
    public static final JType NSUINTEGER = new JType(FOUNDATION + "NSUInteger");
    public static final JType NSINTEGER_BY_REFERENCE = new JType(FOUNDATION + "NSIntegerByReference");
    public static final JType NSUINTEGER_BY_REFERENCE = new JType(FOUNDATION + "NSUIntegerByReference");
    public static final JType NSRECT = new JType(FOUNDATION + "NSRect");
    public static final JType NSPOINT = new JType(FOUNDATION + "NSPoint");
    public static final JType NSSIZE = new JType(FOUNDATION + "NSSize");
    public static final JType NSRANGE = new JType(FOUNDATION + "NSRange");
    public static final JType CGFLOAT = new JType("org.rococoa.cocoa.CGFloat");
    public static final JType CFRANGE = new JType("org.rococoa.cocoa.CFRange");
    public static final JType CFINDEX = new JType("org.rococoa.cocoa.CFIndex");

    public static final JType POINTER = new JType("com.sun.jna.Pointer");
    public static final JType NATIVE_LONG = new JType("com.sun.jna.NativeLong");
    public static final JType POINTER_BY_REFERENCE = new JType("com.sun.jna.ptr.PointerByReference");
    public static final JType BYTE_BY_REFERENCE = new JType("com.sun.jna.ptr.ByteByReference");
    public static final JType SHORT_BY_REFERENCE = new JType("com.sun.jna.ptr.ShortByReference");
    public static final JType INT_BY_REFERENCE = new JType("com.sun.jna.ptr.IntByReference");
    public static final JType LONG_BY_REFERENCE = new JType("com.sun.jna.ptr.LongByReference");
    public static final JType FLOAT_BY_REFERENCE = new JType("com.sun.jna.ptr.FloatByReference");
    public static final JType DOUBLE_BY_REFERENCE = new JType("com.sun.jna.ptr.DoubleByReference");

    /**
     * Placeholder resolved to the declaring type when emitting
     */
    public static final JType INSTANCETYPE = new JType("instancetype");

    public final String name;

    public JType(final String name) {
        this.name = name;
    }

    public static JType of(final String javaPackage, final String simpleName) {
        return new JType(javaPackage + "." + simpleName);
    }

    public boolean isPrimitive() {
        return !name.contains(".") && this != INSTANCETYPE;
    }

    /**
     * @return True for types allocating memory for a single element passed by reference
     */
    public boolean isByReference() {
        return name.endsWith("ByReference");
    }

    public String packageName() {
        final int i = name.lastIndexOf('.');
        return i < 0 ? "" : name.substring(0, i);
    }

    public String simpleName() {
        return name.substring(name.lastIndexOf('.') + 1);
    }

    @Override
    public boolean equals(final Object o) {
        return o instanceof JType && ((JType) o).name.equals(name);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(name);
    }

    @Override
    public String toString() {
        return name;
    }
}
