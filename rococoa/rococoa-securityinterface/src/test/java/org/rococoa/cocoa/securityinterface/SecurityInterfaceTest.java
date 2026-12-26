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

package org.rococoa.cocoa.securityinterface;

import org.junit.Test;
import org.rococoa.Foundation;
import org.rococoa.ID;
import org.rococoa.ObjCClass;
import org.rococoa.cocoa.appkit.NSPanel;
import org.rococoa.cocoa.appkit.NSView;

import static org.junit.Assert.*;

/**
 * Resolves the generated classes of SecurityInterface at runtime without showing any user interface
 */
public class SecurityInterfaceTest {

    @Test
    public void testClassesResolved() {
        // Proxies must not be used as map keys as hashCode would be sent to the class
        final ObjCClass[] types = {SFCertificatePanel.CLASS, SFCertificateTrustPanel.CLASS, SFChooseIdentityPanel.CLASS,
                SFCertificateView.CLASS, SFKeychainSavePanel.CLASS, SFKeychainSettingsPanel.CLASS, SFAuthorizationView.CLASS};
        final String[] names = {"SFCertificatePanel", "SFCertificateTrustPanel", "SFChooseIdentityPanel",
                "SFCertificateView", "SFKeychainSavePanel", "SFKeychainSettingsPanel", "SFAuthorizationView"};
        for(int i = 0; i < types.length; i++) {
            final ID objcClass = Foundation.getClass(names[i]);
            assertFalse(names[i], objcClass.isNull());
            assertEquals(names[i], objcClass, types[i].id());
        }
    }

    @Test
    public void testHierarchy() {
        assertTrue(isSubclass(SFCertificateTrustPanel.CLASS, SFCertificatePanel.CLASS));
        assertTrue(isSubclass(SFCertificatePanel.CLASS, NSPanel.CLASS));
        assertTrue(isSubclass(SFChooseIdentityPanel.CLASS, NSPanel.CLASS));
        assertTrue(isSubclass(SFCertificateView.CLASS, NSView.CLASS));
        assertTrue(SFCertificateTrustPanel.class.getSuperclass() == SFCertificatePanel.class);
    }

    @Test
    public void testSelectors() {
        assertTrue(instancesRespond(SFCertificateTrustPanel.CLASS,
                "beginSheetForWindow:modalDelegate:didEndSelector:contextInfo:trust:message:"));
        assertTrue(instancesRespond(SFCertificateTrustPanel.CLASS, "runModalForTrust:message:"));
        assertTrue(instancesRespond(SFChooseIdentityPanel.CLASS, "runModalForIdentities:message:"));
        assertTrue(instancesRespond(SFCertificateView.CLASS, "setCertificate:"));
        assertTrue(Foundation.send(SFCertificateTrustPanel.CLASS.id(), "respondsToSelector:", boolean.class,
                Foundation.selector("sharedCertificateTrustPanel")));
    }

    private static boolean isSubclass(final ObjCClass type, final ObjCClass superclass) {
        return Foundation.send(type.id(), "isSubclassOfClass:", boolean.class, superclass.id());
    }

    private static boolean instancesRespond(final ObjCClass type, final String selector) {
        return Foundation.send(type.id(), "instancesRespondToSelector:", boolean.class,
                Foundation.selector(selector));
    }
}
