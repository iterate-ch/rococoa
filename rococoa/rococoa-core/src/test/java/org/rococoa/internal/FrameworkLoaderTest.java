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

import org.junit.Test;
import org.rococoa.Foundation;
import org.rococoa.ID;
import org.rococoa.ObjCClass;
import org.rococoa.ObjCObject;
import org.rococoa.Rococoa;
import org.rococoa.RococoaException;
import org.rococoa.framework.LAContext;
import org.rococoa.framework.missing.MissingClass;
import org.rococoa.test.RococoaTestCase;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.*;

public class FrameworkLoaderTest extends RococoaTestCase {

    private interface Subtype extends LAContext._Class {
    }

    private static abstract class Implementation implements LAContext {
    }

    private static abstract class Subclass extends Implementation {
    }

    private static void assertNotLoaded(final String name) {
        try {
            Foundation.getClass(name);
        }
        catch(RococoaException e) {
            return;
        }
        fail(name + " is already loaded");
    }

    /**
     * Frameworks are loaded in the order named until the class is found. In a single test as a framework is never
     * unloaded.
     */
    @Test
    public void testLoad() {
        assertNotLoaded("LAContext");
        final LAContext context = Rococoa.create("LAContext", LAContext.class);
        assertEquals(Foundation.getClass("LAContext"), Foundation.send(context.id(), "class", ID.class));
        assertNotLoaded("UNNotificationSound");
        final LAContext._Class type = Rococoa.createClass("UNNotificationSound", LAContext._Class.class);
        assertEquals(Foundation.getClass("UNNotificationSound"), type.id());
        assertNotLoaded("SFAuthorizationView");
        final Subtype subtype = Rococoa.createClass("SFAuthorizationView", Subtype.class);
        assertEquals(Foundation.getClass("SFAuthorizationView"), subtype.id());
    }

    @Test
    public void testFrameworks() {
        assertEquals(Arrays.asList("NoSuchFrameworkForRococoa", "LocalAuthentication", "UserNotifications", "SecurityInterface"),
                Arrays.asList(FrameworkLoader.frameworks(Subclass.class).toArray()));
        assertEquals(Collections.emptySet(), FrameworkLoader.frameworks(ObjCObject.class));
    }

    @Test
    public void testClassNotFound() {
        try {
            Rococoa.createClass("NoSuchClassForRococoa", MissingClass.class);
            fail();
        }
        catch(RococoaException e) {
            assertTrue(e.getCause() instanceof ClassNotFoundException);
            assertEquals("NoSuchClassForRococoa", e.getCause().getMessage());
            // Missing framework is reported
            assertEquals(1, e.getSuppressed().length);
            assertTrue(e.getSuppressed()[0] instanceof UnsatisfiedLinkError);
        }
    }

    @Test(expected = RococoaException.class)
    public void testClassNotFoundWithoutAnnotation() {
        Rococoa.createClass("NoSuchClassForRococoa", ObjCClass.class);
    }
}
