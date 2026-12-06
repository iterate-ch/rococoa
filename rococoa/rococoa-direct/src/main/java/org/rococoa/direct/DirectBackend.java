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

import org.rococoa.spi.FoundationFunctions;
import org.rococoa.spi.MessageSender;
import org.rococoa.spi.NativeBackend;

/**
 * Binds native calls with JNA direct mapping.
 */
public final class DirectBackend implements NativeBackend {

    @Override
    public String getName() {
        return "direct";
    }

    @Override
    public int getPriority() {
        return 100;
    }

    @Override
    public MessageSender createMessageSender() {
        return new DirectMappingMessageSender();
    }

    @Override
    public FoundationFunctions createFoundationFunctions() {
        return new DirectFoundationFunctions();
    }
}
