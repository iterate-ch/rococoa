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

import org.rococoa.spi.NativeBackend;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.ServiceLoader;
import java.util.logging.Logger;

/**
 * Selects the {@link NativeBackend} used by {@link org.rococoa.Foundation}.
 */
public final class NativeBackends {
    private static final Logger logging = Logger.getLogger("org.rococoa.foundation");

    /**
     * System property to select a backend by name
     */
    public static final String PROPERTY = "rococoa.msgsend";

    /**
     * Name of the built-in JNA interface mapping
     */
    public static final String JNA = "jna";

    private NativeBackends() {
    }

    /**
     * @return Backend found with {@link ServiceLoader} and selected with system property {@link #PROPERTY} or null
     * to use the built-in JNA interface mapping
     */
    public static NativeBackend select() {
        return select(System.getProperty(PROPERTY), ServiceLoader.load(NativeBackend.class, NativeBackends.class.getClassLoader()));
    }

    /**
     * @param property  Requested backend name or null
     * @param available Backends found
     * @return Backend matching the requested name, else the one with the highest priority. Null for JNA.
     */
    public static NativeBackend select(final String property, final Iterable<NativeBackend> available) {
        final List<NativeBackend> backends = new ArrayList<>();
        NativeBackend preferred = null;
        for (NativeBackend backend : available) {
            backends.add(backend);
            if (preferred == null || backend.getPriority() > preferred.getPriority()) {
                preferred = backend;
            }
        }
        if (property != null && !property.trim().isEmpty()) {
            final String name = property.trim().toLowerCase(Locale.ROOT);
            if (JNA.equals(name)) {
                logging.fine("Using jna backend for native calls");
                return null;
            }
            for (NativeBackend backend : backends) {
                if (backend.getName().equalsIgnoreCase(name)) {
                    logging.fine(String.format("Using %s backend for native calls", backend.getName()));
                    return backend;
                }
            }
            logging.warning(String.format("No backend %s for %s found in %s. Falling back to %s", property, PROPERTY,
                    names(backends), preferred == null ? JNA : preferred.getName()));
        }
        logging.fine(String.format("Using %s backend for native calls", preferred == null ? JNA : preferred.getName()));
        return preferred;
    }

    private static List<String> names(final List<NativeBackend> backends) {
        final List<String> names = new ArrayList<>();
        names.add(JNA);
        for (NativeBackend backend : backends) {
            names.add(backend.getName());
        }
        return names;
    }
}
