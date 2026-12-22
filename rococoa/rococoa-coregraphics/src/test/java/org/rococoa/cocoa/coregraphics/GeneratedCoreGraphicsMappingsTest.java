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

package org.rococoa.cocoa.coregraphics;

import com.sun.jna.NativeLibrary;
import org.junit.Test;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Resolves all generated functions and global variables in CoreGraphics. Those introduced in a later macOS version
 * than running are skipped.
 */
public class GeneratedCoreGraphicsMappingsTest {

    /**
     * Declared as available since macOS 10.13 in the header but only exported together with
     * <code>CGBitmapContextCreateAdaptive</code> introduced in macOS 26
     */
    private static final String ADAPTIVE_MAXIMUM_BIT_DEPTH = "kCGAdaptiveMaximumBitDepth";

    private static final Path GENERATED = Paths.get("src/main/generated");

    /**
     * Version in Javadoc followed by the declaration of a function or getter for a global variable
     */
    private static final Pattern DECLARATION = Pattern.compile("(?:@since macOS (\\S+))|(?:(\\w+)\\([^()]*\\)(?:;| \\{)$)");

    private static int compare(final String a, final String b) {
        final String[] x = a.split("\\.");
        final String[] y = b.split("\\.");
        for(int i = 0; i < Math.max(x.length, y.length); i++) {
            final int c = Integer.compare(i < x.length ? Integer.parseInt(x[i]) : 0, i < y.length ? Integer.parseInt(y[i]) : 0);
            if(c != 0) {
                return c;
            }
        }
        return 0;
    }

    /**
     * @return Version of macOS introducing the declaration or empty string by name
     */
    private static Map<String, String> introduced(final Class<?> type) throws IOException {
        final Map<String, String> versions = new HashMap<>();
        String since = "";
        for(String line : Files.readAllLines(GENERATED.resolve(type.getName().replace('.', '/') + ".java"), StandardCharsets.UTF_8)) {
            if(line.trim().equals("/**")) {
                since = "";
                continue;
            }
            final Matcher matcher = DECLARATION.matcher(line);
            if(matcher.find()) {
                if(matcher.group(1) != null) {
                    since = matcher.group(1);
                }
                else {
                    versions.put(matcher.group(2), since);
                }
            }
        }
        return versions;
    }

    /**
     * Functions may be removed in a macOS release later than the SDK the mappings were generated from. Missing ones
     * are then only reported and not failing the test.
     */
    private static void verify(final String what, final List<String> missing) throws IOException {
        final Matcher sdk = Pattern.compile("Rococoa-SDK-Version: macosx(\\d+(?:\\.\\d+)*)").matcher(
                new String(Files.readAllBytes(GENERATED.resolve("META-INF/MANIFEST.MF")), StandardCharsets.UTF_8));
        assertTrue(sdk.find());
        final String os = System.getProperty("os.version");
        if(compare(os, sdk.group(1)) > 0) {
            if(!missing.isEmpty()) {
                System.err.printf("%s not available on macOS %s later than SDK %s used for generation:%n%s%n", what, os,
                        sdk.group(1), String.join("\n", missing));
            }
            return;
        }
        assertEquals(String.join("\n", missing), 0, missing.size());
    }

    private static boolean isAvailable(final Map<String, String> introduced, final String name) {
        assertTrue(name, introduced.containsKey(name));
        final String since = introduced.get(name);
        return since.isEmpty() || compare(since, System.getProperty("os.version")) <= 0;
    }

    @Test
    public void testFunctionsAvailable() throws Exception {
        final NativeLibrary library = NativeLibrary.getInstance("CoreGraphics");
        final Map<String, String> introduced = introduced(CoreGraphicsLibrary.class);
        final List<String> missing = new ArrayList<>();
        int count = 0;
        for(Method m : CoreGraphicsLibrary.class.getDeclaredMethods()) {
            if(!isAvailable(introduced, m.getName())) {
                continue;
            }
            count++;
            try {
                library.getFunction(m.getName());
            }
            catch(UnsatisfiedLinkError e) {
                missing.add(m.getName());
            }
        }
        assertTrue(count > 600);
        verify("Functions", missing);
    }

    @Test
    public void testGlobalsAvailable() throws Exception {
        final Map<String, String> introduced = introduced(CoreGraphicsConstants.class);
        assertEquals("10.13", introduced.put(ADAPTIVE_MAXIMUM_BIT_DEPTH, "26.0"));
        final List<String> missing = new ArrayList<>();
        int count = 0;
        for(Method m : CoreGraphicsConstants.class.getDeclaredMethods()) {
            if(!Modifier.isPublic(m.getModifiers()) || !isAvailable(introduced, m.getName())) {
                continue;
            }
            count++;
            try {
                if(null == m.invoke(null)) {
                    missing.add(m.getName());
                }
            }
            catch(InvocationTargetException e) {
                if(!(e.getCause() instanceof UnsatisfiedLinkError)) {
                    throw e;
                }
                missing.add(m.getName());
            }
        }
        assertTrue(count > 50);
        verify("Global variables", missing);
    }
}
