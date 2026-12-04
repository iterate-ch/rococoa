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

import com.sun.jna.Native;

/**
 * Tracks nesting of Rococoa callbacks on the current thread to avoid failing detaches.
 * <p>
 * JNA attaches a native thread to the JVM for the duration of a callback and detaches it on return.
 * When callbacks nest on the same native thread (e.g. an Objective-C proxy for a Java object is messaged
 * from within another callback, as happens with {@code NSOperationQueue} or GCD worker threads), JNA also
 * tries to detach after the inner callback returns. The JVM refuses this as the outer callback still has
 * Java frames on the stack, and JNA prints {@code JNA: could not detach thread} to stderr.
 * <p>
 * Workaround for <a href="https://github.com/iterate-ch/rococoa/issues/21">#21</a>: a nested callback
 * disables the detach with {@link Native#detach(boolean) Native.detach(false)} before it returns, and the
 * outermost callback enables it again, so the thread is still detached when the outermost callback returns.
 * Native threads therefore get a new {@link Thread} for every outermost callback, as without this workaround.
 * <p>
 * Nesting is only seen between Rococoa callbacks. A Rococoa callback nested in another JNA callback can
 * still produce the warning.
 * <p>
 * Usage in a callback:
 * <pre>
 * CallbackThreads.enter();
 * try {
 *     ...
 * }
 * finally {
 *     CallbackThreads.exit();
 * }
 * </pre>
 */
public final class CallbackThreads {

    private static final class State {
        /** Number of Rococoa callbacks running on this thread */
        int depth;
        /** A nested callback disabled the detach */
        boolean detachDisabled;
    }

    private static final ThreadLocal<State> state = ThreadLocal.withInitial(State::new);

    private CallbackThreads() {
        //
    }

    /**
     * Call when entering a callback from native code.
     */
    public static void enter() {
        state.get().depth++;
    }

    /**
     * Call when returning from a callback to native code, after {@link #enter()}.
     */
    public static void exit() {
        final State s = state.get();
        if (--s.depth > 0) {
            // Nested in another callback on this thread. Detaching would fail as the outer callback
            // still has Java frames on the stack.
            if (!s.detachDisabled) {
                Native.detach(false);
                s.detachDisabled = true;
            }
            return;
        }
        state.remove();
        if (s.detachDisabled) {
            // Restore the default for the outermost callback
            try {
                Native.detach(true);
            }
            catch (IllegalStateException e) {
                // Thread is a JVM thread that is never detached
            }
        }
    }
}
