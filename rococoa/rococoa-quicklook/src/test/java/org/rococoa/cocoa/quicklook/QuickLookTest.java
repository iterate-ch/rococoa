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

package org.rococoa.cocoa.quicklook;

import org.junit.Test;
import org.rococoa.Foundation;
import org.rococoa.ID;
import org.rococoa.cocoa.foundation.NSURL;
import org.rococoa.test.RococoaTestCase;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Resolves the generated QuickLookUI and QuickLookThumbnailing mappings at runtime without showing any UI
 */
public class QuickLookTest extends RococoaTestCase {

    private static boolean responds(final ID target, final String selector) {
        return Foundation.send(target, "respondsToSelector:", boolean.class, Foundation.selector(selector));
    }

    private static boolean instancesRespond(final ID cls, final String selector) {
        return Foundation.send(cls, "instancesRespondToSelector:", boolean.class, Foundation.selector(selector));
    }

    @Test
    public void testPreviewPanel() {
        final ID cls = QLPreviewPanel.CLASS.id();
        assertFalse(cls.isNull());
        assertEquals(Foundation.getClass("QLPreviewPanel"), cls);
        assertTrue(responds(cls, "sharedPreviewPanel"));
        assertTrue(responds(cls, "sharedPreviewPanelExists"));
        assertTrue(instancesRespond(cls, "reloadData"));
        assertTrue(instancesRespond(cls, "setDataSource:"));
        // NSPanel inherited from AppKit mapping
        assertTrue(instancesRespond(cls, "setFloatingPanel:"));
    }

    @Test
    public void testPreviewView() {
        final ID cls = QLPreviewView.CLASS.id();
        assertFalse(cls.isNull());
        assertTrue(instancesRespond(cls, "initWithFrame:style:"));
        assertTrue(instancesRespond(cls, "setPreviewItem:"));
    }

    @Test
    public void testPreviewItemConvenience() {
        // NSURL (QLPreviewConvenienceAdditions) conforms to QLPreviewItem. Load framework explicitly as NSURL is available
        // without
        assertNotNull(QuickLookUILibrary.INSTANCE);
        final NSURL url = NSURL.CLASS.fileURLWithPath(System.getProperty("user.home"));
        assertTrue(responds(url.id(), "previewItemURL"));
    }

    @Test
    public void testThumbnailGenerator() {
        final QLThumbnailGenerator generator = QLThumbnailGenerator.CLASS.sharedGenerator();
        assertNotNull(generator);
        assertTrue(instancesRespond(QLThumbnailGenerator.CLASS.id(), "generateBestRepresentationForRequest:completionHandler:"));
        assertFalse(QLThumbnailGenerationRequest.CLASS.id().isNull());
        assertEquals(4L, QLThumbnailGenerationRequestRepresentationTypes.QLThumbnailGenerationRequestRepresentationTypeThumbnail);
    }
}
