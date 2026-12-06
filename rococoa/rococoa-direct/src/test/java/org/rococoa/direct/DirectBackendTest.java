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

package org.rococoa.direct;

import org.junit.Test;
import org.rococoa.internal.NativeBackends;
import org.rococoa.spi.NativeBackend;

import java.util.ServiceLoader;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class DirectBackendTest {

    @Test
    public void testSelectedWithoutProperty() {
        final NativeBackend backend = NativeBackends.select(null, ServiceLoader.load(NativeBackend.class));
        assertTrue(backend instanceof DirectBackend);
        assertEquals("direct", backend.getName());
    }
}
