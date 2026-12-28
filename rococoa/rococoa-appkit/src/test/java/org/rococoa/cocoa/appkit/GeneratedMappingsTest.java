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

package org.rococoa.cocoa.appkit;

import org.rococoa.test.GeneratedMappingsTestCase;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public class GeneratedMappingsTest extends GeneratedMappingsTestCase {

    @Override
    protected int minimumSelectors() {
        return 6000;
    }

    @Override
    protected int minimumByReferenceParameters() {
        return 40;
    }

    @Override
    protected Set<String> notImplemented() {
        return new HashSet<>(Arrays.asList(
                // Hook to be overridden by subclasses
                "org.rococoa.cocoa.appkit.NSTypesetter -[NSTypesetter willSetLineFragmentRect:forGlyphRange:usedRect:baselineOffset:]",
                // Declared as readwrite property but only the getter is implemented. Use addTitlebarAccessoryViewController:
                "org.rococoa.cocoa.appkit.NSWindow -[NSWindow setTitlebarAccessoryViewControllers:]"
        ));
    }
}
