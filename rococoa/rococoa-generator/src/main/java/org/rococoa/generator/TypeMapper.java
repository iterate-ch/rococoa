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

import java.util.HashMap;
import java.util.Map;

import static org.rococoa.generator.LibClang.*;

/**
 * Maps C and Objective-C types to Java types supported by the Rococoa type mapping
 */
public final class TypeMapper {

    private static final LibClang lib = LibClang.INSTANCE;

    public enum Position {
        /**
         * Parameter of Objective-C method
         */
        PARAM,
        /**
         * Return value of Objective-C method
         */
        RETURN,
        /**
         * Parameter of C function
         */
        FUNCTION_PARAM,
        /**
         * Return value of C function
         */
        FUNCTION_RETURN,
        /**
         * Field of structure
         */
        FIELD,
        /**
         * Global variable
         */
        GLOBAL;

        boolean isParam() {
            return this == PARAM || this == FUNCTION_PARAM;
        }
    }

    public static final class UnsupportedTypeException extends Exception {
        public UnsupportedTypeException(final String message) {
            super(message, null, false, false);
        }
    }

    /**
     * Typedefs mapped to handwritten types
     */
    private static final Map<String, JType> TYPEDEFS = new HashMap<>();
    /**
     * Structures with handwritten mapping
     */
    private static final Map<String, JType> STRUCTS = new HashMap<>();

    static {
        TYPEDEFS.put("NSInteger", JType.NSINTEGER);
        TYPEDEFS.put("NSUInteger", JType.NSUINTEGER);
        TYPEDEFS.put("CGFloat", JType.CGFLOAT);
        TYPEDEFS.put("CFIndex", JType.CFINDEX);
        TYPEDEFS.put("NSRect", JType.NSRECT);
        TYPEDEFS.put("CGRect", JType.NSRECT);
        TYPEDEFS.put("NSPoint", JType.NSPOINT);
        TYPEDEFS.put("CGPoint", JType.NSPOINT);
        TYPEDEFS.put("NSSize", JType.NSSIZE);
        TYPEDEFS.put("CGSize", JType.NSSIZE);
        TYPEDEFS.put("NSRange", JType.NSRANGE);
        TYPEDEFS.put("CFRange", JType.CFRANGE);
        TYPEDEFS.put("unichar", JType.CHAR);
        TYPEDEFS.put("UniChar", JType.CHAR);
        TYPEDEFS.put("IMP", JType.POINTER);
        TYPEDEFS.put("NSRangePointer", JType.POINTER);
        TYPEDEFS.put("SEL", JType.SELECTOR);
        TYPEDEFS.put("Class", JType.OBJC_CLASS);
        STRUCTS.put("CGRect", JType.NSRECT);
        STRUCTS.put("CGPoint", JType.NSPOINT);
        STRUCTS.put("CGSize", JType.NSSIZE);
        STRUCTS.put("_NSRange", JType.NSRANGE);
        STRUCTS.put("NSRange", JType.NSRANGE);
        STRUCTS.put("CFRange", JType.CFRANGE);
    }

    /**
     * Generated classes by Objective-C name
     */
    private final Map<String, JType> classes;
    /**
     * Generated structures by C name
     */
    private final Map<String, JType> structs;
    /**
     * Generated callback interfaces by name of function pointer type
     */
    private final Map<String, JType> callbacks;
    /**
     * Framework of declaration being mapped. Types of frameworks not available as a dependency are not referenced.
     */
    private Model.Framework framework;

    public void setFramework(final Model.Framework framework) {
        this.framework = framework;
    }

    private boolean isVisible(final JType type) {
        final Model.Framework other = Model.Framework.forPackage(type.packageName());
        return other == null || framework == null || framework.sees(other);
    }

    public TypeMapper(final Map<String, JType> classes, final Map<String, JType> structs,
                      final Map<String, JType> callbacks) {
        this.classes = classes;
        this.structs = structs;
        this.callbacks = callbacks;
    }

