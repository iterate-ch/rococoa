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

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class TypedMessageSenderTest {

    @Test
    public void testSignatureKey() {
        assertEquals("VJJ", TypedMessageSender.key(1L));
        assertEquals("IJJ", TypedMessageSender.key(4L));
        // Return D, arguments B J F
        assertEquals("DJJBJF", TypedMessageSender.key(((7L << 3 | 2L) << 3 | 5L) << 3 | 6L));
    }
}
