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

package org.rococoa.cocoa.servicemanagement;

import org.junit.Test;
import org.rococoa.test.RococoaTestCase;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Reads the status of the main application service without registering it
 */
public class SMAppServiceTest extends RococoaTestCase {

    @Test
    public void testMainAppServiceStatus() {
        final SMAppService service = SMAppService.mainAppService();
        assertNotNull(service);
        final long status = service.status().longValue();
        assertTrue(String.valueOf(status), status == SMAppServiceStatus.SMAppServiceStatusNotRegistered
                || status == SMAppServiceStatus.SMAppServiceStatusEnabled
                || status == SMAppServiceStatus.SMAppServiceStatusRequiresApproval
                || status == SMAppServiceStatus.SMAppServiceStatusNotFound);
    }

    @Test
    public void testConstants() {
        assertEquals(12, ServiceManagementConstants.kSMErrorAlreadyRegistered);
        assertNotNull(ServiceManagementConstants.kSMDomainUserLaunchd());
    }
}
