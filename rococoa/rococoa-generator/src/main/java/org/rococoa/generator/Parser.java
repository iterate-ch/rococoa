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

import com.sun.jna.Pointer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import static org.rococoa.generator.LibClang.*;

/**
 * Reads the declarations of the headers of {@link Model.Framework} into the {@link Model}
 */
public final class Parser {

    private static final LibClang lib = LibClang.INSTANCE;

    private final Clang clang = new Clang();
    private final Model model = new Model();

    /**
     * Classes defined in mapped frameworks
     */
    private final Map<String, JType> classes = new HashMap<>();
    private final Map<String, Model.Framework> classFrameworks = new HashMap<>();
    private final Map<String, JType> structs = new HashMap<>();
    private final Map<String, JType> callbacks = new HashMap<>();
    /**
     * Names of all functions declared in mapped frameworks
     */
    private final Set<String> functions = new HashSet<>();
    private TypeMapper mapper;

    /**
     * @param arch Architecture of target such as <code>arm64</code> or <code>x86_64</code>
     */
    public Model parse(final String sdk, final String arch, final String deploymentTarget) throws IOException {
        final Path source = Files.createTempFile("rococoa", ".m");
        try {
            final StringBuilder imports = new StringBuilder();
            for(Model.Framework f : Model.Framework.values()) {
                imports.append("#import <").append(f.header()).append(">\n");
            }
            Files.writeString(source, imports.toString());
            final String[] args = {
                    "-x", "objective-c",
                    "-isysroot", sdk,
                    "-target", arch + "-apple-macos" + deploymentTarget,
                    "-fno-objc-arc"
            };
            final Pointer index = lib.clang_createIndex(0, 0);
            // Signal handlers installed for crash recovery break implicit null checks of the JVM
            lib.clang_toggleCrashRecovery(0);
            final Pointer tu = lib.clang_parseTranslationUnit(index, source.toString(), args, args.length, null, 0,
                    CXTranslationUnit_SkipFunctionBodies);
            if(null == tu) {
                throw new IOException("Failure parsing headers");
            }
            for(int i = 0; i < lib.clang_getNumDiagnostics(tu); i++) {
                final Pointer diagnostic = lib.clang_getDiagnostic(tu, i);
                if(lib.clang_getDiagnosticSeverity(diagnostic) >= 3) {
                    throw new IOException(Clang.string(lib.clang_formatDiagnostic(diagnostic, 0)));
                }
            }
            final List<CXCursor.ByValue> decls = Clang.children(lib.clang_getTranslationUnitCursor(tu));
            // Pass 1: Names of types defined
            for(CXCursor.ByValue c : decls) {
                final Model.Framework framework = framework(c);
                if(null == framework) {
                    continue;
                }
                if(c.kind == CXCursor_ObjCInterfaceDecl && isDefinition(c) && framework.includes(Clang.spelling(c))) {
                    final String name = Clang.spelling(c);
                    classes.put(name, JType.of(framework.javaPackage, name));
                    classFrameworks.put(name, framework);
                }
                else if(c.kind == CXCursor_FunctionDecl) {
                    functions.add(Clang.spelling(c));
                }
                else if(c.kind == CXCursor_TypedefDecl && framework.callbacks() && framework.includes(Clang.spelling(c))
                        && isFunctionPointer(c)) {
                    callbacks.put(Clang.spelling(c), JType.of(framework.javaPackage, Clang.spelling(c)));
                }
            }
            mapper = new TypeMapper(classes, structs, callbacks);
            for(CXCursor.ByValue c : decls) {
                final Model.Framework framework = framework(c);
                if(null != framework && c.kind == CXCursor_StructDecl && lib.clang_isCursorDefinition(c) != 0
                        && framework.includes(Clang.spelling(c))) {
                    struct(c, framework);
                }
            }
            // Pass 2: Declarations
            for(CXCursor.ByValue c : decls) {
                final Model.Framework framework = framework(c);
                if(null == framework) {
                    continue;
                }
                if(c.kind != CXCursor_EnumDecl && c.kind != CXCursor_ObjCCategoryDecl && !framework.includes(Clang.spelling(c))) {
                    // Excluded by prefix filter of framework
                    continue;
                }
                switch(c.kind) {
                    case CXCursor_ObjCInterfaceDecl:
                        if(isDefinition(c)) {
                            objcClass(c, framework);
                        }
                        break;
                    case CXCursor_ObjCCategoryDecl:
                        category(c, framework);
                        break;
                    case CXCursor_ObjCProtocolDecl:
                        if(isDefinition(c)) {
                            protocol(c, framework);
                        }
                        break;
                    case CXCursor_EnumDecl:
                        enumeration(c, framework);
                        break;
                    case CXCursor_VarDecl:
                        global(c, framework);
                        break;
                    case CXCursor_FunctionDecl:
                        function(c, framework);
                        break;
                    case CXCursor_TypedefDecl:
                        if(callbacks.containsKey(Clang.spelling(c))) {
                            callback(c, framework);
                        }
                        break;
                }
            }
        }
        finally {
            Files.deleteIfExists(source);
        }
        return model;
    }

