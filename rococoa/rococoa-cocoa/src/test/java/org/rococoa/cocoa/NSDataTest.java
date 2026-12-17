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

package org.rococoa.cocoa;

import org.junit.Test;
import org.rococoa.Rococoa;
import org.rococoa.cocoa.foundation.NSData;
import org.rococoa.cocoa.foundation.NSUInteger;
import org.rococoa.test.RococoaTestCase;

import static org.junit.Assert.assertEquals;

public class NSDataTest extends RococoaTestCase {

    @Test
    public void testInitWithBytes() throws Exception {
        byte[] bytes = "Hello".getBytes();

        NSData data = TestMappings.nsDataClass().dataWithBytes_length(bytes, new NSUInteger(bytes.length));
        assertEquals(bytes.length, data.length().intValue());

        byte[] resultBytes = new byte[bytes.length];
        Rococoa.cast(data, TestMappings.NSDataWithBytes.class).getBytes_length(resultBytes, new NSUInteger(resultBytes.length));
        assertEquals("Hello", new String(resultBytes));
    }
}
