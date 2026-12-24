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

package org.rococoa;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Names the frameworks declaring the Objective-C classes mapped in a package. Classes are only registered with the
 * Objective-C runtime once their framework is loaded. {@link Rococoa#createClass(String, Class)} and
 * {@link Rococoa#create(String, Class)} load the frameworks when a class is not found.
 * <p>
 * Annotate the package in <code>package-info.java</code>
 * <pre>
 * &#64;NativeFramework("UserNotifications")
 * package org.rococoa.cocoa.usernotifications;
 * </pre>
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.PACKAGE)
public @interface NativeFramework {

    /**
     * @return Names of frameworks such as <code>UserNotifications</code>, loaded in order until the class is found
     */
    String[] value();
}
