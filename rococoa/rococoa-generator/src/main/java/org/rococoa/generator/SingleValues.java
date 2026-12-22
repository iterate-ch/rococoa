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

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.TreeSet;

/**
 * Pointer parameters reviewed to take the address of a single value. Headers do not tell if a parameter such as
 * <code>NSUInteger *</code> points to a single value or to a buffer. Only parameters listed in
 * <code>single-values.txt</code> are mapped to a by-reference type allocating memory for one element. All others are
 * mapped to a pointer as the native implementation would write or read past the end of the allocation otherwise.
 */
final class SingleValues {

    private final Set<String> reviewed = new LinkedHashSet<>();
    private final Set<String> used = new LinkedHashSet<>();
    private final Set<String> unlisted = new TreeSet<>();

    SingleValues() throws IOException {
        try(BufferedReader reader = new BufferedReader(new InputStreamReader(
                SingleValues.class.getResourceAsStream("single-values.txt"), StandardCharsets.UTF_8))) {
            for(String line = reader.readLine(); line != null; line = reader.readLine()) {
                if(line.isBlank() || line.startsWith("#")) {
                    continue;
                }
                if(!line.matches("\\S+ \\d+ \\S+")) {
                    throw new IOException("Invalid line in single-values.txt: " + line);
                }
                if(!reviewed.add(line)) {
                    throw new IOException("Duplicate line in single-values.txt: " + line);
                }
            }
        }
    }

    /**
     * @param declaration Selector or function name
     * @param index       Position of parameter
     * @param name        Name of parameter
     * @param type        Type of parameter as declared
     * @return True if reviewed to point to a single value
     */
    boolean contains(final String declaration, final int index, final String name, final String type) {
        final String key = declaration + ' ' + index + ' ' + name;
        if(reviewed.contains(key)) {
            used.add(key);
            return true;
        }
        unlisted.add(key + " (" + type + ")");
        return false;
    }

    /**
     * @return Parameters mapped to a pointer because not listed. To be reviewed when updating the SDK.
     */
    Set<String> unlisted() {
        return unlisted;
    }

    /**
     * @return Entries not matching any declaration
     */
    Set<String> unused() {
        final Set<String> unused = new LinkedHashSet<>(reviewed);
        unused.removeAll(used);
        return unused;
    }
}
