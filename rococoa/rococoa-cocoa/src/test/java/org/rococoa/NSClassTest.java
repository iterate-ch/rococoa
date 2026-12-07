/*
 * Copyright 2007, 2008 Duncan McGregor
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

package org.rococoa;

import org.junit.Test;
import org.rococoa.cocoa.foundation.NSNumber;
import org.rococoa.test.RococoaTestCase;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class NSClassTest extends RococoaTestCase {

    @Test
    public void test() {
        NSNumber fortyTwo = NSNumber.CLASS.numberWithInt(42);
        ID idOfNSNumber = Foundation.getClass("NSNumber");
        ID idOfNSString = Foundation.getClass("NSString");
        assertTrue(fortyTwo.isKindOfClass(Rococoa.wrap(idOfNSNumber, ObjCClass.class, false)));
        assertFalse(fortyTwo.isKindOfClass(Rococoa.wrap(idOfNSString, ObjCClass.class, false)));

        assertTrue(fortyTwo.isKindOfClass(ObjCClass.CLASS.classWithName("NSNumber")));
        assertFalse(fortyTwo.isKindOfClass(ObjCClass.CLASS.classWithName("NSString")));
    }
}
