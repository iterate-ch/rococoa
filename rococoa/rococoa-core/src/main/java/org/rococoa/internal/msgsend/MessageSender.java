/*
 * Copyright 2007, 2008, 2009 Duncan McGregor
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

package org.rococoa.internal.msgsend;

import org.rococoa.ID;
import org.rococoa.Selector;

/**
 * Fast path for sending an Objective-C message through a statically typed native binding of
 * <code>objc_msgSend</code> instead of JNA's generic, reflective <code>Function.invoke</code>.
 * <p>
 * Implementations only handle calls whose argument and return types can be reduced to primitives
 * (see {@link Signature}) and return {@link #UNHANDLED} for everything else, in which case the caller
 * falls back to the generic JNA path.
 */
public interface MessageSender {

    /**
     * Marker returned when the call cannot be handled by this sender.
     */
    Object UNHANDLED = new Object() {
        @Override
        public String toString() {
            return "UNHANDLED";
        }
    };

    /**
     * @param returnType Expected Java return type
     * @param receiver   Receiver
     * @param selector   Selector
     * @param varArgs    Whether the target method is variadic
     * @param args       Already marshalled arguments
     * @return Converted result or {@link #UNHANDLED}
     */
    Object send(Class<?> returnType, ID receiver, Selector selector, boolean varArgs, Object[] args);
}
