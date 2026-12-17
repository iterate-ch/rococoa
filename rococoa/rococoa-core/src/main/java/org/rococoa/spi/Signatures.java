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

import java.lang.invoke.MethodType;

/**
 * Converts signature keys of {@link TypedMessageSender} to Java types.
 */
public final class Signatures {

    private Signatures() {
    }

    public static Class<?> type(final char kind) {
        switch (kind) {
            case 'V':
                return void.class;
            case 'B':
                return byte.class;
            case 'S':
                return short.class;
            case 'I':
                return int.class;
            case 'J':
                return long.class;
            case 'F':
                return float.class;
            case 'D':
                return double.class;
            default:
                throw new IllegalArgumentException(String.valueOf(kind));
        }
    }

    /**
     * @return Kind of primitive type
     */
    public static char kind(final Class<?> type) {
        if (type == void.class) {
            return 'V';
        }
        if (type == byte.class) {
            return 'B';
        }
        if (type == short.class) {
            return 'S';
        }
        if (type == int.class) {
            return 'I';
        }
        if (type == long.class) {
            return 'J';
        }
        if (type == float.class) {
            return 'F';
        }
        if (type == double.class) {
            return 'D';
        }
        throw new IllegalArgumentException(type.getName());
    }

    public static MethodType methodType(final String key) {
        final Class<?>[] parameters = new Class<?>[key.length() - 1];
        for (int i = 1; i < key.length(); i++) {
            parameters[i - 1] = type(key.charAt(i));
        }
        return MethodType.methodType(type(key.charAt(0)), parameters);
    }
}
