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

import com.sun.jna.ptr.ByReference;
import org.junit.Test;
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

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Uses the generated Foundation and AppKit mappings
 */
public class GeneratedMappingsTest extends RococoaTestCase {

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
}
