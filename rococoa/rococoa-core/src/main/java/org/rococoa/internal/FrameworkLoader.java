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

package org.rococoa.internal;

import com.sun.jna.NativeLibrary;
import org.rococoa.Foundation;
import org.rococoa.ID;
import org.rococoa.NativeFramework;
import org.rococoa.RococoaException;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Looks up Objective-C classes, loading the frameworks named with {@link NativeFramework} when required.
 */
public final class FrameworkLoader {

    /**
     * Keeps libraries loaded as only weakly referenced by JNA
     */
    private static final Map<String, NativeLibrary> libraries = new ConcurrentHashMap<>();

    /**
     * @param className Name of Objective-C class
     * @param type      Java type the class is mapped to. The frameworks are taken from the annotation of its package and
     *                  the packages of its supertypes.
     * @return Objective-C class
     * @throws RococoaException Class not found after loading the frameworks
     */
    public static ID getClass(final String className, final Class<?> type) {
        try {
            return Foundation.getClass(className);
        }
        catch(RococoaException notfound) {
            for(String framework : frameworks(type)) {
                try {
                    libraries.computeIfAbsent(framework, NativeLibrary::getInstance);
                    return Foundation.getClass(className);
                }
                catch(UnsatisfiedLinkError e) {
                    // Framework not available in this version of macOS
                    notfound.addSuppressed(e);
                }
                catch(RococoaException e) {
                    // Try next framework
                }
            }
            throw notfound;
        }
    }

    /**
     * @return Names of frameworks for type, followed by those of its supertypes
     */
    static Collection<String> frameworks(final Class<?> type) {
        final Set<String> names = new LinkedHashSet<>();
        collect(type, names);
        return names;
    }

    private static void collect(final Class<?> type, final Set<String> names) {
        if(type == null) {
            return;
        }
        final Package p = type.getPackage();
        if(p != null) {
            final NativeFramework annotation = p.getAnnotation(NativeFramework.class);
            if(annotation != null) {
                Collections.addAll(names, annotation.value());
            }
        }
        collect(type.getSuperclass(), names);
        for(Class<?> i : type.getInterfaces()) {
            collect(i, names);
        }
    }

    private FrameworkLoader() {
        //
    }
}
