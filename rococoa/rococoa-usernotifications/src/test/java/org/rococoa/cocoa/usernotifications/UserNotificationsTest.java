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

package org.rococoa.cocoa.usernotifications;

import org.junit.Test;
import org.rococoa.Foundation;
import org.rococoa.ID;
import org.rococoa.Rococoa;
import org.rococoa.cocoa.foundation.NSUInteger;
import org.rococoa.test.RococoaTestCase;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Generated UserNotifications mappings resolve at runtime. Does not use the notification center as it requires the
 * process to be an application bundle and does not request authorization.
 */
public class UserNotificationsTest extends RococoaTestCase {

    @Test
    public void testNotificationCenter() {
        final ID center = UNUserNotificationCenter.CLASS.id();
        assertFalse(center.isNull());
        assertTrue(respondsToSelector(center, "currentNotificationCenter"));
        for(String selector : new String[]{
                "requestAuthorizationWithOptions:completionHandler:",
                "getNotificationSettingsWithCompletionHandler:",
                "addNotificationRequest:withCompletionHandler:",
                "removeDeliveredNotificationsWithIdentifiers:",
                "setDelegate:"}) {
            assertTrue(selector, Foundation.send(center, "instancesRespondToSelector:", boolean.class, Foundation.selector(selector)));
        }
    }

    @Test
    public void testNotificationRequest() {
        final UNMutableNotificationContent content = UNMutableNotificationContent.alloc().init();
        content.setTitle("Title");
        content.setBody("Body");
        content.setInterruptionLevel(new NSUInteger(0));
        final UNTimeIntervalNotificationTrigger trigger = UNTimeIntervalNotificationTrigger.triggerWithTimeInterval_repeats(60, false);
        final UNNotificationRequest request = UNNotificationRequest.requestWithIdentifier_content_trigger("identifier", content, trigger);
        assertEquals("identifier", request.identifier());
        assertEquals("Title", request.content().title());
        assertEquals("Body", request.content().body());
        assertEquals(60d, Rococoa.cast(request.trigger(), UNTimeIntervalNotificationTrigger.class).timeInterval(), 0d);
    }

    @Test
    public void testConstants() {
        assertEquals("UNErrorDomain", UserNotificationsConstants.UNErrorDomain().toString());
        assertEquals("com.apple.UNNotificationDefaultActionIdentifier", UserNotificationsConstants.UNNotificationDefaultActionIdentifier().toString());
        assertEquals(4L, UNAuthorizationOptions.UNAuthorizationOptionAlert);
        assertEquals(16L, UNNotificationPresentationOptions.UNNotificationPresentationOptionBanner);
    }

    private static boolean respondsToSelector(final ID objcClass, final String selector) {
        return Foundation.send(objcClass, "respondsToSelector:", boolean.class, Foundation.selector(selector));
    }
}