    public static boolean isHandwrittenStruct(final String name) {
        return STRUCTS.containsKey(name) || TYPEDEFS.containsKey(name);
    }

    public JType map(final CXType.ByValue type, final Position position) throws UnsupportedTypeException {
        final CXType.ByValue t = Clang.strip(type);
        switch(t.kind) {
            case CXType_Typedef: {
                final String name = Clang.string(lib.clang_getTypedefName(t));
                switch(name) {
                    case "BOOL":
                        return position == Position.FIELD ? JType.BYTE : JType.BOOLEAN;
                    case "instancetype":
                        if(position == Position.RETURN) {
                            return JType.INSTANCETYPE;
                        }
                        return id(position);
                    case "id":
                        return id(position);
                }
                final JType mapped = TYPEDEFS.get(name);
                if(mapped != null) {
                    if(position == Position.FIELD && mapped == JType.SELECTOR) {
                        return JType.POINTER;
                    }
                    return mapped;
                }
                final JType callback = callbacks.get(name);
                if(callback != null && isVisible(callback) && (position.isParam() || position == Position.FIELD)) {
                    return callback;
                }
                return map(lib.clang_getTypedefDeclUnderlyingType(lib.clang_getTypeDeclaration(t)), position);
            }
            case CXType_Void:
                if(position == Position.RETURN || position == Position.FUNCTION_RETURN) {
                    return JType.VOID;
                }
                throw new UnsupportedTypeException("void");
            case CXType_Bool:
                return position == Position.FIELD ? JType.BYTE : JType.BOOLEAN;
            case CXType_Char_S:
            case CXType_SChar:
            case CXType_Char_U:
            case CXType_UChar:
                return JType.BYTE;
            case CXType_Char16:
                return JType.CHAR;
            case CXType_Short:
            case CXType_UShort:
                return JType.SHORT;
            case CXType_Int:
            case CXType_UInt:
            case CXType_Char32:
            case CXType_WChar:
                return JType.INT;
            case CXType_Long:
            case CXType_ULong:
                // LP64 only
            case CXType_LongLong:
            case CXType_ULongLong:
                return JType.LONG;
            case CXType_Float:
                return JType.FLOAT;
            case CXType_Double:
                return JType.DOUBLE;
            case CXType_ObjCId:
            case CXType_ObjCTypeParam:
                return id(position);
            case CXType_ObjCClass:
                return position == Position.FIELD ? JType.POINTER : JType.OBJC_CLASS;
            case CXType_ObjCSel:
                return position == Position.FIELD ? JType.POINTER : JType.SELECTOR;
            case CXType_ObjCObjectPointer:
                return objectPointer(t, position);
            case CXType_BlockPointer:
                return position == Position.FIELD ? JType.POINTER : JType.ID;
            case CXType_Pointer:
                return pointer(t, position);
            case CXType_Record: {
                final String name = Clang.spelling(lib.clang_getTypeDeclaration(t));
                JType mapped = STRUCTS.get(name);
                if(mapped == null) {
                    mapped = structs.get(name);
                }
                if(mapped == null || !isVisible(mapped)) {
                    throw new UnsupportedTypeException("struct " + Clang.spelling(t));
                }
                return mapped;
            }
            case CXType_Enum:
                return map(lib.clang_getEnumDeclIntegerType(lib.clang_getTypeDeclaration(t)), position);
            case CXType_ConstantArray:
            case CXType_IncompleteArray:
                if(position.isParam()) {
                    return JType.POINTER;
                }
                throw new UnsupportedTypeException("array " + Clang.spelling(t));
            default:
                throw new UnsupportedTypeException(Clang.spelling(t));
        }
    }

    private static JType id(final Position position) {
        switch(position) {
            case RETURN:
            case GLOBAL:
                return JType.NSOBJECT;
            default:
                return JType.ID;
        }
    }

