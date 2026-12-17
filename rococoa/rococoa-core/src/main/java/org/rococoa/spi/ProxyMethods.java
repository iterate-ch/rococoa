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

import org.rococoa.ID;
import org.rococoa.internal.OCInvocationCallbacks;

/**
 * Implements methods of Java objects on their Objective-C proxies such that messages sent to the proxy call the Java
 * method directly instead of being forwarded with <code>forwardInvocation:</code> and an <code>NSInvocation</code>.
 */
public interface ProxyMethods {

    /**
     * Change the class of a proxy created with forwarding to the Java object to a subclass implementing the methods
     * of the Java object. Messages not implemented by the subclass are still forwarded.
     *
     * @param proxy     Instance of <code>ProxyForJava</code> not yet used
     * @param callbacks Callbacks of the proxy referencing the Java object. Not retained by the implementation such that
     *                  the caller controls the lifetime of the Java object.
     */
    void bind(ID proxy, OCInvocationCallbacks callbacks);
}