    private Model.Framework framework(final CXCursor.ByValue c) {
        final Model.Framework framework = location(c);
        if(mapper != null && framework != null) {
            mapper.setFramework(framework);
        }
        return framework;
    }

    private Model.Framework location(final CXCursor.ByValue c) {
        final String file = clang.file(c);
        if(null == file) {
            return null;
        }
        for(Model.Framework f : Model.Framework.values()) {
            if(file.contains("/" + f.library + ".framework/")) {
                return f;
            }
        }
        if(file.endsWith("/usr/include/objc/NSObject.h")) {
            return Model.Framework.FOUNDATION;
        }
        return null;
    }

    private String header(final CXCursor.ByValue c) {
        final String file = clang.file(c);
        final int frameworks = file.indexOf(".framework/Headers/");
        if(frameworks > 0) {
            final String framework = file.substring(file.lastIndexOf('/', frameworks) + 1, frameworks);
            return framework + "/" + file.substring(frameworks + ".framework/Headers/".length());
        }
        final int include = file.indexOf("/usr/include/");
        return include < 0 ? file : file.substring(include + "/usr/include/".length());
    }

    private static boolean isDefinition(final CXCursor.ByValue c) {
        if(lib.clang_isCursorDefinition(c) != 0) {
            return true;
        }
        return !Clang.children(c).isEmpty();
    }

    private void objcClass(final CXCursor.ByValue c, final Model.Framework framework) {
        final String name = Clang.spelling(c);
        final Model.ObjCType type = model.classes.computeIfAbsent(name, n -> new Model.ObjCType(n, Model.Kind.CLASS, framework));
        type.header = header(c);
        type.availability = Clang.availability(c);
        members(c, type, null);
    }

    private void category(final CXCursor.ByValue c, final Model.Framework framework) {
        final String category = Clang.spelling(c);
        String className = null;
        for(CXCursor.ByValue child : Clang.children(c)) {
            if(child.kind == CXCursor_ObjCClassRef) {
                className = Clang.spelling(child);
                break;
            }
        }
        if(null == className) {
            model.skipped.add("Category " + category + ": missing class");
            return;
        }
        if(Clang.isUnavailable(c)) {
            model.skipped.add(String.format("Category %s(%s): unavailable", className, category));
            return;
        }
        final Model.ObjCType type;
        if(framework == classFrameworks.get(className)) {
            type = model.classes.get(className);
            if(null == type) {
                model.skipped.add(String.format("Category %s(%s): class not parsed", className, category));
                return;
            }
        }
        else {
            final String key = framework.name() + ":" + className + ":" + category;
            final String extendedClass = className;
            type = model.categories.computeIfAbsent(key, k -> {
                final Model.ObjCType t = new Model.ObjCType(category, Model.Kind.CATEGORY, framework);
                t.superName = extendedClass;
                t.header = header(c);
                t.availability = Clang.availability(c);
                return t;
            });
        }
        members(c, type, className);
    }

    private void protocol(final CXCursor.ByValue c, final Model.Framework framework) {
        final String name = Clang.spelling(c);
        if(Clang.isUnavailable(c)) {
            model.skipped.add("Protocol " + name + ": unavailable");
            return;
        }
        final Model.ObjCType type = model.protocols.computeIfAbsent(name, n -> new Model.ObjCType(n, Model.Kind.PROTOCOL, framework));
        type.header = header(c);
        type.availability = Clang.availability(c);
        members(c, type, null);
    }

