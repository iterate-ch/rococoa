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
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.ptr.PointerByReference;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.rococoa.generator.LibClang.*;

/**
 * Convenience wrapper around {@link LibClang}
 */
public final class Clang {

    private static final LibClang lib = LibClang.INSTANCE;

    private final Map<Pointer, String> files = new HashMap<>();

    public static String string(final CXString.ByValue s) {
        try {
            final String value = lib.clang_getCString(s);
            return value == null ? "" : value;
        }
        finally {
            lib.clang_disposeString(s);
        }
    }

    public static CXCursor.ByValue copy(final CXCursor c) {
        final CXCursor.ByValue copy = new CXCursor.ByValue();
        copy.kind = c.kind;
        copy.xdata = c.xdata;
        copy.data0 = c.data0;
        copy.data1 = c.data1;
        copy.data2 = c.data2;
        return copy;
    }

    public static List<CXCursor.ByValue> children(final CXCursor.ByValue parent) {
        final List<CXCursor.ByValue> children = new ArrayList<>();
        final CXCursorVisitor visitor = (cursor, p, data) -> {
            children.add(copy(cursor));
            return CXChildVisit_Continue;
        };
        lib.clang_visitChildren(parent, visitor, null);
        return children;
    }

    public static String spelling(final CXCursor.ByValue c) {
        return string(lib.clang_getCursorSpelling(c));
    }

    public static String spelling(final CXType.ByValue t) {
        return string(lib.clang_getTypeSpelling(t));
    }

    /**
     * @return Path of the file containing the expansion location of the cursor or null
     */
    public String file(final CXCursor.ByValue c) {
        final PointerByReference file = new PointerByReference();
        lib.clang_getExpansionLocation(lib.clang_getCursorLocation(c), file, null, null, null);
        final Pointer f = file.getValue();
        if(null == f) {
            return null;
        }
        return files.computeIfAbsent(f, p -> string(lib.clang_getFileName(p)));
    }

    /**
     * Strip sugar not relevant for mapping such as nullability attributes and elaborated type names
     */
    public static CXType.ByValue strip(CXType.ByValue t) {
        while(true) {
            switch(t.kind) {
                case CXType_Attributed:
                    t = lib.clang_Type_getModifiedType(t);
                    break;
                case CXType_Elaborated:
                    t = lib.clang_Type_getNamedType(t);
                    break;
                default:
                    return t;
            }
        }
    }

    public static Model.Availability availability(final CXCursor.ByValue c) {
        final IntByReference alwaysDeprecated = new IntByReference();
        final IntByReference alwaysUnavailable = new IntByReference();
        final CXString deprecatedMessage = new CXString();
        final CXString unavailableMessage = new CXString();
        final CXPlatformAvailability[] platforms = (CXPlatformAvailability[]) new CXPlatformAvailability().toArray(16);
        final int count = Math.min(16, lib.clang_getCursorPlatformAvailability(c, alwaysDeprecated, deprecatedMessage,
                alwaysUnavailable, unavailableMessage, platforms, 16));
        String introduced = null;
        String deprecated = null;
        String message = null;
        if(alwaysDeprecated.getValue() != 0) {
            deprecated = "";
            message = take(deprecatedMessage);
        }
        else {
            take(deprecatedMessage);
        }
        take(unavailableMessage);
        for(int i = 0; i < count; i++) {
            final CXPlatformAvailability p = platforms[i];
            p.read();
            final String platform = lib.clang_getCString(p.platform);
            if("macos".equals(platform) || "macosx".equals(platform)) {
                introduced = version(p.introduced);
                final String d = version(p.deprecated);
                if(d != null) {
                    deprecated = d;
                    final String m = lib.clang_getCString(p.message);
                    if(m != null && !m.isEmpty()) {
                        message = m;
                    }
                }
            }
            lib.clang_disposeCXPlatformAvailability(p);
        }
        if(message != null && message.isEmpty()) {
            message = null;
        }
        if(introduced == null && deprecated == null) {
            return Model.Availability.NONE;
        }
        return new Model.Availability(introduced, deprecated, message);
    }

    private static String take(final CXString s) {
        if(null == s.data) {
            return null;
        }
        final CXString.ByValue v = new CXString.ByValue();
        v.data = s.data;
        v.privateFlags = s.privateFlags;
        return string(v);
    }

    private static String version(final CXVersion v) {
        if(v.major < 0) {
            return null;
        }
        final StringBuilder s = new StringBuilder().append(v.major);
        if(v.minor >= 0) {
            s.append('.').append(v.minor);
            if(v.subminor > 0) {
                s.append('.').append(v.subminor);
            }
        }
        return s.toString();
    }

    public static boolean isUnavailable(final CXCursor.ByValue c) {
        return lib.clang_getCursorAvailability(c) == CXAvailability_NotAvailable;
    }
}
