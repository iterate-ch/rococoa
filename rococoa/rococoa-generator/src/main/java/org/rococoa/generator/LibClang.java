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

import com.sun.jna.Callback;
import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.Structure;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.ptr.PointerByReference;

/**
 * Minimal binding of the libclang C API
 */
public interface LibClang extends Library {

    LibClang INSTANCE = Native.load(System.getProperty("libclang.path",
            "/Applications/Xcode.app/Contents/Developer/Toolchains/XcodeDefault.xctoolchain/usr/lib/libclang.dylib"),
            LibClang.class);

    // CXCursorKind
    int CXCursor_StructDecl = 2;
    int CXCursor_EnumDecl = 5;
    int CXCursor_FieldDecl = 6;
    int CXCursor_EnumConstantDecl = 7;
    int CXCursor_FunctionDecl = 8;
    int CXCursor_VarDecl = 9;
    int CXCursor_ParmDecl = 10;
    int CXCursor_ObjCInterfaceDecl = 11;
    int CXCursor_ObjCCategoryDecl = 12;
    int CXCursor_ObjCProtocolDecl = 13;
    int CXCursor_ObjCPropertyDecl = 14;
    int CXCursor_ObjCInstanceMethodDecl = 16;
    int CXCursor_ObjCClassMethodDecl = 17;
    int CXCursor_TypedefDecl = 20;
    int CXCursor_ObjCSuperClassRef = 40;
    int CXCursor_ObjCProtocolRef = 41;
    int CXCursor_ObjCClassRef = 42;
    int CXCursor_IBActionAttr = 401;

    // CXTypeKind
    int CXType_Invalid = 0;
    int CXType_Void = 2;
    int CXType_Bool = 3;
    int CXType_Char_U = 4;
    int CXType_UChar = 5;
    int CXType_Char16 = 6;
    int CXType_Char32 = 7;
    int CXType_UShort = 8;
    int CXType_UInt = 9;
    int CXType_ULong = 10;
    int CXType_ULongLong = 11;
    int CXType_UInt128 = 12;
    int CXType_Char_S = 13;
    int CXType_SChar = 14;
    int CXType_WChar = 15;
    int CXType_Short = 16;
    int CXType_Int = 17;
    int CXType_Long = 18;
    int CXType_LongLong = 19;
    int CXType_Int128 = 20;
    int CXType_Float = 21;
    int CXType_Double = 22;
    int CXType_LongDouble = 23;
    int CXType_ObjCId = 27;
    int CXType_ObjCClass = 28;
    int CXType_ObjCSel = 29;
    int CXType_Pointer = 101;
    int CXType_BlockPointer = 102;
    int CXType_Record = 105;
    int CXType_Enum = 106;
    int CXType_Typedef = 107;
    int CXType_ObjCInterface = 108;
    int CXType_ObjCObjectPointer = 109;
    int CXType_FunctionNoProto = 110;
    int CXType_FunctionProto = 111;
    int CXType_ConstantArray = 112;
    int CXType_IncompleteArray = 114;
    int CXType_Elaborated = 119;
    int CXType_ObjCObject = 161;
    int CXType_ObjCTypeParam = 162;
    int CXType_Attributed = 163;

    // CXAvailabilityKind
    int CXAvailability_Available = 0;
    int CXAvailability_Deprecated = 1;
    int CXAvailability_NotAvailable = 2;

    // CXObjCPropertyAttrKind
    int CXObjCPropertyAttr_readonly = 0x01;
    int CXObjCPropertyAttr_class = 0x1000;

    // CX_StorageClass
    int CX_SC_Extern = 2;
    int CX_SC_Static = 3;

    // CXChildVisitResult
    int CXChildVisit_Break = 0;
    int CXChildVisit_Continue = 1;
    int CXChildVisit_Recurse = 2;

    int CXTranslationUnit_SkipFunctionBodies = 0x40;

    @Structure.FieldOrder({"kind", "xdata", "data0", "data1", "data2"})
    class CXCursor extends Structure {
        public int kind;
        public int xdata;
        public Pointer data0;
        public Pointer data1;
        public Pointer data2;

        public static class ByValue extends CXCursor implements Structure.ByValue {
        }
    }

    @Structure.FieldOrder({"kind", "data0", "data1"})
    class CXType extends Structure {
        public int kind;
        public Pointer data0;
        public Pointer data1;

        public static class ByValue extends CXType implements Structure.ByValue {
        }
    }

    @Structure.FieldOrder({"data", "privateFlags"})
    class CXString extends Structure {
        public Pointer data;
        public int privateFlags;

        public static class ByValue extends CXString implements Structure.ByValue {
        }
    }

    @Structure.FieldOrder({"ptrData0", "ptrData1", "intData"})
    class CXSourceLocation extends Structure {
        public Pointer ptrData0;
        public Pointer ptrData1;
        public int intData;

        public static class ByValue extends CXSourceLocation implements Structure.ByValue {
        }
    }

    @Structure.FieldOrder({"major", "minor", "subminor"})
    class CXVersion extends Structure {
        public int major;
        public int minor;
        public int subminor;

        public static class ByValue extends CXVersion implements Structure.ByValue {
        }
    }

