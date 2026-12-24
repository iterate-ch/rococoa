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

package org.rococoa.cocoa;

import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.NativeLibrary;
import com.sun.jna.Pointer;
import com.sun.jna.ptr.ByReference;
import com.sun.jna.ptr.IntByReference;
import org.junit.Test;
import org.rococoa.Foundation;
import org.rococoa.ID;
import org.rococoa.ObjCObject;
import org.rococoa.ObjCObjectByReference;
import org.rococoa.Rococoa;
import org.rococoa.cocoa.appkit.AppKitConstants;
import org.rococoa.cocoa.appkit.AppKitLibrary;
import org.rococoa.cocoa.foundation.FoundationConstants;
import org.rococoa.cocoa.foundation.FoundationLibrary;
import org.rococoa.cocoa.foundation.NSComparisonResult;
import org.rococoa.cocoa.foundation.NSRange;
import org.rococoa.cocoa.foundation.NSString;
import org.rococoa.cocoa.foundation.NSStringCompareOptions;
import org.rococoa.cocoa.foundation.NSUInteger;
import org.rococoa.test.RococoaTestCase;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Verifies the generated Foundation and AppKit mappings against the Objective-C runtime. Classes and selectors
 * introduced in a later macOS version than running are skipped.
 */
public class GeneratedMappingsTest extends RococoaTestCase {

    /**
     * Initializes the classes given as arguments in a process with no framework loaded by other tests
     */
    public static final class Loader {
        public static void main(final String[] args) {
            for(String name : args) {
                try {
                    Class.forName(name);
                }
                catch(ClassNotFoundException | LinkageError e) {
                    Throwable cause = e;
                    while(cause.getCause() != null) {
                        cause = cause.getCause();
                    }
                    System.out.println("Failure loading " + name + ": " + cause);
                }
            }
            System.out.println("Loaded " + args.length);
        }
    }

    private static final class Entry {
        final String javaType;
        final String objcClass;
        final String kind;
        final String selector;
        final String introduced;
        /**
         * Declared in protocol or informal protocol or action method and therefore not necessarily implemented
         */
        final boolean optional;
        /**
         * Deprecated method or class and therefore possibly removed
         */
        final boolean deprecated;

        Entry(final String line) {
            final String[] fields = line.split(" ");
            javaType = fields[0];
            objcClass = fields[1];
            kind = fields[2];
            selector = fields[3];
            introduced = "-".equals(fields[4]) ? null : fields[4];
            optional = !"-".equals(fields[5]);
            deprecated = !"-".equals(fields[6]);
        }

        @Override
        public String toString() {
            return String.format("%s %s[%s %s]", javaType, kind, objcClass, selector);
        }
    }

    private static final String LIBRARIES = "# Libraries: ";

    /**
     * Read entries loading frameworks declaring the classes listed
     */
    private static List<Entry> entries() throws IOException {
        final List<Entry> entries = new ArrayList<>();
        try(InputStream in = GeneratedMappingsTest.class.getResourceAsStream("generated-selectors.txt")) {
            assertNotNull(in);
            final BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while((line = reader.readLine()) != null) {
                if(line.startsWith(LIBRARIES)) {
                    for(String library : line.substring(LIBRARIES.length()).split(" ")) {
                        NativeLibrary.getInstance(library);
                    }
                }
                else if(!line.isEmpty() && !line.startsWith("#")) {
                    entries.add(new Entry(line));
                }
            }
        }
        return entries;
    }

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

    private static boolean isAvailable(final Entry entry) {
        return entry.introduced == null || compare(entry.introduced, System.getProperty("os.version")) <= 0;
    }

    private static final Pattern SDK = Pattern.compile("macOS SDK macosx(\\d+(?:\\.\\d+)*)");

    /**
     * @return Version of macOS SDK the mappings were generated from as recorded in the header of the list
     */
    private static String sdkVersion() throws IOException {
        try(InputStream in = GeneratedMappingsTest.class.getResourceAsStream("generated-selectors.txt")) {
            assertNotNull(in);
            final BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while((line = reader.readLine()) != null && line.startsWith("#")) {
                final Matcher matcher = SDK.matcher(line);
                if(matcher.find()) {
                    return matcher.group(1);
                }
            }
        }
        throw new AssertionError("No SDK version in header of generated-selectors.txt");
    }

