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

import com.sun.jna.Structure;
import org.junit.Test;
import org.rococoa.Foundation;
import org.rococoa.spi.AbstractMessageSenderTest;
import org.rococoa.spi.MessageSender;

import static org.junit.Assert.assertSame;

public class FfmMessageSenderTest extends AbstractMessageSenderTest {

    @Override
    protected MessageSender create() {
        return new FfmMessageSender();
    }

    @Override
    protected boolean supportsVariadic() {
        return true;
    }

    @Override
    protected boolean supportsStructures() {
        return true;
    }

    public static class Unsupported extends Structure implements Structure.ByValue {
        public String name;

        @Override
        protected java.util.List<String> getFieldOrder() {
            return java.util.Collections.singletonList("name");
        }
    }

    @Test
    public void testStructureLayoutNotSupported() {
        final MessageSender sender = create();
        assertSame(MessageSender.UNHANDLED, sender.send(int.class, NSString.stringWithString("a").id(),
                Foundation.selector("isEqual:"), false, new Object[]{new Unsupported()}));
    }
}
