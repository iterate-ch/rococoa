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

package org.rococoa.cocoa.security;

import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.NativeLibrary;
import com.sun.jna.Pointer;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.ptr.PointerByReference;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

import static org.junit.Assert.*;

/**
 * Evaluates trust of a bundled self-signed certificate with the generated mappings. Does not access any keychain.
 */
public class SecurityLibraryTest {

    /**
     * Functions not included in the generated mappings
     */
    private interface CoreFoundation extends Library {
        CoreFoundation INSTANCE = Native.load("CoreFoundation", CoreFoundation.class);

        Pointer CFDataCreate(Pointer allocator, byte[] bytes, long length);

        Pointer CFArrayCreate(Pointer allocator, Pointer[] values, long count, Pointer callbacks);

        long CFArrayGetCount(Pointer array);

        long CFGetTypeID(Pointer cf);

        long CFStringGetLength(Pointer string);

        long CFErrorGetCode(Pointer error);

        void CFRelease(Pointer cf);
    }

    /**
     * Functions of Security not matching the prefixes of the generated mappings
     */
    private interface Security extends Library {
        Security INSTANCE = Native.load("Security", Security.class);

        Pointer SecCertificateCreateWithData(Pointer allocator, Pointer data);

        Pointer SecPolicyCreateBasicX509();
    }

    private static Pointer kCFTypeArrayCallBacks() {
        return NativeLibrary.getInstance("CoreFoundation").getGlobalVariableAddress("kCFTypeArrayCallBacks");
    }

    private static Pointer certificate() throws IOException {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        try(InputStream in = SecurityLibraryTest.class.getResourceAsStream("test.der")) {
            assertNotNull(in);
            final byte[] buffer = new byte[8192];
            for(int n; (n = in.read(buffer)) > 0; ) {
                out.write(buffer, 0, n);
            }
        }
        final byte[] der = out.toByteArray();
        final CoreFoundation cf = CoreFoundation.INSTANCE;
        final Pointer data = cf.CFDataCreate(null, der, der.length);
        try {
            final Pointer certificate = Security.INSTANCE.SecCertificateCreateWithData(null, data);
            assertNotNull(certificate);
            return certificate;
        }
        finally {
            cf.CFRelease(data);
        }
    }

    private static Pointer array(final Pointer... values) {
        return CoreFoundation.INSTANCE.CFArrayCreate(null, values, values.length, kCFTypeArrayCallBacks());
    }

    @Test
    public void testTypeIdentifiers() {
        assertTrue(SecurityLibrary.INSTANCE.SecTrustGetTypeID() > 0);
        assertTrue(SecurityLibrary.INSTANCE.SecKeychainGetTypeID() > 0);
        assertTrue(SecurityLibrary.INSTANCE.SecKeychainItemGetTypeID() > 0);
        assertNotEquals(SecurityLibrary.INSTANCE.SecTrustGetTypeID(), SecurityLibrary.INSTANCE.SecKeychainGetTypeID());
    }

    @Test
    public void testConstants() {
        assertEquals(0, SecurityConstants.errSecSuccess);
        assertEquals(-25300, SecurityConstants.errSecItemNotFound);
        assertEquals(4, SecTrustResultType.kSecTrustResultUnspecified);
        // Exported CFStringRef constants
        assertTrue(CoreFoundation.INSTANCE.CFStringGetLength(SecurityConstants.kSecTrustResultValue()) > 0);
        assertTrue(CoreFoundation.INSTANCE.CFStringGetLength(SecurityConstants.kSecClass()) > 0);
        assertTrue(CoreFoundation.INSTANCE.CFStringGetLength(SecurityConstants.kSecAttrAccount()) > 0);
    }

    @Test
    public void testEvaluateTrust() throws Exception {
        final CoreFoundation cf = CoreFoundation.INSTANCE;
        final SecurityLibrary security = SecurityLibrary.INSTANCE;
        final Pointer certificate = certificate();
        final Pointer policy = Security.INSTANCE.SecPolicyCreateBasicX509();
        final Pointer certificates = array(certificate);
        try {
            final PointerByReference reference = new PointerByReference();
            assertEquals(SecurityConstants.errSecSuccess,
                    security.SecTrustCreateWithCertificates(certificates, policy, reference));
            final Pointer trust = reference.getValue();
            assertNotNull(trust);
            try {
                assertEquals(security.SecTrustGetTypeID(), cf.CFGetTypeID(trust));
                assertEquals(1L, security.SecTrustGetCertificateCount(trust).longValue());
                // Self-signed certificate not trusted by default
                final PointerByReference error = new PointerByReference();
                assertFalse(security.SecTrustEvaluateWithError(trust, error));
                assertNotNull(error.getValue());
                assertTrue(cf.CFErrorGetCode(error.getValue()) != 0);
                cf.CFRelease(error.getValue());
                // Trusted with certificate as anchor
                assertEquals(SecurityConstants.errSecSuccess, security.SecTrustSetAnchorCertificates(trust, certificates));
                assertEquals(SecurityConstants.errSecSuccess, security.SecTrustSetAnchorCertificatesOnly(trust, (byte) 1));
                final PointerByReference none = new PointerByReference();
                assertTrue(security.SecTrustEvaluateWithError(trust, none));
                assertNull(none.getValue());
                final IntByReference result = new IntByReference();
                assertEquals(SecurityConstants.errSecSuccess, security.SecTrustGetTrustResult(trust, result.getPointer()));
                assertEquals(SecTrustResultType.kSecTrustResultUnspecified, result.getValue());
                final Pointer chain = security.SecTrustCopyCertificateChain(trust);
                assertNotNull(chain);
                assertEquals(1L, cf.CFArrayGetCount(chain));
                cf.CFRelease(chain);
            }
            finally {
                cf.CFRelease(trust);
            }
        }
        finally {
            cf.CFRelease(certificates);
            cf.CFRelease(policy);
            cf.CFRelease(certificate);
        }
    }
}
