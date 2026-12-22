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

package org.rococoa.ffm;

import org.rococoa.spi.FoundationFunctions;
import org.rococoa.spi.MessageSender;
import org.rococoa.spi.NativeBackend;
import org.rococoa.spi.ProxyMethods;

/**
 * Binds native calls with Panama Foreign Function &amp; Memory API downcall handles. Requires <code>--enable-native-access</code> for the module or class path containing this class.
 */
public final class FfmBackend implements NativeBackend {

    @Override
    public String getName() {
        return "ffm";
    }

    @Override
    public int getPriority() {
        return 200;
    }

    @Override
    public MessageSender createMessageSender() {
        return new FfmMessageSender();
    }

    @Override
    public FoundationFunctions createFoundationFunctions() {
        return new FfmFoundationFunctions();
    }

    @Override
    public ProxyMethods createProxyMethods() {
        return new FfmProxyMethods();
    }
}
