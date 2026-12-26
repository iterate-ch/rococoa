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

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Writes Java sources for the model resolving conflicts between inherited declarations
 */
public final class Emitter {

    private static final Set<String> KEYWORDS = new HashSet<>(Arrays.asList(
            "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char", "class", "const", "continue",
            "default", "do", "double", "else", "enum", "extends", "final", "finally", "float", "for", "goto", "if",
            "implements", "import", "instanceof", "int", "interface", "long", "native", "new", "package", "private",
            "protected", "public", "return", "short", "static", "strictfp", "super", "switch", "synchronized", "this",
            "throw", "throws", "transient", "try", "void", "volatile", "while", "true", "false", "null", "var",
            "record", "yield", "sealed", "permits", "_"));

    /**
     * Method names that clash with methods of java.lang.Object or ObjCObject
     */
    private static final Set<String> RESERVED_METHODS = new HashSet<>(Arrays.asList(
            "getClass", "hashCode", "equals", "toString", "clone", "finalize", "notify", "notifyAll", "wait", "id"));

    /**
     * Annotations with value <code>false</code> required for correct memory management
     */

    private static final String HEADER = String.join("\n",
            "/*",
            " * Copyright 2026 iterate GmbH",
            " *",
            " * This file is part of Rococoa, a library to allow Java to talk to Cocoa.",
            " *",
            " * Rococoa is free software: you can redistribute it and/or modify",
            " * it under the terms of the GNU Lesser General Public License as published by",
            " * the Free Software Foundation, either version 3 of the License, or",
            " * (at your option) any later version.",
            " *",
            " * Rococoa is distributed in the hope that it will be useful,",
            " * but WITHOUT ANY WARRANTY; without even the implied warranty of",
            " * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the",
            " * GNU Lesser General Public License for more details.",
            " *",
            " * You should have received a copy of the GNU Lesser General Public License",
            " * along with Rococoa.  If not, see <http://www.gnu.org/licenses/>.",
            " */",
            "",
            "");

    /**
     * SDK and Xcode used for generation
     *
     * @param sdk   Canonical name of SDK such as <code>macosx26.2</code>
     * @param xcode Version and build of Xcode
     */
    public record Provenance(String sdk, String xcode) {
        @Override
        public String toString() {
            return String.format("%s with Xcode %s", sdk, xcode);
        }
    }

    private final Model model;
    private final Path project;
    private final Provenance provenance;
    private final List<String> report = new ArrayList<>();
    /**
     * Selectors of generated classes for runtime verification by Java package
     */
    private final Map<String, List<String>> selectors = new TreeMap<>();
    /**
     * Inherited methods redeclared with covariant return type verified with the class declaring them
     */
    private final Set<Sig> redeclared = Collections.newSetFromMap(new IdentityHashMap<>());
    private int count;

    /**
     * Java type declarations by qualified name
     */
    private final Map<String, Decl> decls = new LinkedHashMap<>();
    /**
     * Java simple names in use by package
     */
    private final Map<Model.Framework, Set<String>> names = new EnumMap<>(Model.Framework.class);
    private final Map<String, Decl> classDecls = new HashMap<>();
    private final Map<String, Decl> protocolDecls = new HashMap<>();

    private static final class Decl {
        final Model.ObjCType source;
        final Model.Framework framework;
        final String javaName;
        final JType type;
        final boolean isInterface;
        Decl superclass;
        final List<Decl> interfaces = new ArrayList<>();
        /**
         * Objective-C class for CLASS field
         */
        String objcClassName;
        /**
         * Protocols to inline
         */
        final List<Model.ObjCType> inline = new ArrayList<>();
        final List<Sig> instanceMethods = new ArrayList<>();
        final List<Sig> classMethods = new ArrayList<>();
        Map<String, Sig> instanceAll;
        Map<String, Sig> classAll;
        /**
         * Keys of instance methods of this type and all subclasses
         */
        final Set<String> subtreeInstances = new HashSet<>();
        /**
         * Keys of methods marked unavailable
         */
        final Set<String> unavailable = new HashSet<>();

        Decl(final Model.ObjCType source, final Model.Framework framework, final String javaName, final boolean isInterface) {
            this.source = source;
            this.framework = framework;
            this.javaName = javaName;
            this.type = JType.of(framework.javaPackage, javaName);
            this.isInterface = isInterface;
        }
    }

    private record Sig(String name, List<Model.Param> params, JType ret, Model.Method origin, Decl declaredIn) {
        String key() {
            return name + params.stream().map(p -> p.type().name).collect(Collectors.joining(",", "(", ")"));
        }

        Sig withReturn(final JType type, final Decl in) {
            return new Sig(name, params, type, origin, in);
        }
    }

    public Emitter(final Model model, final Path project, final Provenance provenance) {
        this.model = model;
        this.project = project;
        this.provenance = provenance;
        for(Model.Framework f : Model.Framework.values()) {
            names.put(f, new HashSet<>());
        }
    }

    public List<String> report() {
        final List<String> lines = new ArrayList<>();
        lines.add("Generated from macOS SDK " + provenance);
        model.x86Constants.forEach((name, value) -> lines.add(String.format("Constant %s: %d on x86_64", name, value)));
        model.x86Globals.forEach((name, value) -> lines.add(String.format("Global %s: %s on x86_64", name, value)));
        lines.addAll(model.skipped);
        lines.addAll(report);
        return lines;
    }

    public int count() {
        return count;
    }

