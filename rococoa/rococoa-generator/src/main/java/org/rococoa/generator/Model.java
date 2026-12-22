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
        APPKIT("AppKit", "org.rococoa.cocoa.appkit", "rococoa-appkit", FOUNDATION),
        COREGRAPHICS("CoreGraphics", "org.rococoa.cocoa.coregraphics", "rococoa-coregraphics", FOUNDATION) {
            @Override
            public boolean callbacks() {
                return true;
            }
        },
        LOCALAUTHENTICATION("LocalAuthentication", "org.rococoa.cocoa.localauthentication", "rococoa-localauthentication", FOUNDATION),
        SERVICEMANAGEMENT("ServiceManagement", "org.rococoa.cocoa.servicemanagement", "rococoa-servicemanagement", FOUNDATION),
        USERNOTIFICATIONS("UserNotifications", "org.rococoa.cocoa.usernotifications", "rococoa-usernotifications", FOUNDATION),
        SECURITY("Security", "org.rococoa.cocoa.security", "rococoa-security",
                List.of("SecTrust", "kSecTrust", "SecKeychain", "kSecKeychain", "errSec", "SecItemClass", "SecItemAttr",
                        "kSecClass", "kSecAttr", "SecProtocolType", "SecAuthenticationType"), FOUNDATION),
        SECURITYINTERFACE("SecurityInterface", "org.rococoa.cocoa.securityinterface", "rococoa-securityinterface",
                FOUNDATION, APPKIT),
        QUICKLOOKUI("QuickLookUI", "org.rococoa.cocoa.quicklook", "rococoa-quicklook", FOUNDATION, APPKIT),
        QUICKLOOKTHUMBNAILING("QuickLookThumbnailing", "org.rococoa.cocoa.quicklook", "rococoa-quicklook", FOUNDATION, APPKIT,
                QUICKLOOKUI);

        public final String library;
        public final String javaPackage;
        public final String module;
        /**
         * Frameworks with generated types available as dependency of the module
         */
        private final Set<Framework> dependencies;
        /**
         * Name prefixes of declarations to include or empty to include all declarations of framework
         */
        private final List<String> includes;

        Framework(final String library, final String javaPackage, final String module, final Framework... dependencies) {
            this(library, javaPackage, module, List.of(), dependencies);
        }

        /**
         * @param includes Name prefixes of declarations to include from framework only used partially
         */
        Framework(final String library, final String javaPackage, final String module, final List<String> includes,
                  final Framework... dependencies) {
            this.library = library;
            this.javaPackage = javaPackage;
            this.module = module;
            this.includes = includes;
            this.dependencies = Set.of(dependencies);
        }

        /**
         * @param name Name of declaration
         * @return False if declaration is excluded by include prefixes
         */
        public boolean includes(final String name) {
            return includes.isEmpty() || includes.stream().anyMatch(name::startsWith);
        }

        /**
         * @return Umbrella header parsed
         */
        public String header() {
            return String.format("%s/%s.h", library, library);
        }

        /**
         * @return True if types generated for framework can be referenced from this framework
         */
        public boolean sees(final Framework framework) {
            return this == framework || dependencies.contains(framework);
        }

        /**
         * @return True to map function pointer types declared in framework to callback interfaces. Mapped to pointers
         * by default to keep the signatures of existing mappings. Override in framework to enable.
         */
        public boolean callbacks() {
            return false;
        }

        public static Framework forPackage(final String javaPackage) {
            for(Framework f : values()) {
                if(f.javaPackage.equals(javaPackage)) {
                    return f;
                }
            }
            return null;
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

    /**
     * @param release Name of function to release the reference returned or set in an out parameter owned by the caller
     *                by the Create Rule or null if not owned
     */
    public record Function(String name, Framework framework, JType returnType, List<Param> params,
                           Availability availability, String signature, String release) {
    }

    /**
     * Function pointer type
     */
    public record Callback(String name, Framework framework, String header, JType returnType, List<Param> params,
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
    public final List<Callback> callbacks = new ArrayList<>();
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
    /**
     * Parameters mapped to a pointer because not reviewed to take the address of a single value
     */
    public final List<String> pointers = new ArrayList<>();
    /**
     * Parameters reviewed to take the address of a single value but no longer declared
     */
    public final List<String> unusedSingleValues = new ArrayList<>();
}