    /**
     * Classes and selectors may be removed or moved in a macOS release later than the SDK the mappings were generated
     * from. Missing ones are then only reported and not failing the test.
     *
     * @return True when running on the macOS version of the SDK used for generation or earlier
     */
    private static boolean isStrict() throws IOException {
        final String sdk = sdkVersion();
        final String os = System.getProperty("os.version");
        if(compare(os, sdk) > 0) {
            System.err.printf("Running on macOS %s later than SDK %s used for generation. Missing classes and selectors are only reported.%n", os, sdk);
            return false;
        }
        return true;
    }

    /**
     * Selector for Java method as resolved by Rococoa
     */
    private static String selector(final Method method) {
        String name = method.getName();
        if(name.endsWith("_")) {
            name = name.substring(0, name.length() - 1);
        }
        if(method.getParameterTypes().length > 0) {
            return name.replace('_', ':') + ":";
        }
        return name;
    }

    private static Set<String> selectors(final Class<?> type) {
        final Set<String> selectors = new HashSet<>();
        for(Method m : type.getMethods()) {
            if(Modifier.isAbstract(m.getModifiers())) {
                selectors.add(selector(m));
            }
        }
        return selectors;
    }

    @Test
    public void testFunctionsAndGlobals() {
        assertEquals("NSString", FoundationLibrary.INSTANCE.NSStringFromClass(NSString.CLASS));
        assertEquals(System.getProperty("user.home"), FoundationLibrary.INSTANCE.NSHomeDirectory());
        assertTrue(FoundationConstants.NSFoundationVersionNumber() > 0);
        assertEquals("NSLocalizedDescription", FoundationConstants.NSLocalizedDescriptionKey().toString());
        assertTrue(AppKitConstants.NSAppKitVersionNumber() > 0);
        assertEquals(1L, AppKitConstants.NSModalResponseOK);
    }

    @Test
    public void testEnumerations() {
        final NSString string = NSString.CLASS.stringWithString("Hello World");
        final NSRange range = string.rangeOfString_options("WORLD", new NSUInteger(NSStringCompareOptions.NSCaseInsensitiveSearch));
        assertEquals(6, range.getLocation());
        assertEquals(5, range.getLength());
        assertEquals(NSComparisonResult.NSOrderedSame, string.caseInsensitiveCompare("hello world").longValue());
    }

    @Test
    public void testSelectorsMapped() throws Exception {
        final Map<Class<?>, Set<String>> cache = new HashMap<>();
        final List<String> failures = new ArrayList<>();
        for(Entry e : entries()) {
            if("class".equals(e.kind)) {
                continue;
            }
            Class<?> type = Class.forName(e.javaType, false, getClass().getClassLoader());
            if("+".equals(e.kind)) {
                type = Class.forName(e.javaType + "$_Class", false, getClass().getClassLoader());
            }
            if(!cache.computeIfAbsent(type, GeneratedMappingsTest::selectors).contains(e.selector)) {
                failures.add(e.toString());
            }
        }
        assertEquals(String.join("\n", failures), 0, failures.size());
    }

