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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Declarations read from the SDK headers with types already mapped to Java
 */
public final class Model {

    public enum Framework {
        FOUNDATION("Foundation", "org.rococoa.cocoa.foundation", "rococoa-foundation"),
        APPKIT("AppKit", "org.rococoa.cocoa.appkit", "rococoa-appkit");

        public final String library;
        public final String javaPackage;
        public final String module;

        Framework(final String library, final String javaPackage, final String module) {
            this.library = library;
            this.javaPackage = javaPackage;
            this.module = module;
        }
    }

    /**
     * Availability on macOS
     *
     * @param introduced Version or null
     * @param deprecated Version, empty string when deprecated without version, or null
     * @param message    Deprecation message or null
     */
    public record Availability(String introduced, String deprecated, String message) {
        public static final Availability NONE = new Availability(null, null, null);

        public boolean isDeprecated() {
            return deprecated != null;
        }
    }

    public record Param(String name, JType type) {
    }

    public static final class Method {
        public final String selector;
        public final boolean classMethod;
        public final String signature;
        public final Availability availability;
        public JType returnType;
        public final List<Param> params = new ArrayList<>();
        /**
         * Reason the method cannot be mapped or null
         */
        public String unsupported;
        /**
         * Not available on macOS. Kept to suppress inherited redeclarations.
         */
        public boolean unavailable;
        /**
         * Declared in protocol
         */
        public boolean protocol;
        /**
         * Action method declared with <code>IBAction</code> return type
         */
        public boolean action;

        public Method(final String selector, final boolean classMethod, final String signature, final Availability availability) {
            this.selector = selector;
            this.classMethod = classMethod;
            this.signature = signature;
            this.availability = availability;
        }

        public boolean returnsInstancetype() {
            return returnType == JType.INSTANCETYPE;
        }

        public String key() {
            return (classMethod ? "+" : "-") + selector;
        }
    }

    public enum Kind {
        CLASS, PROTOCOL, CATEGORY
    }

    public static final class ObjCType {
        public final String name;
        public final Kind kind;
        public final Framework framework;
        /**
         * Superclass for classes, extended class for categories
         */
        public String superName;
        public String header;
        public Availability availability = Availability.NONE;
        public final Set<String> protocols = new LinkedHashSet<>();
        public final Map<String, Method> methods = new LinkedHashMap<>();

        public ObjCType(final String name, final Kind kind, final Framework framework) {
            this.name = name;
            this.kind = kind;
            this.framework = framework;
        }

        public void add(final Method method) {
            methods.putIfAbsent(method.key(), method);
        }
    }

    public record Constant(String name, long value, Availability availability) {
    }

    public static final class Enum {
        /**
         * Name or null for anonymous enumerations
         */
        public final String name;
        public final Framework framework;
        public final String header;
        public final boolean wide;
        public final Availability availability;
        public final List<Constant> constants = new ArrayList<>();

        public Enum(final String name, final Framework framework, final String header, final boolean wide, final Availability availability) {
            this.name = name;
            this.framework = framework;
            this.header = header;
            this.wide = wide;
            this.availability = availability;
        }
    }

    /**
     * Global variable
     *
     * @param value Java literal for constants initialized in header or null for exported variable
     */
    public record Global(String name, Framework framework, JType type, Availability availability, String signature,
                         String value) {
    }

    public record Function(String name, Framework framework, JType returnType, List<Param> params,
                           Availability availability, String signature) {
    }

    public record Field(String name, JType type) {
    }

    public record Struct(String name, Framework framework, String header, List<Field> fields) {
    }

    public final Map<String, ObjCType> classes = new LinkedHashMap<>();
    public final Map<String, ObjCType> protocols = new LinkedHashMap<>();
    /**
     * Categories on classes of another framework keyed by framework and category name
     */
    public final Map<String, ObjCType> categories = new LinkedHashMap<>();
    public final List<Enum> enums = new ArrayList<>();
    public final List<Global> globals = new ArrayList<>();
    public final List<Function> functions = new ArrayList<>();
    public final Map<String, Struct> structs = new LinkedHashMap<>();
    /**
     * Values on x86_64 of enumeration constants differing from arm64 by name
     */
    public final Map<String, Long> x86Constants = new LinkedHashMap<>();
    /**
     * Java literals on x86_64 of global constants differing from arm64 by name
     */
    public final Map<String, String> x86Globals = new LinkedHashMap<>();
    /**
     * Declarations skipped with reason
     */
    public final List<String> skipped = new ArrayList<>();
}
