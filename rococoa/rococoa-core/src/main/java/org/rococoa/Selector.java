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
 
package org.rococoa;

import com.sun.jna.NativeLong;

public class Selector extends NativeLong {
    
    private  String name;

    public Selector() {
        this("undefined selector", 0);
    };
    
    public Selector(String name, long value) {
        super(value);
        this.name = name;
    }
    
    // used for setting name once we have got one from OC
    Selector initName(String name) {
        this.name = name;
        return this;
    }

    /**
     * Resolves the name from the runtime when not known yet. The value must be a registered selector,
     * as the runtime reads the name from the address of the selector.
     */
    public String getName() {
        if (name == null && longValue() != 0) {
            name = Foundation.selectorName(this);
        }
        return name;
    }

    /**
     * Does not resolve the name from the runtime to allow logging of arbitrary values
     * such as uninitialized out parameters.
     */
    @Override
    public String toString() {
        if (name == null) {
            return String.format("[Selector 0x%x]", longValue());
        }
        return String.format("[Selector %s]", name);
    }
    
}