    private JType objectPointer(final CXType.ByValue t, final Position position) {
        CXType.ByValue pointee = Clang.strip(lib.clang_getPointeeType(t));
        if(pointee.kind == CXType_ObjCObject) {
            pointee = Clang.strip(lib.clang_Type_getObjCObjectBaseType(pointee));
        }
        switch(pointee.kind) {
            case CXType_ObjCInterface:
                return objectType(Clang.spelling(lib.clang_getTypeDeclaration(pointee)), position);
            case CXType_ObjCClass:
                return position == Position.FIELD ? JType.POINTER : JType.OBJC_CLASS;
            default:
                return id(position);
        }
    }

    private JType objectType(final String name, final Position position) {
        if(position == Position.FIELD) {
            return JType.ID;
        }
        if("NSString".equals(name) && position != Position.GLOBAL) {
            return JType.STRING;
        }
        if(position == Position.FUNCTION_RETURN) {
            // No conversion of return values to wrappers for C functions
            return JType.ID;
        }
        final JType mapped = classes.get(name);
        if(mapped == null || !isVisible(mapped)) {
            // Class from framework not mapped
            return id(position);
        }
        return mapped;
    }

    private static boolean isObject(final CXType.ByValue t) {
        switch(t.kind) {
            case CXType_ObjCObjectPointer:
            case CXType_ObjCId:
            case CXType_ObjCTypeParam:
                return true;
            case CXType_Typedef: {
                final String name = Clang.string(lib.clang_getTypedefName(t));
                if("id".equals(name) || "instancetype".equals(name)) {
                    return true;
                }
                return isObject(Clang.strip(lib.clang_getTypedefDeclUnderlyingType(lib.clang_getTypeDeclaration(t))));
            }
            default:
                return false;
        }
    }

    /**
     * @return True for opaque reference types following the naming convention of Core Foundation such as
     * <code>CFStringRef</code> or <code>SecTrustRef</code>
     */
    static boolean isReference(final CXType.ByValue type) {
        final CXType.ByValue t = Clang.strip(type);
        return t.kind == CXType_Typedef && Clang.string(lib.clang_getTypedefName(t)).endsWith("Ref")
                && lib.clang_getCanonicalType(t).kind == CXType_Pointer;
    }

    private JType pointer(final CXType.ByValue t, final Position position) {
        final CXType.ByValue pointee = Clang.strip(lib.clang_getPointeeType(t));
        if(!position.isParam()) {
            return JType.POINTER;
        }
        if(isObject(pointee)) {
            return position == Position.PARAM ? JType.OBJC_OBJECT_BY_REFERENCE : JType.POINTER_BY_REFERENCE;
        }
        if(isReference(pointee)) {
            // Out parameter for Core Foundation reference such as CFErrorRef *
            return JType.POINTER_BY_REFERENCE;
        }
        if(pointee.kind == CXType_Typedef) {
            switch(Clang.string(lib.clang_getTypedefName(pointee))) {
                case "NSInteger":
                    return JType.NSINTEGER_BY_REFERENCE;
                case "NSUInteger":
                    return JType.NSUINTEGER_BY_REFERENCE;
                case "BOOL":
                    return JType.BYTE_BY_REFERENCE;
                case "CGFloat":
                    return JType.POINTER;
            }
        }
        final CXType.ByValue canonical = lib.clang_getCanonicalType(pointee);
        switch(canonical.kind) {
            case CXType_Bool:
                return JType.BYTE_BY_REFERENCE;
            case CXType_Short:
            case CXType_UShort:
                return JType.SHORT_BY_REFERENCE;
            case CXType_Int:
            case CXType_UInt:
                return JType.INT_BY_REFERENCE;
            case CXType_Long:
            case CXType_ULong:
            case CXType_LongLong:
            case CXType_ULongLong:
                return JType.LONG_BY_REFERENCE;
            case CXType_Float:
                return JType.FLOAT_BY_REFERENCE;
            case CXType_Double:
                return JType.DOUBLE_BY_REFERENCE;
            default:
                return JType.POINTER;
        }
    }
}
