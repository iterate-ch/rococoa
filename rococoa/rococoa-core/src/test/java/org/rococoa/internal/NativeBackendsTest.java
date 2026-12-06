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
import org.rococoa.spi.FoundationFunctions;
import org.rococoa.spi.MessageSender;
import org.rococoa.spi.NativeBackend;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

public class NativeBackendsTest {

    private static final class Backend implements NativeBackend {
        private final String name;
        private final int priority;

        Backend(final String name, final int priority) {
            this.name = name;
            this.priority = priority;
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public int getPriority() {
            return priority;
        }

        @Override
        public MessageSender createMessageSender() {
            throw new UnsupportedOperationException();
        }

        @Override
        public FoundationFunctions createFoundationFunctions() {
            throw new UnsupportedOperationException();
        }
    }

    private final NativeBackend direct = new Backend("direct", 100);
    private final NativeBackend ffm = new Backend("ffm", 200);
    private final List<NativeBackend> available = Arrays.asList(direct, ffm);

    @Test
    public void testNoBackendUsesJna() {
        assertNull(NativeBackends.select(null, Collections.<NativeBackend>emptyList()));
        assertNull(NativeBackends.select("ffm", Collections.<NativeBackend>emptyList()));
    }

    @Test
    public void testHighestPriorityWithoutProperty() {
        assertSame(ffm, NativeBackends.select(null, available));
        assertSame(ffm, NativeBackends.select(" ", available));
        assertSame(ffm, NativeBackends.select(null, Arrays.asList(ffm, direct)));
    }

    @Test
    public void testPropertySelectsByName() {
        assertSame(direct, NativeBackends.select("direct", available));
        assertSame(direct, NativeBackends.select(" Direct ", available));
        assertSame(ffm, NativeBackends.select("ffm", available));
        assertNull(NativeBackends.select("jna", available));
    }

    @Test
    public void testUnknownPropertyFallsBackToHighestPriority() {
        assertSame(ffm, NativeBackends.select("unknown", available));
        assertSame(direct, NativeBackends.select("ffm", Collections.singletonList(direct)));
    }
}