    private Path sources(final Model.Framework framework) {
        return project.resolve(framework.module).resolve("src/main/generated");
    }

    private Path handwritten(final Model.Framework framework) {
        return project.resolve(framework.module).resolve("src/main/java").resolve(framework.javaPackage.replace('.', '/'));
    }

    public void emit() throws IOException {
        for(Model.Framework f : Model.Framework.values()) {
            final Path dir = handwritten(f);
            if(Files.isDirectory(dir)) {
                try(Stream<Path> files = Files.list(dir)) {
                    files.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".java"))
                            .forEach(n -> names.get(f).add(n.substring(0, n.length() - ".java".length())));
                }
            }
            names.get(f).add(f.library + "Constants");
            names.get(f).add(f.library + "Library");
            final Path out = sources(f);
            if(Files.exists(out)) {
                try(Stream<Path> files = Files.walk(out)) {
                    files.sorted(Comparator.reverseOrder()).forEach(p -> {
                        try {
                            Files.delete(p);
                        }
                        catch(IOException e) {
                            throw new UncheckedIOException(e);
                        }
                    });
                }
            }
        }
        declare();
        for(Decl d : decls.values()) {
            resolve(d, new HashSet<>());
        }
        for(Decl d : decls.values()) {
            for(Decl c = d; !d.isInterface && c != null; c = c.superclass) {
                c.subtreeInstances.addAll(d.instanceAll.keySet());
            }
        }
        for(Decl d : decls.values()) {
            write(d.framework, d.javaName, d.isInterface ? renderInterface(d) : renderClass(d));
            if(!d.isInterface) {
                selectors(d);
            }
        }
        for(Model.Struct s : model.structs.values()) {
            if(names.get(s.framework()).contains(s.name()) && !isStructName(s)) {
                report.add("Struct " + s.name() + ": name in use");
                continue;
            }
            write(s.framework(), s.name(), renderStruct(s));
        }
        for(Model.Callback c : model.callbacks) {
            write(c.framework(), c.name(), renderCallback(c));
        }
        final Map<Model.Framework, List<Model.Enum>> anonymous = new EnumMap<>(Model.Framework.class);
        final Set<String> enumNames = new HashSet<>();
        for(Model.Enum e : model.enums) {
            if(e.name == null || names.get(e.framework).contains(e.name) || !enumNames.add(e.framework + e.name)) {
                anonymous.computeIfAbsent(e.framework, f -> new ArrayList<>()).add(e);
                continue;
            }
            write(e.framework, e.name, renderEnum(e));
        }
        for(Model.Framework f : Model.Framework.values()) {
            write(f, f.library + "Constants", renderConstants(f, anonymous.getOrDefault(f, List.of())));
            write(f, f.library + "Library", renderLibrary(f));
            manifest(f);
        }
        final Map<String, Set<Model.Framework>> packages = new TreeMap<>();
        decls.values().stream().filter(d -> !d.isInterface).map(d -> d.framework).sorted()
                .forEach(f -> packages.computeIfAbsent(f.javaPackage, k -> new LinkedHashSet<>()).add(f));
        for(Set<Model.Framework> frameworks : packages.values()) {
            write(frameworks.iterator().next(), "package-info", renderPackage(frameworks));
        }
        for(Map.Entry<String, List<String>> entry : selectors.entrySet()) {
            selectors(packages.get(entry.getKey()), entry.getValue());
        }
    }

    /**
     * Writes the list to verify the mappings in tests of the module
     *
     * @param frameworks Frameworks declaring classes mapped in the same package
     */
    private void selectors(final Set<Model.Framework> frameworks, final List<String> selectors) throws IOException {
        final Model.Framework framework = frameworks.iterator().next();
        final Path list = project.resolve(framework.module).resolve("src/test/resources")
                .resolve(framework.javaPackage.replace('.', '/')).resolve("generated-selectors.txt");
        Files.createDirectories(list.getParent());
        final List<String> lines = new ArrayList<>();
        lines.add("# Generated by rococoa-generator from macOS SDK " + provenance + ". Do not edit.");
        lines.add("# Columns: Java type, Objective-C class, kind, selector, introduced in macOS, origin, deprecated in macOS");
        lines.add("# kind: class, + for class method or - for instance method");
        lines.add("# origin: protocol, informal or action for methods not necessarily implemented, - otherwise");
        lines.add("# deprecated: version, any when deprecated without version, - otherwise");
        lines.add("# Inherited methods redeclared with covariant return type are listed for the declaring class only");
        // Frameworks to load before resolving classes
        lines.add("# Libraries: " + frameworks.stream().map(f -> f.library).collect(Collectors.joining(" ")));
        lines.addAll(selectors);
        Files.write(list, lines, StandardCharsets.UTF_8);
    }

    private static String max(final String a, final String b) {
        if(a == null) {
            return b;
        }
        if(b == null) {
            return a;
        }
        final String[] x = a.split("\\.");
        final String[] y = b.split("\\.");
        for(int i = 0; i < Math.max(x.length, y.length); i++) {
            final int c = Integer.compare(i < x.length ? Integer.parseInt(x[i]) : 0, i < y.length ? Integer.parseInt(y[i]) : 0);
            if(c != 0) {
                return c > 0 ? a : b;
            }
        }
        return a;
    }

    private void selectors(final Decl d) {
        final String since = d.source.availability.introduced();
        final boolean informal = d.source.kind == Model.Kind.CATEGORY && "NSObject".equals(d.objcClassName);
        selectors.computeIfAbsent(d.framework.javaPackage, k -> new ArrayList<>()).add(
                String.join(" ", d.type.name, d.objcClassName, "class", "-",
                        d.source.kind == Model.Kind.CATEGORY || since == null ? "-" : since, "-",
                        deprecated(d.source.availability)));
        for(Sig s : d.classMethods) {
            selector(d, s, "+", since, informal);
        }
        for(Sig s : d.instanceMethods) {
            selector(d, s, "-", since, informal);
        }
    }

    private void selector(final Decl d, final Sig s, final String kind, final String since, final boolean informal) {
        if(redeclared.contains(s)) {
            return;
        }
        final String v = max(since, s.origin().availability.introduced());
        // Methods of protocols and informal protocols and action methods are not necessarily implemented
        final String origin = s.origin().protocol ? "protocol" : informal ? "informal" : s.origin().action ? "action" : "-";
        // Deprecation of the method or of the class declaring it
        final String deprecated = s.origin().availability.isDeprecated()
                ? deprecated(s.origin().availability) : deprecated(d.source.availability);
        selectors.computeIfAbsent(d.framework.javaPackage, k -> new ArrayList<>()).add(
                String.join(" ", d.type.name, d.objcClassName, kind, s.origin().selector, v == null ? "-" : v, origin,
                        deprecated));
    }

    /**
     * @return Deprecation version, <code>any</code> when deprecated without version or <code>-</code>
     */
    private static String deprecated(final Model.Availability availability) {
        if(!availability.isDeprecated()) {
            return "-";
        }
        return availability.deprecated().isEmpty() ? "any" : availability.deprecated();
    }

    private boolean isStructName(final Model.Struct s) {
        return model.structs.values().stream().filter(o -> o.framework() == s.framework())
                .filter(o -> o.name().equals(s.name())).findFirst().orElse(null) == s;
    }

    private void write(final Model.Framework framework, final String name, final String content) throws IOException {
        final Path file = sources(framework).resolve(framework.javaPackage.replace('.', '/')).resolve(name + ".java");
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
        count++;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Declarations

    private String reserve(final Model.Framework framework, final String name) {
        String candidate = name;
        for(int i = 2; names.get(framework).contains(candidate); i++) {
            candidate = name + i;
        }
        names.get(framework).add(candidate);
        return candidate;
    }

    private void declare() {
        // Reserve names of structures first as referenced from mapped types already
        for(Model.Struct s : model.structs.values()) {
            names.get(s.framework()).add(s.name());
        }
        for(Model.Callback c : model.callbacks) {
            names.get(c.framework()).add(c.name());
        }
        for(Model.ObjCType t : model.classes.values()) {
            if(names.get(t.framework).contains(t.name)) {
                report.add("Class " + t.name + ": name in use");
            }
            names.get(t.framework).add(t.name);
            final Decl d = new Decl(t, t.framework, t.name, false);
            d.objcClassName = t.name;
            classDecls.put(t.name, d);
            decls.put(d.type.name, d);
        }
        for(Model.ObjCType t : model.protocols.values()) {
            if("NSObject".equals(t.name)) {
                // Methods are inlined in root classes
                continue;
            }
            final String name = names.get(t.framework).contains(t.name) ? reserve(t.framework, t.name + "Protocol")
                    : reserve(t.framework, t.name);
            final Decl d = new Decl(t, t.framework, name, true);
            protocolDecls.put(t.name, d);
            decls.put(d.type.name, d);
        }
        for(Model.ObjCType t : model.categories.values()) {
            final String category = t.name;
            final String extended = t.superName;
            final String name;
            if(category.isEmpty()) {
                name = extended + "Extension";
            }
            else if(category.startsWith(extended)) {
                name = category;
            }
            else {
                name = extended + (category.startsWith("NS") ? category.substring(2) : category);
            }
            final Decl d = new Decl(t, t.framework, names.get(t.framework).contains(name)
                    ? reserve(t.framework, name + "Category") : reserve(t.framework, name), false);
            d.objcClassName = extended;
            decls.put(d.type.name, d);
        }
        // Hierarchy
        for(Decl d : decls.values()) {
            final Model.ObjCType t = d.source;
            if(!d.isInterface) {
                if(t.superName != null) {
                    d.superclass = classDecls.get(t.superName);
                    if(d.superclass == null) {
                        report.add(String.format("%s: superclass %s not mapped", d.javaName, t.superName));
                        d.superclass = classDecls.get("NSObject");
                    }
                }
            }
            for(String p : t.protocols) {
                final Decl i = protocolDecls.get(p);
                if(i != null) {
                    d.interfaces.add(i);
                }
                else if("NSObject".equals(p) && !d.isInterface && d.superclass == null) {
                    d.inline.add(model.protocols.get(p));
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Resolution of inherited methods

    private boolean isSubtype(final JType a, final JType b) {
        if(a.equals(b)) {
            return true;
        }
        if(a.isPrimitive() || b.isPrimitive()) {
            return false;
        }
        final Decl d = decls.get(a.name);
        if(d == null) {
            return false;
        }
        if(b.equals(JType.OBJC_OBJECT)) {
            return true;
        }
        if(d.superclass != null && isSubtype(d.superclass.type, b)) {
            return true;
        }
        for(Decl i : d.interfaces) {
            if(isSubtype(i.type, b)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Merge inherited signatures keeping the most specific return type
     *
     * @return False if incompatible
     */
    private boolean merge(final Map<String, Sig> into, final Map<String, Sig> from, final boolean check) {
        for(Sig s : from.values()) {
            final Sig e = into.get(s.key());
            if(e == null) {
                continue;
            }
            if(!isSubtype(s.ret(), e.ret()) && !isSubtype(e.ret(), s.ret())) {
                return false;
            }
        }
        if(!check) {
            for(Sig s : from.values()) {
                final Sig e = into.get(s.key());
                if(e == null || (isSubtype(s.ret(), e.ret()) && !s.ret().equals(e.ret()))) {
                    into.put(s.key(), s);
                }
            }
        }
        return true;
    }

    private void resolve(final Decl d, final Set<Decl> visiting) {
        if(d.instanceAll != null) {
            return;
        }
        if(!visiting.add(d)) {
            throw new IllegalStateException("Cycle at " + d.javaName);
        }
        final Map<String, Sig> instances = new LinkedHashMap<>();
        final Map<String, Sig> classes = new LinkedHashMap<>();
        if(d.superclass != null) {
            resolve(d.superclass, visiting);
            instances.putAll(d.superclass.instanceAll);
            classes.putAll(d.superclass.classAll);
        }
        final List<Sig> candidates = new ArrayList<>();
        for(Decl i : new ArrayList<>(d.interfaces)) {
            resolve(i, visiting);
            if(merge(instances, i.instanceAll, true)) {
                merge(instances, i.instanceAll, false);
            }
            else {
                report.add(String.format("%s: conflicting declarations inherited from %s, inlined", d.javaName, i.javaName));
                d.interfaces.remove(i);
                candidates.addAll(i.instanceAll.values());
            }
        }
        final Set<String> unavailable = new HashSet<>();
        final List<Model.Method> own = new ArrayList<>(d.source.methods.values());
        for(Model.ObjCType p : d.inline) {
            own.addAll(p.methods.values());
        }
        // Protocols may be adopted by root classes other than NSObject
        final JType self = d.isInterface ? JType.OBJC_OBJECT : d.type;
        final List<Sig> classCandidates = new ArrayList<>();
        final List<Sig> ownCandidates = new ArrayList<>();
        for(Model.Method m : own) {
            if(m.unavailable) {
                unavailable.add(m.key());
                continue;
            }
            if(m.unsupported != null) {
                continue;
            }
            if(m.classMethod && d.isInterface) {
                continue;
            }
            final Sig s = new Sig(javaName(m.selector), params(m.params), m.returnsInstancetype() ? self : m.returnType, m, d);
            (m.classMethod ? classCandidates : ownCandidates).add(s);
        }
        // Own declarations take precedence over inlined protocols
        ownCandidates.addAll(candidates.stream().map(s -> s.withReturn(s.ret(), d)).toList());
        declare(d, instances, ownCandidates, d.instanceMethods);
        declare(d, classes, classCandidates, d.classMethods);
        if(!d.isInterface && d.source.kind == Model.Kind.CLASS) {
            redeclare(d, instances, d.instanceMethods, unavailable, false);
            redeclare(d, classes, d.classMethods, unavailable, true);
        }
        d.instanceAll = instances;
        d.classAll = classes;
        d.unavailable.addAll(unavailable);
        visiting.remove(d);
    }

    private void declare(final Decl d, final Map<String, Sig> inherited, final List<Sig> candidates, final List<Sig> emitted) {
        final Set<String> keys = new HashSet<>();
        for(Sig s : candidates) {
            if(!keys.add(s.key())) {
                continue;
            }
            final Sig e = inherited.get(s.key());
            if(e == null) {
                emitted.add(s);
                inherited.put(s.key(), s);
            }
            else if(s.ret().equals(e.ret())) {
                if(d.isInterface || e.declaredIn.isInterface == d.isInterface) {
                    // Inherited unchanged
                    continue;
                }
                // Declare in class to document although inherited from protocol
                emitted.add(s);
                inherited.put(s.key(), s);
            }
            else if(isSubtype(s.ret(), e.ret())) {
                emitted.add(s);
                inherited.put(s.key(), s);
            }
            else {
                report.add(String.format("%s %s: return type %s incompatible with %s inherited from %s",
                        d.javaName, s.origin().signature, s.ret(), e.ret(), e.declaredIn().javaName));
            }
        }
    }

    /**
     * Redeclare inherited methods returning <code>instancetype</code> with covariant return type
     */
    private void redeclare(final Decl d, final Map<String, Sig> inherited, final List<Sig> emitted,
                           final Set<String> unavailable, final boolean classMethods) {
        for(Sig e : new ArrayList<>(inherited.values())) {
            if(e.declaredIn() == d || !e.origin().returnsInstancetype() || e.declaredIn().isInterface) {
                continue;
            }
            if(e.origin().classMethod != classMethods || unavailable.contains(e.origin().key())) {
                continue;
            }
            if(isSubtype(d.type, e.ret()) && !d.type.equals(e.ret())) {
                final Sig s = e.withReturn(d.type, d);
                redeclared.add(s);
                emitted.add(s);
                inherited.put(s.key(), s);
            }
        }
    }

    private static List<Model.Param> params(final List<Model.Param> params) {
        final List<Model.Param> result = new ArrayList<>();
        final Set<String> used = new HashSet<>();
        for(int i = 0; i < params.size(); i++) {
            String name = params.get(i).name();
            if(name == null || name.isEmpty()) {
                name = "arg" + i;
            }
            if(KEYWORDS.contains(name)) {
                name = name + "_";
            }
            while(!used.add(name)) {
                name = name + i;
            }
            result.add(new Model.Param(name, params.get(i).type()));
        }
        return result;
    }

    /**
     * Java method name for selector as resolved by Rococoa replacing underscores with colons
     */
    static String javaName(final String selector) {
        final String name = (selector.endsWith(":") ? selector.substring(0, selector.length() - 1) : selector).replace(':', '_');
        if(KEYWORDS.contains(name) || RESERVED_METHODS.contains(name)) {
            return name + "_";
        }
        return name;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Rendering

    /**
     * Tracks imports of a compilation unit
     */
    private final class Imports {
        private final Model.Framework framework;
        private final Map<String, String> imported = new TreeMap<>();
        private final Set<String> extra = new TreeSet<>();

        Imports(final Model.Framework framework) {
            this.framework = framework;
        }

        String ref(final JType t) {
            if(t.isPrimitive()) {
                return t.name;
            }
            final String simple = t.simpleName();
            if(t.packageName().equals(framework.javaPackage) || t.packageName().equals("java.lang")) {
                return simple;
            }
            if(names.get(framework).contains(simple) || "_Class".equals(simple)) {
                return t.name;
            }
            final String existing = imported.putIfAbsent(simple, t.name);
            if(existing == null || existing.equals(t.name)) {
                return simple;
            }
            return t.name;
        }

        void add(final String statement) {
            extra.add(statement);
        }

        String render() {
            final Set<String> lines = new TreeSet<>(extra);
            for(String q : imported.values()) {
                lines.add("import " + q + ";");
            }
            return lines.isEmpty() ? "" : String.join("\n", lines) + "\n\n";
        }
    }

    private String unit(final Model.Framework framework, final Imports imports, final CharSequence body) {
        return header() + "package " + framework.javaPackage + ";\n\n" + imports.render() + body;
    }

    private String header() {
        return HEADER + "// Generated by rococoa-generator from the headers of macOS SDK " + provenance + ". Do not edit.\n\n";
    }

    /**
     * Annotates the package with the frameworks to load for its classes
     *
     * @param frameworks Frameworks declaring classes mapped in the same package
     */
    private String renderPackage(final Set<Model.Framework> frameworks) {
        final String names = frameworks.stream().map(f -> '"' + f.library + '"').collect(Collectors.joining(", "));
        final StringBuilder out = new StringBuilder(header());
        javadoc(out, "", List.of("Mappings for " + frameworks.stream().map(f -> f.library).collect(Collectors.joining(" and "))
                + "."), Model.Availability.NONE);
        return out.append("@NativeFramework(").append(frameworks.size() == 1 ? names : "{" + names + "}").append(")\n")
                .append("package ").append(frameworks.iterator().next().javaPackage).append(";\n\n")
                .append("import org.rococoa.NativeFramework;\n").toString();
    }

    private static String escape(final String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("@", "&#64;")
                .replace("*/", "*&#47;").replace("\n", " ");
    }

    private static void javadoc(final StringBuilder out, final String indent, final List<String> lines,
                                final Model.Availability availability) {
        final List<String> all = new ArrayList<>(lines);
        final List<String> tags = new ArrayList<>();
        if(availability.introduced() != null) {
            tags.add("@since macOS " + availability.introduced());
        }
        if(availability.isDeprecated()) {
            final StringBuilder d = new StringBuilder("@deprecated");
            if(!availability.deprecated().isEmpty()) {
                d.append(" Deprecated in macOS ").append(availability.deprecated()).append('.');
            }
            if(availability.message() != null) {
                d.append(' ').append(escape(availability.message()));
            }
            tags.add(d.toString());
        }
        if(!tags.isEmpty()) {
            if(!all.isEmpty()) {
                all.add("");
            }
            all.addAll(tags);
        }
        if(all.isEmpty()) {
            return;
        }
        out.append(indent).append("/**\n");
        for(String l : all) {
            out.append(indent).append(" *").append(l.isEmpty() ? "" : " " + l).append('\n');
        }
        out.append(indent).append(" */\n");
        if(availability.isDeprecated()) {
            out.append(indent).append("@Deprecated\n");
        }
    }

    private void method(final StringBuilder out, final Imports imports, final Sig s, final String indent, final String modifiers) {
        out.append('\n');
        javadoc(out, indent, List.of("<code>" + escape(s.origin().signature) + "</code>"), s.origin().availability);
        out.append(indent).append(modifiers).append(imports.ref(s.ret())).append(' ').append(s.name()).append('(');
        for(int i = 0; i < s.params().size(); i++) {
            if(i > 0) {
                out.append(", ");
            }
            final Model.Param p = s.params().get(i);
            out.append(imports.ref(p.type())).append(' ').append(p.name());
        }
        out.append(");\n");
    }

    /**
     * Class methods to render as static methods delegating to <code>CLASS</code>. Classes declare all inherited class
     * methods as an inherited static method would message the superclass, except class methods of <code>NSObject</code>
     * not redeclared to reduce size. Categories message the extended class and declare their own class methods only.
     * Skips methods with the signature of an instance method of the type or a subclass as a static method must not hide
     * an instance method and methods marked unavailable.
     */
    private List<Sig> statics(final Decl d) {
        final Collection<Sig> candidates = d.source.kind == Model.Kind.CLASS ? d.classAll.values() : d.classMethods;
        return candidates.stream()
                .filter(s -> s.declaredIn() == d || !"NSObject".equals(s.declaredIn().objcClassName))
                .filter(s -> !d.subtreeInstances.contains(s.key()))
                .filter(s -> !isUnavailable(d, s.origin().key())).toList();
    }

    private static boolean isUnavailable(final Decl d, final String key) {
        for(Decl c = d; c != null; c = c.superclass) {
            if(c.unavailable.contains(key)) {
                return true;
            }
        }
        return false;
    }

    private void staticMethod(final StringBuilder out, final Imports imports, final Sig s) {
        out.append('\n');
        javadoc(out, "    ", List.of("<code>" + escape(s.origin().signature) + "</code>"), s.origin().availability);
        out.append("    public static ").append(imports.ref(s.ret())).append(' ').append(s.name()).append('(');
        out.append(s.params().stream().map(p -> imports.ref(p.type()) + " " + p.name()).collect(Collectors.joining(", ")));
        out.append(") {\n        ").append(s.ret().equals(JType.VOID) ? "" : "return ").append("CLASS.").append(s.name())
                .append('(').append(s.params().stream().map(Model.Param::name).collect(Collectors.joining(", ")))
                .append(");\n    }\n");
    }

    private List<String> typeDoc(final Decl d) {
        final String what;
        switch(d.source.kind) {
            case PROTOCOL:
                what = "Protocol <code>" + d.source.name + "</code>";
                break;
            case CATEGORY:
                what = "Category <code>" + d.objcClassName + "(" + d.source.name + ")</code>";
                break;
            default:
                what = "Class <code>" + d.source.name + "</code>";
        }
        return List.of(what + " declared in <code>" + d.source.header + "</code>.");
    }

    private String renderClass(final Decl d) throws IOException {
        final Imports imports = new Imports(d.framework);
        final StringBuilder out = new StringBuilder();
        javadoc(out, "", typeDoc(d), d.source.availability);
        out.append("public abstract class ").append(d.javaName);
        if(d.superclass != null) {
            out.append(" extends ").append(imports.ref(d.superclass.type));
        }
        final List<String> interfaces = new ArrayList<>();
        if(d.superclass == null) {
            interfaces.add(imports.ref(JType.OBJC_OBJECT));
        }
        for(Decl i : d.interfaces) {
            interfaces.add(imports.ref(i.type));
        }
        if(!interfaces.isEmpty()) {
            out.append(" implements ").append(String.join(", ", interfaces));
        }
        out.append(" {\n\n");
        out.append("    public static final _Class CLASS = ").append(imports.ref(new JType("org.rococoa.Rococoa")))
                .append(".createClass(\"").append(d.objcClassName).append("\", _Class.class);\n\n");
        out.append("    public interface _Class extends ")
                .append(d.superclass != null ? imports.ref(d.superclass.type) + "._Class" : imports.ref(JType.OBJC_CLASS))
                .append(" {\n");
        for(Sig s : d.classMethods) {
            method(out, imports, s, "        ", "");
        }
        out.append("    }\n");
        for(Sig s : statics(d)) {
            staticMethod(out, imports, s);
        }
        for(Sig s : d.instanceMethods) {
            method(out, imports, s, "    ", "public abstract ");
        }
        out.append("}\n");
        return unit(d.framework, imports, out);
    }

    private String renderInterface(final Decl d) throws IOException {
        final Imports imports = new Imports(d.framework);
        final StringBuilder out = new StringBuilder();
        javadoc(out, "", typeDoc(d), d.source.availability);
        out.append("public interface ").append(d.javaName).append(" extends ");
        if(d.interfaces.isEmpty()) {
            out.append(imports.ref(JType.OBJC_OBJECT));
        }
        else {
            out.append(d.interfaces.stream().map(i -> imports.ref(i.type)).collect(Collectors.joining(", ")));
        }
        out.append(" {\n");
        for(Sig s : d.instanceMethods) {
            method(out, imports, s, "    ", "");
        }
        out.append("}\n");
        return unit(d.framework, imports, out);
    }

    private static String fieldName(final String name) {
        return KEYWORDS.contains(name) ? name + "_" : name;
    }

    private String renderStruct(final Model.Struct s) {
        final Imports imports = new Imports(s.framework());
        final StringBuilder out = new StringBuilder();
        javadoc(out, "", List.of("Structure <code>" + s.name() + "</code> declared in <code>" + s.header() + "</code>."),
                Model.Availability.NONE);
        final String structure = imports.ref(new JType("com.sun.jna.Structure"));
        out.append("@").append(structure).append(".FieldOrder({")
                .append(s.fields().stream().map(f -> "\"" + fieldName(f.name()) + "\"").collect(Collectors.joining(", ")))
                .append("})\n");
        out.append("public class ").append(s.name()).append(" extends ").append(structure)
                .append(" implements ").append(structure).append(".ByValue {\n");
        for(Model.Field f : s.fields()) {
            out.append("    public ").append(imports.ref(f.type())).append(' ').append(fieldName(f.name())).append(";\n");
        }
        out.append('\n').append("    public ").append(s.name()).append("() {\n    }\n");
        out.append("}\n");
        return unit(s.framework(), imports, out);
    }

    private String renderCallback(final Model.Callback c) {
        final Imports imports = new Imports(c.framework());
        final StringBuilder out = new StringBuilder();
        javadoc(out, "", List.of("Callback <code>" + c.name() + "</code> declared in <code>" + c.header() + "</code>.",
                "<p><code>" + escape(c.signature()) + "</code>",
                "<p>Keep a reference to the implementation as long as it can be called from native code."), c.availability());
        out.append("public interface ").append(c.name()).append(" extends ")
                .append(imports.ref(new JType("com.sun.jna.Callback"))).append(" {\n\n    ")
                .append(imports.ref(c.returnType())).append(" callback(")
                .append(params(c.params()).stream().map(p -> imports.ref(p.type()) + " " + p.name())
                        .collect(Collectors.joining(", ")))
                .append(");\n}\n");
        return unit(c.framework(), imports, out);
    }

    /**
     * Write manifest with SDK used for generation merged into the manifest of the module jar
     */
    private void manifest(final Model.Framework f) throws IOException {
        final Path file = sources(f).resolve("META-INF/MANIFEST.MF");
        Files.createDirectories(file.getParent());
        Files.write(file, List.of(
                "Manifest-Version: 1.0",
                "Rococoa-SDK-Version: " + provenance.sdk(),
                "Rococoa-Xcode-Version: " + provenance.xcode(),
                ""), StandardCharsets.UTF_8);
    }

    /**
     * Javadoc and initializer for constant with value differing by architecture
     */
    private static final String ARCH_NOTE = "Value is %s on arm64 and %s on x86_64. Not a compile-time constant and "
            + "therefore not usable as <code>case</code> label.";

    private static String literal(final long value, final boolean wide) {
        if(wide) {
            if(value >= Integer.MIN_VALUE && value <= Integer.MAX_VALUE) {
                return value + "L";
            }
            return "0x" + Long.toHexString(value).toUpperCase() + "L";
        }
        final int v = (int) value;
        if(v >= -65536 && v <= Integer.MAX_VALUE) {
            return Integer.toString(v);
        }
        return "0x" + Integer.toHexString(v).toUpperCase();
    }

    private void constants(final StringBuilder out, final Imports imports, final Model.Enum e) {
        for(Model.Constant c : e.constants) {
            out.append('\n');
            final Long x86 = model.x86Constants.get(c.name());
            if(x86 == null) {
                javadoc(out, "    ", List.of(), c.availability());
                out.append("    public static final ").append(e.wide ? "long " : "int ").append(c.name()).append(" = ")
                        .append(literal(c.value(), e.wide)).append(";\n");
                continue;
            }
            javadoc(out, "    ", List.of(String.format(ARCH_NOTE, literal(c.value(), e.wide), literal(x86, e.wide))),
                    c.availability());
            out.append("    public static final ").append(e.wide ? "long " : "int ").append(c.name()).append(" = ")
                    .append(imports.ref(PLATFORM)).append(".isARM() ? ").append(literal(c.value(), e.wide))
                    .append(" : ").append(literal(x86, e.wide)).append(";\n");
        }
    }

    /**
     * Structures with handwritten mapping
     */
    private static final Set<JType> STRUCTS = Set.of(JType.NSRECT, JType.NSPOINT, JType.NSSIZE, JType.NSRANGE, JType.CFRANGE);

    private static final JType PLATFORM = new JType("com.sun.jna.Platform");

    private String renderEnum(final Model.Enum e) {
        final Imports imports = new Imports(e.framework);
        final StringBuilder out = new StringBuilder();
        javadoc(out, "", List.of("Constants of <code>" + e.name + "</code> declared in <code>" + e.header + "</code>."),
                e.availability);
        out.append("public final class ").append(e.name).append(" {\n\n");
        out.append("    private ").append(e.name).append("() {\n    }\n");
        constants(out, imports, e);
        out.append("}\n");
        return unit(e.framework, imports, out);
    }

    private String renderConstants(final Model.Framework f, final List<Model.Enum> enums) {
        final Imports imports = new Imports(f);
        final StringBuilder out = new StringBuilder();
        final String name = f.library + "Constants";
        javadoc(out, "", List.of("Constants and global variables declared in " + f.library + "."), Model.Availability.NONE);
        out.append("public final class ").append(name).append(" {\n\n");
        out.append("    private ").append(name).append("() {\n    }\n");
        final Set<String> declared = new HashSet<>();
        for(Model.Enum e : enums) {
            final Model.Enum filtered = new Model.Enum(e.name, e.framework, e.header, e.wide, e.availability);
            e.constants.stream().filter(c -> declared.add(c.name())).forEach(filtered.constants::add);
            constants(out, imports, filtered);
        }
        for(Model.Global g : model.globals) {
            if(g.framework() != f) {
                continue;
            }
            if(g.value() != null) {
                out.append('\n');
                final String x86 = model.x86Globals.get(g.name());
                if(x86 == null) {
                    javadoc(out, "    ", List.of("<code>" + escape(g.signature()) + "</code>"), g.availability());
                    out.append("    public static final ").append(imports.ref(global(g.type()))).append(' ').append(g.name())
                            .append(" = ").append(g.value()).append(";\n");
                    continue;
                }
                javadoc(out, "    ", List.of("<code>" + escape(g.signature()) + "</code>",
                        "<p>" + String.format(ARCH_NOTE, g.value(), x86)), g.availability());
                out.append("    public static final ").append(imports.ref(global(g.type()))).append(' ').append(g.name())
                        .append(" = ").append(imports.ref(PLATFORM)).append(".isARM() ? ").append(g.value())
                        .append(" : ").append(x86).append(";\n");
                continue;
            }
            final String expression = global(imports, g);
            if(expression == null) {
                model.skipped.add(String.format("Global %s: type %s", g.signature(), g.type()));
                continue;
            }
            out.append('\n');
            javadoc(out, "    ", List.of("<code>" + escape(g.signature()) + "</code>"), g.availability());
            final JType type = global(g.type());
            out.append("    public static ").append(imports.ref(type)).append(' ').append(g.name()).append("() {\n")
                    .append("        return ").append(expression).append(";\n    }\n");
        }
        if(model.globals.stream().anyMatch(g -> g.framework() == f && g.value() == null && isStruct(g.type()))) {
            final String structure = imports.ref(new JType("com.sun.jna.Structure"));
            out.append("\n    /**\n     * Copy to not write to constant memory when passing the structure to a function\n     */\n");
            out.append("    private static <T extends ").append(structure).append("> T copy(final ")
                    .append(imports.ref(JType.POINTER)).append(" address, final T structure) {\n")
                    .append("        structure.getPointer().write(0, address.getByteArray(0, structure.size()), 0, structure.size());\n")
                    .append("        structure.read();\n")
                    .append("        return structure;\n    }\n");
        }
        out.append("}\n");
        return unit(f, imports, out);
    }

    private boolean isStruct(final JType type) {
        return STRUCTS.contains(type)
                || model.structs.values().stream().anyMatch(s -> JType.of(s.framework().javaPackage, s.name()).equals(type));
    }

    private static JType global(final JType type) {
        if(type.equals(JType.CGFLOAT)) {
            return JType.DOUBLE;
        }
        if(type.equals(JType.NSINTEGER) || type.equals(JType.NSUINTEGER) || type.equals(JType.NATIVE_LONG)) {
            return JType.LONG;
        }
        return type;
    }

    private String global(final Imports imports, final Model.Global g) {
        final String address = String.format("%s.getInstance(\"%s\").getGlobalVariableAddress(\"%s\")",
                imports.ref(new JType("com.sun.jna.NativeLibrary")), g.framework().library, g.name());
        final JType t = g.type();
        if(decls.containsKey(t.name) && !decls.get(t.name).isInterface) {
            return String.format("%s.wrap(%s.getGlobal(\"%s\", \"%s\"), %s.class)", imports.ref(new JType("org.rococoa.Rococoa")),
                    imports.ref(JType.ID), g.framework().library, g.name(), imports.ref(t));
        }
        if(t.equals(JType.DOUBLE) || t.equals(JType.CGFLOAT)) {
            return address + ".getDouble(0)";
        }
        if(t.equals(JType.FLOAT)) {
            return address + ".getFloat(0)";
        }
        if(t.equals(JType.INT)) {
            return address + ".getInt(0)";
        }
        if(t.equals(JType.LONG) || t.equals(JType.NSINTEGER) || t.equals(JType.NSUINTEGER)) {
            return address + ".getLong(0)";
        }
        if(t.equals(JType.NATIVE_LONG)) {
            return address + ".getNativeLong(0).longValue()";
        }
        if(t.equals(JType.SHORT)) {
            return address + ".getShort(0)";
        }
        if(t.equals(JType.BYTE)) {
            return address + ".getByte(0)";
        }
        if(t.equals(JType.BOOLEAN)) {
            return address + ".getByte(0) != 0";
        }
        if(t.equals(JType.POINTER)) {
            return address + ".getPointer(0)";
        }
        if(isStruct(t)) {
            return String.format("copy(%s, new %s())", address, imports.ref(t));
        }
        return null;
    }

    private String renderLibrary(final Model.Framework f) {
        final Imports imports = new Imports(f);
        final StringBuilder out = new StringBuilder();
        final String name = f.library + "Library";
        javadoc(out, "", List.of("Functions exported by " + f.library + "."), Model.Availability.NONE);
        final String library = imports.ref(new JType("com.sun.jna.Library"));
        out.append("public interface ").append(name).append(" extends ").append(library).append(" {\n\n");
        out.append("    ").append(name).append(" INSTANCE = ").append(imports.ref(new JType("com.sun.jna.Native")))
                .append(".load(\"").append(f.library).append("\", ").append(name).append(".class,\n")
                .append("            ").append(imports.ref(new JType("java.util.Collections"))).append(".singletonMap(")
                .append(library).append(".OPTION_TYPE_MAPPER, new ")
                .append(imports.ref(new JType("org.rococoa.internal.RococoaTypeMapper"))).append("()));\n");
        final Set<String> declared = new HashSet<>();
        for(Model.Function fn : model.functions) {
            if(fn.framework() != f || !declared.add(fn.name())) {
                continue;
            }
            out.append('\n');
            final List<String> doc = new ArrayList<>();
            doc.add("<code>" + escape(fn.signature()) + "</code>");
            if(fn.release() != null) {
                doc.add("<p>Follows the Create Rule. The caller owns the reference returned or set in an out parameter and "
                        + "must release it with <code>" + fn.release() + "</code>.");
            }
            javadoc(out, "    ", doc, fn.availability());
            out.append("    ").append(imports.ref(fn.returnType())).append(' ').append(fn.name()).append('(');
            final List<Model.Param> params = params(fn.params());
            for(int i = 0; i < params.size(); i++) {
                if(i > 0) {
                    out.append(", ");
                }
                out.append(imports.ref(params.get(i).type())).append(' ').append(params.get(i).name());
            }
            out.append(");\n");
        }
        out.append("}\n");
        return unit(f, imports, out);
    }
}