    private void members(final CXCursor.ByValue c, final Model.ObjCType type, final String categoryClass) {
        final int before = type.methods.size();
        for(CXCursor.ByValue child : Clang.children(c)) {
            switch(child.kind) {
                case CXCursor_ObjCSuperClassRef:
                    type.superName = Clang.spelling(child);
                    break;
                case CXCursor_ObjCProtocolRef:
                    type.protocols.add(Clang.spelling(child));
                    break;
                case CXCursor_ObjCInstanceMethodDecl:
                case CXCursor_ObjCClassMethodDecl:
                    method(child, type);
                    break;
                case CXCursor_ObjCPropertyDecl:
                    property(child, type);
                    break;
            }
        }
        if("NSObject".equals(categoryClass)) {
            // Informal protocol not implemented by NSObject
            type.methods.values().stream().skip(before).forEach(m -> m.protocol = true);
        }
    }

    /**
     * Name of parameter giving the number of elements of a buffer or array such as <code>count</code>,
     * <code>maxLength</code>, <code>bufferSize</code>, <code>capacity</code> or <code>range</code>
     */
    private static final Pattern COUNT = Pattern.compile("(?i).*(count|cnt|len|size|max|range|capacity).*");

    /**
     * Name of parameter for single value returned by reference such as <code>startPtr</code>, <code>outRange</code>
     * or <code>error</code>
     */
    private static final Pattern OUT = Pattern.compile("(?i).*(ptr|pointer)|out[A-Z].*|error|outError|.*p");

    /**
     * Name of parameter for multiple elements such as <code>objects</code>, <code>glyphBuffer</code>,
     * <code>list</code>, <code>redTable</code> or <code>unicodeString</code>
     */
    private static final Pattern COLLECTION = Pattern.compile("(?i).*(buf|buffer|array|list|table)|unicodeString|.*[^s]s");

    /**
     * @return True for parameter passed by value giving a number of elements such as <code>NSUInteger count</code>
     * or <code>NSRange range</code>
     */
    private static boolean isCount(final CXCursor.ByValue arg) {
        if(!COUNT.matcher(Clang.spelling(arg)).matches()) {
            return false;
        }
        final CXType.ByValue canonical = lib.clang_getCanonicalType(lib.clang_getCursorType(arg));
        switch(canonical.kind) {
            case CXType_UShort:
            case CXType_UInt:
            case CXType_ULong:
            case CXType_ULongLong:
            case CXType_Short:
            case CXType_Int:
            case CXType_Long:
            case CXType_LongLong:
                return true;
            case CXType_Record:
                return Clang.spelling(canonical).endsWith("NSRange");
            default:
                return false;
        }
    }