    @Structure.FieldOrder({"platform", "introduced", "deprecated", "obsoleted", "unavailable", "message"})
    class CXPlatformAvailability extends Structure {
        public CXString.ByValue platform;
        public CXVersion.ByValue introduced;
        public CXVersion.ByValue deprecated;
        public CXVersion.ByValue obsoleted;
        public int unavailable;
        public CXString.ByValue message;
    }

    interface CXCursorVisitor extends Callback {
        int callback(CXCursor.ByValue cursor, CXCursor.ByValue parent, Pointer clientData);
    }

    Pointer clang_createIndex(int excludeDeclarationsFromPCH, int displayDiagnostics);

    Pointer clang_parseTranslationUnit(Pointer index, String sourceFilename, String[] args, int numArgs,
                                       Pointer unsavedFiles, int numUnsavedFiles, int options);

    void clang_toggleCrashRecovery(int isEnabled);

    int clang_getNumDiagnostics(Pointer tu);

    Pointer clang_getDiagnostic(Pointer tu, int index);

    CXString.ByValue clang_formatDiagnostic(Pointer diagnostic, int options);

    int clang_getDiagnosticSeverity(Pointer diagnostic);

    CXCursor.ByValue clang_getTranslationUnitCursor(Pointer tu);

    int clang_visitChildren(CXCursor.ByValue parent, CXCursorVisitor visitor, Pointer clientData);

    CXString.ByValue clang_getCursorSpelling(CXCursor.ByValue cursor);

    String clang_getCString(CXString.ByValue string);

    void clang_disposeString(CXString.ByValue string);

    CXSourceLocation.ByValue clang_getCursorLocation(CXCursor.ByValue cursor);

    void clang_getExpansionLocation(CXSourceLocation.ByValue location, PointerByReference file,
                                    IntByReference line, IntByReference column, IntByReference offset);

    CXString.ByValue clang_getFileName(Pointer file);

    CXType.ByValue clang_getCursorType(CXCursor.ByValue cursor);

    CXType.ByValue clang_getCursorResultType(CXCursor.ByValue cursor);

    CXType.ByValue clang_getTypedefDeclUnderlyingType(CXCursor.ByValue cursor);

    CXType.ByValue clang_getEnumDeclIntegerType(CXCursor.ByValue cursor);

    long clang_getEnumConstantDeclValue(CXCursor.ByValue cursor);

    long clang_getEnumConstantDeclUnsignedValue(CXCursor.ByValue cursor);

    int clang_Cursor_getNumArguments(CXCursor.ByValue cursor);

    CXCursor.ByValue clang_Cursor_getArgument(CXCursor.ByValue cursor, int index);

    int clang_Cursor_isVariadic(CXCursor.ByValue cursor);

    int clang_Cursor_isObjCOptional(CXCursor.ByValue cursor);

    int clang_Cursor_getObjCPropertyAttributes(CXCursor.ByValue cursor, int reserved);

    CXString.ByValue clang_Cursor_getObjCPropertyGetterName(CXCursor.ByValue cursor);

    CXString.ByValue clang_Cursor_getObjCPropertySetterName(CXCursor.ByValue cursor);

    int clang_Cursor_getStorageClass(CXCursor.ByValue cursor);

    int clang_Cursor_isFunctionInlined(CXCursor.ByValue cursor);

    int clang_Cursor_isAnonymous(CXCursor.ByValue cursor);

    int clang_isCursorDefinition(CXCursor.ByValue cursor);

    CXCursor.ByValue clang_getCursorReferenced(CXCursor.ByValue cursor);

    int clang_getCursorAvailability(CXCursor.ByValue cursor);

    int clang_getCursorPlatformAvailability(CXCursor.ByValue cursor, IntByReference alwaysDeprecated,
                                            CXString deprecatedMessage, IntByReference alwaysUnavailable,
                                            CXString unavailableMessage, CXPlatformAvailability[] availability,
                                            int availabilitySize);

    void clang_disposeCXPlatformAvailability(CXPlatformAvailability availability);

    CXType.ByValue clang_getPointeeType(CXType.ByValue type);

    CXType.ByValue clang_getCanonicalType(CXType.ByValue type);

    CXString.ByValue clang_getTypeSpelling(CXType.ByValue type);

    CXString.ByValue clang_getTypedefName(CXType.ByValue type);

    CXCursor.ByValue clang_getTypeDeclaration(CXType.ByValue type);

    CXType.ByValue clang_Type_getNamedType(CXType.ByValue type);

    CXType.ByValue clang_Type_getModifiedType(CXType.ByValue type);

    CXType.ByValue clang_Type_getObjCObjectBaseType(CXType.ByValue type);

    CXType.ByValue clang_getResultType(CXType.ByValue type);

    int clang_isConstQualifiedType(CXType.ByValue type);

    long clang_Type_getSizeOf(CXType.ByValue type);

    // CXEvalResultKind
    int CXEval_Int = 1;
    int CXEval_Float = 2;

    Pointer clang_Cursor_Evaluate(CXCursor.ByValue cursor);

    int clang_EvalResult_getKind(Pointer result);

    long clang_EvalResult_getAsLongLong(Pointer result);

    double clang_EvalResult_getAsDouble(Pointer result);

    void clang_EvalResult_dispose(Pointer result);
}
