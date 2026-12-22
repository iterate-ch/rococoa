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

/**
 * Service provider for binding native calls, discovered with {@link java.util.ServiceLoader}. Add a backend such as
 * <code>rococoa-ffm</code> or <code>rococoa-direct</code> as a dependency to use it. With several backends on the
 * class path the one with the highest {@link #getPriority() priority} is used, unless system property
 * <code>rococoa.msgsend</code> names another one. Without any backend, all calls go through JNA interface mapping.
 */
public interface NativeBackend {

    /**
     * @return Name matched against system property <code>rococoa.msgsend</code>
     */
    String getName();

    /**
     * @return Higher values are preferred when several backends are available
     */
    int getPriority();

    /**
     * @return Fast path for <code>objc_msgSend</code>
     */
    MessageSender createMessageSender();

    /**
     * @return Core Foundation and runtime functions
     */
    FoundationFunctions createFoundationFunctions();

    /**
     * @return Methods implemented on Objective-C proxies for Java objects or null to forward all messages with
     * <code>NSInvocation</code>
     */
    default ProxyMethods createProxyMethods() {
        return null;
    }
}