    /**
     * @param arg  Parameter
     * @param args All parameters of method or function
     * @return True for parameter taking a buffer or array of possibly more than one element. Either declared as
     * array, as pointer to constant or named as collection with another parameter passed by value giving the number
     * of elements. Single values returned by reference such as <code>NSUInteger *count</code> along with a range are
     * kept.
     */
    private static boolean isBuffer(final CXCursor.ByValue arg, final List<CXCursor.ByValue> args) {
        final CXType.ByValue type = Clang.strip(lib.clang_getCursorType(arg));
        if(type.kind == CXType_ConstantArray || type.kind == CXType_IncompleteArray
                || Clang.spelling(lib.clang_getCursorType(arg)).contains("[")) {
            return true;
        }
        if(type.kind != CXType_Pointer) {
            return false;
        }
        final CXType.ByValue pointee = lib.clang_getPointeeType(type);
        if(lib.clang_isConstQualifiedType(pointee) != 0 || lib.clang_isConstQualifiedType(Clang.strip(pointee)) != 0) {
            return true;
        }
        final String name = Clang.spelling(arg);
        if(OUT.matcher(name).matches() || COUNT.matcher(name).matches() || !COLLECTION.matcher(name).matches()) {
            return false;
        }
        final CXType.ByValue stripped = Clang.strip(pointee);
        if(stripped.kind == CXType_Typedef && Clang.string(lib.clang_getTypedefName(stripped)).matches(".*(Types|Options)")) {
            // Single flag set such as NSTextCheckingTypes *
            return false;
        }
        for(CXCursor.ByValue other : args) {
            if(!Clang.spelling(other).equals(name) && isCount(other)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Map parameter type replacing by-reference types for a single element with a pointer for buffers and arrays
     */
    private JType param(final CXCursor.ByValue arg, final List<CXCursor.ByValue> args, final TypeMapper.Position position)
            throws TypeMapper.UnsupportedTypeException {
        final JType mapped = mapper.map(lib.clang_getCursorType(arg), position);
        if(mapped.isByReference() && isBuffer(arg, args)) {
            return JType.POINTER;
        }
        return mapped;
    }

    private void method(final CXCursor.ByValue c, final Model.ObjCType type) {
        final String selector = Clang.spelling(c);
        final boolean classMethod = c.kind == CXCursor_ObjCClassMethodDecl;
        final StringBuilder signature = new StringBuilder(classMethod ? "+ " : "- ");
        signature.append('(').append(Clang.spelling(lib.clang_getCursorResultType(c))).append(')');
        final String[] parts = selector.split(":", -1);
        final int count = lib.clang_Cursor_getNumArguments(c);
        final List<CXCursor.ByValue> args = new ArrayList<>();
        for(int i = 0; i < count; i++) {
            args.add(lib.clang_Cursor_getArgument(c, i));
        }
        if(count == 0) {
            signature.append(selector);
        }
        else {
            for(int i = 0; i < count; i++) {
                if(i > 0) {
                    signature.append(' ');
                }
                final CXCursor.ByValue arg = args.get(i);
                signature.append(i < parts.length ? parts[i] : "").append(":(")
                        .append(Clang.spelling(lib.clang_getCursorType(arg))).append(')').append(Clang.spelling(arg));
            }
        }
        final boolean variadic = lib.clang_Cursor_isVariadic(c) != 0;
        if(variadic) {
            signature.append(", ...");
        }
        final Model.Method method = new Model.Method(selector, classMethod, signature.toString(), Clang.availability(c));
        method.action = isAction(c, args);
        if(Clang.isUnavailable(c)) {
            method.unavailable = true;
        }
        else if(variadic) {
            method.unsupported = "variadic";
        }
        else {
            check(method);
            try {
                method.returnType = mapper.map(lib.clang_getCursorResultType(c), TypeMapper.Position.RETURN);
                for(int i = 0; i < count; i++) {
                    final CXCursor.ByValue arg = args.get(i);
                    method.params.add(new Model.Param(Clang.spelling(arg), param(arg, args, TypeMapper.Position.PARAM)));
                }
            }
            catch(TypeMapper.UnsupportedTypeException e) {
                method.unsupported = e.getMessage();
            }
        }
        add(type, method);
    }

    /**
     * Action method declared with <code>IBAction</code> or by convention <code>- (void)action:(id)sender</code>
     */
    private boolean isAction(final CXCursor.ByValue c, final List<CXCursor.ByValue> args) {
        if(Clang.children(c).stream().anyMatch(child -> child.kind == CXCursor_IBActionAttr)) {
            return true;
        }
        return args.size() == 1 && "sender".equals(Clang.spelling(args.get(0)))
                && lib.clang_getCursorResultType(c).kind == CXType_Void
                && Clang.strip(lib.clang_getCursorType(args.get(0))).kind == CXType_ObjCId;
    }

    private static void check(final Model.Method method) {
        final String name = method.selector.endsWith(":")
                ? method.selector.substring(0, method.selector.length() - 1) : method.selector;
        if(name.contains("_")) {
            method.unsupported = "underscore in selector";
        }
        else if(name.contains("::") || name.startsWith(":")) {
            method.unsupported = "anonymous selector part";
        }
    }

    private void add(final Model.ObjCType type, final Model.Method method) {
        method.protocol = type.kind == Model.Kind.PROTOCOL;
        if(method.unsupported != null) {
            model.skipped.add(String.format("%s %s: %s", type.name, method.signature, method.unsupported));
        }
        type.add(method);
    }

    private void property(final CXCursor.ByValue c, final Model.ObjCType type) {
        final String name = Clang.spelling(c);
        final int attributes = lib.clang_Cursor_getObjCPropertyAttributes(c, 0);
        final boolean readonly = (attributes & CXObjCPropertyAttr_readonly) != 0;
        final boolean classProperty = (attributes & CXObjCPropertyAttr_class) != 0;
        final CXType.ByValue t = lib.clang_getCursorType(c);
        final String spelling = Clang.spelling(t);
        final String signature = String.format("@property%s%s %s%s%s", classProperty ? " (class" : "",
                classProperty ? (readonly ? ", readonly)" : ")") : (readonly ? " (readonly)" : ""),
                spelling, spelling.endsWith("*") ? "" : " ", name);
        final Model.Availability availability = Clang.availability(c);
        final boolean unavailable = Clang.isUnavailable(c);
        final Model.Method getter = new Model.Method(Clang.string(lib.clang_Cursor_getObjCPropertyGetterName(c)),
                classProperty, signature, availability);
        final Model.Method setter = readonly ? null : new Model.Method(
                Clang.string(lib.clang_Cursor_getObjCPropertySetterName(c)), classProperty, signature, availability);
        if(unavailable) {
            getter.unavailable = true;
            if(setter != null) {
                setter.unavailable = true;
            }
        }
        else {
            check(getter);
            if(setter != null) {
                check(setter);
            }
            try {
                getter.returnType = mapper.map(t, TypeMapper.Position.RETURN);
                if(setter != null) {
                    setter.returnType = JType.VOID;
                    setter.params.add(new Model.Param(name, mapper.map(t, TypeMapper.Position.PARAM)));
                }
            }
            catch(TypeMapper.UnsupportedTypeException e) {
                getter.unsupported = e.getMessage();
                if(setter != null) {
                    setter.unsupported = e.getMessage();
                }
            }
        }
        add(type, getter);
        if(setter != null) {
            add(type, setter);
        }
    }

    private void enumeration(final CXCursor.ByValue c, final Model.Framework framework) {
        if(lib.clang_isCursorDefinition(c) == 0) {
            return;
        }
        String name = Clang.spelling(c);
        if(lib.clang_Cursor_isAnonymous(c) != 0 || name.isEmpty() || name.contains(" ")) {
            name = null;
        }
        final CXType.ByValue integer = lib.clang_getEnumDeclIntegerType(c);
        final CXType.ByValue canonical = lib.clang_getCanonicalType(integer);
        final boolean unsigned;
        switch(canonical.kind) {
            case CXType_Bool:
            case CXType_Char_U:
            case CXType_UChar:
            case CXType_UShort:
            case CXType_UInt:
            case CXType_ULong:
            case CXType_ULongLong:
                unsigned = true;
                break;
            default:
                unsigned = false;
        }
        final boolean wide = lib.clang_Type_getSizeOf(canonical) > 4;
        final Model.Enum e = new Model.Enum(name, framework, header(c), wide, Clang.availability(c));
        // Include all constants of enumeration with name included by prefix filter
        final boolean all = name != null && framework.includes(name);
        for(CXCursor.ByValue child : Clang.children(c)) {
            if(child.kind != CXCursor_EnumConstantDecl) {
                continue;
            }
            if(!all && !framework.includes(Clang.spelling(child))) {
                continue;
            }
            if(Clang.isUnavailable(child)) {
                continue;
            }
            final long value = unsigned ? lib.clang_getEnumConstantDeclUnsignedValue(child)
                    : lib.clang_getEnumConstantDeclValue(child);
            e.constants.add(new Model.Constant(Clang.spelling(child), value, Clang.availability(child)));
        }
        if(!e.constants.isEmpty()) {
            model.enums.add(e);
        }
    }

    private void global(final CXCursor.ByValue c, final Model.Framework framework) {
        final int storage = lib.clang_Cursor_getStorageClass(c);
        if(storage != CX_SC_Extern && storage != CX_SC_Static) {
            return;
        }
        final String name = Clang.spelling(c);
        final CXType.ByValue t = lib.clang_getCursorType(c);
        final String signature = (storage == CX_SC_Static ? "static " : "") + Clang.spelling(t) + " " + name;
        if(Clang.isUnavailable(c)) {
            return;
        }
        final JType type;
        try {
            type = mapper.map(t, TypeMapper.Position.GLOBAL);
        }
        catch(TypeMapper.UnsupportedTypeException e) {
            model.skipped.add(String.format("Global %s: %s", signature, e.getMessage()));
            return;
        }
        String value = null;
        if(storage == CX_SC_Static) {
            value = constant(c, type);
            if(null == value) {
                model.skipped.add(String.format("Global %s: not a constant", signature));
                return;
            }
        }
        model.globals.add(new Model.Global(name, framework, type, Clang.availability(c), signature, value));
    }

    /**
     * @return Java literal for initializer of constant
     */
    private static String constant(final CXCursor.ByValue c, final JType type) {
        final Pointer result = lib.clang_Cursor_Evaluate(c);
        if(null == result) {
            return null;
        }
        try {
            final int kind = lib.clang_EvalResult_getKind(result);
            if(kind == CXEval_Int) {
                final long v = lib.clang_EvalResult_getAsLongLong(result);
                if(type.equals(JType.INT)) {
                    return Integer.toString((int) v);
                }
                if(type.equals(JType.SHORT)) {
                    return "(short) " + (short) v;
                }
                if(type.equals(JType.BOOLEAN)) {
                    return v != 0 ? "true" : "false";
                }
                if(type.equals(JType.LONG) || type.equals(JType.NSINTEGER) || type.equals(JType.NSUINTEGER)
                        || type.equals(JType.NATIVE_LONG)) {
                    return v + "L";
                }
                return null;
            }
            if(kind == CXEval_Float) {
                final double v = lib.clang_EvalResult_getAsDouble(result);
                if(Double.isNaN(v) || Double.isInfinite(v)) {
                    return null;
                }
                if(type.equals(JType.DOUBLE) || type.equals(JType.CGFLOAT)) {
                    return Double.toString(v);
                }
                if(type.equals(JType.FLOAT)) {
                    return v + "f";
                }
            }
            return null;
        }
        finally {
            lib.clang_EvalResult_dispose(result);
        }
    }

    private void function(final CXCursor.ByValue c, final Model.Framework framework) {
        final String name = Clang.spelling(c);
        if(lib.clang_Cursor_getStorageClass(c) == CX_SC_Static || lib.clang_Cursor_isFunctionInlined(c) != 0) {
            if(!functions.contains(name) || name.startsWith("__")) {
                return;
            }
            model.skipped.add("Function " + name + ": inline");
            return;
        }
        if(Clang.isUnavailable(c)) {
            model.skipped.add("Function " + name + ": unavailable");
            return;
        }
        final StringBuilder signature = new StringBuilder(Clang.spelling(lib.clang_getCursorResultType(c)))
                .append(' ').append(name).append('(');
        final int count = lib.clang_Cursor_getNumArguments(c);
        final List<Model.Param> params = new ArrayList<>();
        String unsupported = lib.clang_Cursor_isVariadic(c) != 0 ? "variadic" : null;
        JType returnType = null;
        try {
            returnType = mapper.map(lib.clang_getCursorResultType(c), TypeMapper.Position.FUNCTION_RETURN);
        }
        catch(TypeMapper.UnsupportedTypeException e) {
            unsupported = e.getMessage();
        }
        final List<CXCursor.ByValue> args = new ArrayList<>();
        for(int i = 0; i < count; i++) {
            args.add(lib.clang_Cursor_getArgument(c, i));
        }
        for(int i = 0; i < count; i++) {
            final CXCursor.ByValue arg = args.get(i);
            final CXType.ByValue t = lib.clang_getCursorType(arg);
            if(i > 0) {
                signature.append(", ");
            }
            signature.append(Clang.spelling(t)).append(' ').append(Clang.spelling(arg));
            try {
                params.add(new Model.Param(Clang.spelling(arg), param(arg, args, TypeMapper.Position.FUNCTION_PARAM)));
            }
            catch(TypeMapper.UnsupportedTypeException e) {
                unsupported = e.getMessage();
            }
        }
        signature.append(')');
        if(unsupported != null) {
            model.skipped.add(String.format("Function %s: %s", signature, unsupported));
            return;
        }
        model.functions.add(new Model.Function(name, framework, returnType, params, Clang.availability(c), signature.toString(),
                isRetained(c, name) ? release(c) : null));
    }

    /**
     * @return True for functions returning a Core Foundation reference owned by the caller directly or in an out
     * parameter following the Create Rule with <code>Create</code> or <code>Copy</code> in the name
     */
    private static boolean isRetained(final CXCursor.ByValue c, final String name) {
        // Attribute cf_returns_retained is not exposed by libclang
        if(!name.contains("Create") && !name.contains("Copy")) {
            return false;
        }
        if(TypeMapper.isReference(lib.clang_getCursorResultType(c))) {
            return true;
        }
        for(int i = 0; i < lib.clang_Cursor_getNumArguments(c); i++) {
            final CXType.ByValue t = Clang.strip(lib.clang_getCursorType(lib.clang_Cursor_getArgument(c, i)));
            if(t.kind == CXType_Pointer && TypeMapper.isReference(lib.clang_getPointeeType(t))) {
                return true;
            }
        }
        return false;
    }

    /**
     * @return Function to release the reference returned. Types not derived from <code>CFType</code> such as
     * <code>CGPDFScannerRef</code> can only be released with their own function.
     */
    private String release(final CXCursor.ByValue c) {
        final CXType.ByValue t = Clang.strip(lib.clang_getCursorResultType(c));
        if(TypeMapper.isReference(t)) {
            final String type = Clang.string(lib.clang_getTypedefName(t));
            final String name = type.substring(0, type.length() - "Ref".length()) + "Release";
            if(functions.contains(name)) {
                return name;
            }
        }
        return "CFRelease";
    }

    /**
     * @return True for type definition of pointer to function
     */
    private static boolean isFunctionPointer(final CXCursor.ByValue c) {
        final CXType.ByValue t = lib.clang_getCanonicalType(lib.clang_getTypedefDeclUnderlyingType(c));
        return t.kind == CXType_Pointer
                && lib.clang_getCanonicalType(lib.clang_getPointeeType(t)).kind == CXType_FunctionProto;
    }

    private void callback(final CXCursor.ByValue c, final Model.Framework framework) throws IOException {
        final String name = Clang.spelling(c);
        final CXType.ByValue type = lib.clang_getTypedefDeclUnderlyingType(c);
        final CXType.ByValue function = lib.clang_getCanonicalType(lib.clang_getPointeeType(lib.clang_getCanonicalType(type)));
        final List<Model.Param> params = new ArrayList<>();
        try {
            for(CXCursor.ByValue arg : Clang.children(c)) {
                if(arg.kind != CXCursor_ParmDecl) {
                    continue;
                }
                final JType mapped = mapper.map(lib.clang_getCursorType(arg), TypeMapper.Position.FUNCTION_PARAM);
                // No conversion to by-reference types for arguments of callbacks
                params.add(new Model.Param(Clang.spelling(arg), mapped.isByReference() ? JType.POINTER : mapped));
            }
            model.callbacks.add(new Model.Callback(name, framework, header(c),
                    mapper.map(lib.clang_getResultType(function), TypeMapper.Position.FUNCTION_RETURN), params,
                    Clang.availability(c), Clang.spelling(type)));
        }
        catch(TypeMapper.UnsupportedTypeException e) {
            // Referenced from functions and structures already
            throw new IOException(String.format("Callback %s: %s", name, e.getMessage()));
        }
    }

    private void struct(final CXCursor.ByValue c, final Model.Framework framework) {
        final String name = Clang.spelling(c);
        if(name.isEmpty() || name.contains(" ") || TypeMapper.isHandwrittenStruct(name)) {
            return;
        }
        final String javaName = name.replaceFirst("^_+", "");
        final List<Model.Field> fields = new ArrayList<>();
        for(CXCursor.ByValue child : Clang.children(c)) {
            if(child.kind != CXCursor_FieldDecl) {
                continue;
            }
            try {
                fields.add(new Model.Field(Clang.spelling(child),
                        mapper.map(lib.clang_getCursorType(child), TypeMapper.Position.FIELD)));
            }
            catch(TypeMapper.UnsupportedTypeException e) {
                model.skipped.add(String.format("Struct %s: %s", name, e.getMessage()));
                return;
            }
        }
        if(fields.isEmpty() || TypeMapper.isHandwrittenStruct(javaName) || classes.containsKey(javaName)) {
            return;
        }
        structs.put(name, JType.of(framework.javaPackage, javaName));
        model.structs.put(name, new Model.Struct(javaName, framework, header(c), fields));
    }
}
