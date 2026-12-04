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

package org.rococoa.internal;

import com.sun.jna.Callback;
import com.sun.jna.CallbackThreadInitializer;
import com.sun.jna.Native;

/**
 * Configures how native threads are attached to the JVM when they invoke Rococoa callbacks.
 * <p>
 * By default JNA attaches a native thread for the duration of a callback and detaches it on return.
 * When callbacks nest on the same native thread (e.g. an Objective-C proxy for a Java object is messaged
 * from within another callback, as happens with {@code NSOperationQueue} or GCD worker threads), JNA also
 * tries to detach after the inner callback returns. The JVM refuses this as the outer callback still has
 * Java frames on the stack, and JNA prints {@code JNA: could not detach thread} to stderr.
 * <p>
 * Workaround for <a href="https://github.com/iterate-ch/rococoa/issues/21">#21</a>: keep native threads
 * attached as daemon threads. JNA detaches them automatically when the native thread terminates. This also
 * saves the cost of attaching and detaching on every callback.
 */
public final class CallbackThreads {

    private static final CallbackThreadInitializer INITIALIZER =
            new CallbackThreadInitializer(true, false, "Rococoa Callback");

    private CallbackThreads() {
        //
    }

    /**
     * Register the Rococoa thread initializer for callback. Must be called before the callback is
     * first passed to native code.
     *
     * @return callback
     */
    public static <T extends Callback> T register(T callback) {
        Native.setCallbackThreadInitializer(callback, INITIALIZER);
        return callback;
    }
}
