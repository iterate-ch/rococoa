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

package org.rococoa.cocoa.localauthentication;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.rococoa.ObjCObjectByReference;
import org.rococoa.cocoa.foundation.NSAutoreleasePool;
import org.rococoa.cocoa.foundation.NSError;
import org.rococoa.cocoa.foundation.NSInteger;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Calls the generated mappings without evaluating a policy as this would prompt the user.
 */
public class LAContextTest {

    private NSAutoreleasePool pool;

    @Before
    public void setup() {
        pool = NSAutoreleasePool.new_();
    }

    @After
    public void teardown() {
        pool.drain();
    }

    @Test
    public void testCanEvaluatePolicy() {
        final LAContext context = LAContext.alloc().init();
        assertNotNull(context);
        final ObjCObjectByReference reference = new ObjCObjectByReference();
        final boolean result = context.canEvaluatePolicy_error(
                new NSInteger(LAPolicy.LAPolicyDeviceOwnerAuthenticationWithBiometrics), reference);
        final NSError error = reference.getValueAs(NSError.class);
        if(result) {
            assertNull(error);
            final List<Long> types = Arrays.asList(LABiometryType.LABiometryTypeTouchID, LABiometryType.LABiometryTypeFaceID,
                    LABiometryType.LABiometryTypeOpticID);
            assertTrue(types.contains(context.biometryType().longValue()));
        }
        else {
            // No biometry available or enrolled
            assertNotNull(error);
            assertEquals(LocalAuthenticationConstants.LAErrorDomain().toString(), error.domain());
            assertTrue(error.code().longValue() < 0);
        }
        context.invalidate();
    }

    @Test
    public void testLocalizedReason() {
        final LAContext context = LAContext.alloc().init();
        context.setLocalizedReason("Read credentials");
        assertEquals("Read credentials", context.localizedReason());
        assertFalse(context.interactionNotAllowed());
        context.invalidate();
    }
}