    /**
     * Classes must load their framework. Uses a new process for each package, as frameworks loaded before hide classes
     * not loading their own.
     */
    @Test
    public void testFrameworksLoaded() throws Exception {
        final Map<String, List<String>> packages = new TreeMap<>();
        for(Entry e : entries()) {
            // Deprecated classes are possibly removed
            if("class".equals(e.kind) && !e.deprecated && isAvailable(e)) {
                packages.computeIfAbsent(e.javaType.substring(0, e.javaType.lastIndexOf('.')), k -> new ArrayList<>()).add(e.javaType);
            }
        }
        assertFalse(packages.isEmpty());
        final List<String> failures = new ArrayList<>();
        for(Map.Entry<String, List<String>> p : packages.entrySet()) {
            final List<String> command = new ArrayList<>(Arrays.asList(
                    Paths.get(System.getProperty("java.home"), "bin", "java").toString(),
                    "-Djna.library.path=" + System.getProperty("jna.library.path"),
                    "-cp", System.getProperty("java.class.path"), Loader.class.getName()));
            command.addAll(p.getValue());
            final Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
            final List<String> output = new ArrayList<>();
            try(BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while((line = reader.readLine()) != null) {
                    output.add(line);
                }
            }
            assertEquals(p.getKey() + "\n" + String.join("\n", output), 0, process.waitFor());
            assertTrue(String.join("\n", output), output.contains("Loaded " + p.getValue().size()));
            output.stream().filter(line -> line.startsWith("Failure loading ")).forEach(failures::add);
        }
        if(isStrict()) {
            assertEquals(String.join("\n", failures), 0, failures.size());
        }
        else {
            failures.forEach(System.err::println);
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    public void testClassesAvailable() throws Exception {
        final List<String> failures = new ArrayList<>();
        int count = 0;
        for(Entry e : entries()) {
            if(!"class".equals(e.kind) || !isAvailable(e)) {
                continue;
            }
            final ID objcClass = ID.fromLong(Pointer.nativeValue(ObjCRuntime.INSTANCE.objc_lookUpClass(e.objcClass)));
            if(objcClass.isNull()) {
                failures.add(e.toString());
                continue;
            }
            // Creates proxy implementing all abstract methods
            final Class<? extends ObjCObject> type = (Class<? extends ObjCObject>) Class.forName(e.javaType);
            assertNotNull(Rococoa.wrap(objcClass, type, false));
            count++;
        }
        assertTrue(count > 0);
        if(isStrict()) {
            assertEquals(String.join("\n", failures), 0, failures.size());
        }
        else if(!failures.isEmpty()) {
            System.err.printf("Classes not available:%n%s%n", String.join("\n", failures));
        }
    }

    /**
     * Parameters taking a buffer or array of multiple elements by Java type, method and index of parameter
     */
    private static final String[][] BUFFERS = {
            // Output buffers with count given by range or companion parameter
            {"org.rococoa.cocoa.foundation.NSString", "getCharacters_range", "0"},
            {"org.rococoa.cocoa.foundation.NSArray", "getObjects_range", "0"},
            {"org.rococoa.cocoa.foundation.NSIndexSet", "getIndexes_maxCount_inIndexRange", "0"},
            {"org.rococoa.cocoa.foundation.NSFastEnumeration", "countByEnumeratingWithState_objects_count", "1"},
            // Output buffers with number of elements not given by a parameter
            {"org.rococoa.cocoa.foundation.NSString", "getCharacters", "0"},
            {"org.rococoa.cocoa.foundation.NSArray", "getObjects", "0"},
            {"org.rococoa.cocoa.foundation.NSDictionary", "getObjects_andKeys", "0"},
            {"org.rococoa.cocoa.foundation.NSDictionary", "getObjects_andKeys", "1"},
            {"org.rococoa.cocoa.foundation.NSIndexPath", "getIndexes", "0"},
            {"org.rococoa.cocoa.appkit.NSBitmapImageRep", "getPixel_atX_y", "0"},
            {"org.rococoa.cocoa.appkit.NSBitmapImageRep", "setPixel_atX_y", "0"},
            {"org.rococoa.cocoa.appkit.NSLayoutManager", "getLineFragmentInsertionPointsForCharacterAtIndex_alternatePositions_inDisplayOrder_positions_characterIndexes", "3"},
            {"org.rococoa.cocoa.appkit.NSLayoutManager", "getLineFragmentInsertionPointsForCharacterAtIndex_alternatePositions_inDisplayOrder_positions_characterIndexes", "4"},
            {"org.rococoa.cocoa.appkit.NSOpenGLContext", "getValues_forParameter", "0"},
            {"org.rococoa.cocoa.appkit.AppKitLibrary", "NSDrawColorTiledRects", "3"},
            // Input arrays with count given by companion parameter
            {"org.rococoa.cocoa.foundation.NSArray", "arrayWithObjects_count", "0"},
            {"org.rococoa.cocoa.foundation.NSDictionary", "dictionaryWithObjects_forKeys_count", "0"},
            {"org.rococoa.cocoa.foundation.NSDictionary", "dictionaryWithObjects_forKeys_count", "1"}
    };

    /**
     * Buffer and array parameters must not be mapped to a by-reference type allocating memory for a single element
     * only as the native implementation writes or reads past its end for more than one element.
     */
    @Test
    public void testBufferParametersNotMappedByReference() throws Exception {
        final List<String> failures = new ArrayList<>();
        for(String[] buffer : BUFFERS) {
            final Class<?> type = Class.forName(buffer[0], false, getClass().getClassLoader());
            final int index = Integer.parseInt(buffer[2]);
            boolean found = false;
            for(Method method : type.getMethods()) {
                if(!method.getName().equals(buffer[1])) {
                    continue;
                }
                found = true;
                final Class<?> parameter = method.getParameterTypes()[index];
                if(ByReference.class.isAssignableFrom(parameter)) {
                    failures.add(String.format("%s.%s parameter %d mapped to %s", type.getSimpleName(), buffer[1], index,
                            parameter.getSimpleName()));
                }
            }
            assertTrue(String.format("No method %s in %s", buffer[1], buffer[0]), found);
        }
        assertEquals(String.join("\n", failures), 0, failures.size());
    }

    /**
     * List of parameters reviewed to take the address of a single value used by the generator
     */
    private static final Path SINGLE_VALUES = Paths.get("..", "rococoa-generator", "src", "main", "resources",
            "org", "rococoa", "generator", "single-values.txt");

    /**
     * Only parameters reviewed to take the address of a single value are mapped to a by-reference type
     */
    @Test
    public void testByReferenceParametersReviewed() throws Exception {
        final Set<String> reviewed = new HashSet<>();
        for(String line : Files.readAllLines(SINGLE_VALUES, StandardCharsets.UTF_8)) {
            if(!line.startsWith("#")) {
                // Without name of parameter
                reviewed.add(line.substring(0, line.lastIndexOf(' ')));
            }
        }
        final Set<String> failures = new TreeSet<>();
        final Set<String> found = new HashSet<>();
        for(Entry e : entries()) {
            if("class".equals(e.kind) || !e.selector.endsWith(":")) {
                continue;
            }
            final Class<?> type = Class.forName("+".equals(e.kind) ? e.javaType + "$_Class" : e.javaType, false,
                    getClass().getClassLoader());
            final String name = e.selector.substring(0, e.selector.length() - 1).replace(':', '_');
            for(Method method : type.getDeclaredMethods()) {
                if(method.getName().equals(name)) {
                    checkReviewed(method, e.selector, reviewed, found, failures);
                }
            }
        }
        for(Class<?> library : new Class<?>[]{FoundationLibrary.class, AppKitLibrary.class}) {
            for(Method method : library.getDeclaredMethods()) {
                checkReviewed(method, method.getName(), reviewed, found, failures);
            }
        }
        assertEquals(String.join("\n", failures), 0, failures.size());
        assertTrue(found.size() > 100);
    }

    private static void checkReviewed(final Method method, final String declaration, final Set<String> reviewed,
                                      final Set<String> found, final Set<String> failures) {
        final String[] parts = declaration.split(":");
        final Class<?>[] types = method.getParameterTypes();
        for(int i = 0; i < types.length; i++) {
            if(!ByReference.class.isAssignableFrom(types[i])) {
                continue;
            }
            if(reviewed.contains(declaration + " " + i)) {
                found.add(declaration + " " + i);
            }
            else if(!ObjCObjectByReference.class.equals(types[i]) || !parts[i].toLowerCase(Locale.ROOT).endsWith("error")) {
                // Only NSError ** is mapped without review
                failures.add(String.format("%s parameter %d mapped to %s", declaration, i, types[i].getSimpleName()));
            }
        }
    }

    /**
     * Selectors declared in headers but implemented neither by the class nor by any subclass
     */
    private static final Set<String> NOT_IMPLEMENTED = new HashSet<>(Arrays.asList(
            // Hook to be overridden by subclasses
            "org.rococoa.cocoa.appkit.NSTypesetter -[NSTypesetter willSetLineFragmentRect:forGlyphRange:usedRect:baselineOffset:]",
            // Declared as readwrite property but only the getter is implemented. Use addTitlebarAccessoryViewController:
            "org.rococoa.cocoa.appkit.NSWindow -[NSWindow setTitlebarAccessoryViewControllers:]"
    ));

    /**
     * Objective-C runtime functions to find the subclasses implementing a selector
     */
    private interface ObjCRuntime extends Library {
        ObjCRuntime INSTANCE = Native.load("objc", ObjCRuntime.class);

        Pointer objc_copyClassList(IntByReference count);

        Pointer class_getSuperclass(Pointer cls);

        Pointer object_getClass(Pointer object);

        Pointer class_copyMethodList(Pointer cls, IntByReference count);

        Pointer method_getName(Pointer method);

        String sel_getName(Pointer selector);

        /**
         * @return Null for class not registered unlike {@link Foundation#getClass(String)} throwing
         */
        Pointer objc_lookUpClass(String name);
    }

    /**
     * Selectors of methods implemented by class itself read without sending any message which could initialize the class
     */
    private static Set<String> methods(final Pointer cls) {
        final ObjCRuntime runtime = ObjCRuntime.INSTANCE;
        final IntByReference count = new IntByReference();
        final Pointer list = runtime.class_copyMethodList(cls, count);
        final Set<String> selectors = new HashSet<>();
        if(list != null) {
            try {
                for(Pointer method : list.getPointerArray(0, count.getValue())) {
                    selectors.add(runtime.sel_getName(runtime.method_getName(method)));
                }
            }
            finally {
                Native.free(Pointer.nativeValue(list));
            }
        }
        return selectors;
    }

    /**
     * @return Registered subclasses by class
     */
    private static Map<Pointer, List<Pointer>> hierarchy() {
        final ObjCRuntime runtime = ObjCRuntime.INSTANCE;
        final IntByReference count = new IntByReference();
        final Pointer list = runtime.objc_copyClassList(count);
        final Map<Pointer, List<Pointer>> subclasses = new HashMap<>();
        try {
            for(Pointer cls : list.getPointerArray(0, count.getValue())) {
                for(Pointer c = runtime.class_getSuperclass(cls); c != null; c = runtime.class_getSuperclass(c)) {
                    subclasses.computeIfAbsent(c, k -> new ArrayList<>()).add(cls);
                }
            }
        }
        finally {
            Native.free(Pointer.nativeValue(list));
        }
        return subclasses;
    }

    /**
     * Selectors declared in headers must be implemented by the class mapped or one of its subclasses, as for
     * initializers of class clusters implemented in private subclasses only. Deprecated selectors, methods of
     * protocols and action methods are not necessarily implemented. Selectors not available are written to
     * <code>target/unavailable-selectors.txt</code> and only fail the test when running on the macOS version of
     * the SDK used for generation or earlier.
     */
    @Test
    public void testSelectorsAvailable() throws Exception {
        final ObjCRuntime runtime = ObjCRuntime.INSTANCE;
        // Methods added to the class when the first instance is initialized such as safeAreaRect of NSView
        final ID view = Foundation.send(Foundation.send(Foundation.getClass("NSView"), "alloc", ID.class), "init", ID.class);
        Foundation.cfRelease(view);
        final Map<Pointer, List<Pointer>> hierarchy = hierarchy();
        final Map<Pointer, Set<String>> cache = new HashMap<>();
        final Set<String> unavailable = new TreeSet<>();
        int count = 0;
        for(Entry e : entries()) {
            if("class".equals(e.kind) || e.optional || e.deprecated || !isAvailable(e)) {
                continue;
            }
            final ID objcClass = ID.fromLong(Pointer.nativeValue(ObjCRuntime.INSTANCE.objc_lookUpClass(e.objcClass)));
            if(objcClass.isNull()) {
                continue;
            }
            count++;
            boolean responds = Foundation.send(objcClass,
                    "+".equals(e.kind) ? "respondsToSelector:" : "instancesRespondToSelector:",
                    boolean.class, Foundation.selector(e.selector));
            if(!responds) {
                // Implemented in private subclass such as for class clusters
                for(Pointer cls : hierarchy.getOrDefault(new Pointer(objcClass.longValue()), Collections.<Pointer>emptyList())) {
                    // Class methods are instance methods of the metaclass
                    final Pointer implementation = "+".equals(e.kind) ? runtime.object_getClass(cls) : cls;
                    if(cache.computeIfAbsent(implementation, GeneratedMappingsTest::methods).contains(e.selector)) {
                        responds = true;
                        break;
                    }
                }
            }
            if(!responds && !NOT_IMPLEMENTED.contains(e.toString())) {
                unavailable.add(e.toString());
            }
        }
        assertTrue(count > 10000);
        Files.write(Paths.get("target", "unavailable-selectors.txt"), unavailable, StandardCharsets.UTF_8);
        if(isStrict()) {
            assertTrue(String.format("Not available:%n%s", String.join("\n", unavailable)), unavailable.isEmpty());
        }
        else if(!unavailable.isEmpty()) {
            System.err.printf("Selectors not available:%n%s%n", String.join("\n", unavailable));
        }
    }
}
