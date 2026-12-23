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

package org.rococoa.cocoa;

import org.junit.Test;
import org.rococoa.Rococoa;
import org.rococoa.cocoa.appkit.AppKitConstants;
import org.rococoa.cocoa.appkit.NSAttributedStringAppKitDocumentFormats;
import org.rococoa.cocoa.appkit.NSColor;
import org.rococoa.cocoa.appkit.NSColorSpace;
import org.rococoa.cocoa.appkit.NSFont;
import org.rococoa.cocoa.appkit.NSImage;
import org.rococoa.cocoa.appkit.NSMutableParagraphStyle;
import org.rococoa.cocoa.appkit.NSParagraphStyle;
import org.rococoa.cocoa.appkit.NSTextAlignment;
import org.rococoa.cocoa.foundation.NSAttributedString;
import org.rococoa.cocoa.foundation.NSData;
import org.rococoa.cocoa.foundation.NSDictionary;
import org.rococoa.cocoa.foundation.NSInteger;
import org.rococoa.cocoa.foundation.NSSize;
import org.rococoa.cocoa.foundation.NSString;
import org.rococoa.test.RococoaTestCase;

import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.rococoa.cocoa.Ranges.range;

/**
 * Generated AppKit mappings passing and returning <code>CGFloat</code> and structures and constants with values
 * differing by architecture
 */
public class AppKitMappingsTest extends RococoaTestCase {

    private static final double DELTA = 0.0001;

    @Test
    public void testColorComponents() {
        final NSColor color = NSColor.colorWithSRGBRed_green_blue_alpha(
                new CGFloat(0.25), new CGFloat(0.5), new CGFloat(0.75), new CGFloat(1));
        assertEquals(0.25, color.redComponent().doubleValue(), DELTA);
        assertEquals(0.5, color.greenComponent().doubleValue(), DELTA);
        assertEquals(0.75, color.blueComponent().doubleValue(), DELTA);
        assertEquals(1, color.alphaComponent().doubleValue(), DELTA);
        final NSColor red = NSColor.redColor().colorUsingColorSpace(NSColorSpace.sRGBColorSpace());
        assertEquals(1, red.redComponent().doubleValue(), DELTA);
        assertEquals(0, red.blueComponent().doubleValue(), DELTA);
    }

    @Test
    public void testFont() {
        final NSFont font = NSFont.systemFontOfSize(new CGFloat(13));
        assertEquals(13, font.pointSize().doubleValue(), DELTA);
        assertNotNull(font.fontName());
        assertNotNull(font.familyName());
        assertEquals(24, NSFont.boldSystemFontOfSize(new CGFloat(24)).pointSize().doubleValue(), DELTA);
    }

    @Test
    public void testImageSize() {
        final NSImage image = NSImage.alloc().initWithSize(new NSSize(32, 16));
        assertEquals(32, image.size().width.doubleValue(), DELTA);
        assertEquals(16, image.size().height.doubleValue(), DELTA);
        image.setSize(new NSSize(64, 48));
        assertEquals(64, image.size().width.doubleValue(), DELTA);
        assertEquals(48, image.size().height.doubleValue(), DELTA);
    }

    @Test
    public void testDefaultParagraphStyle() {
        assertEquals(NSTextAlignment.NSTextAlignmentNatural, NSParagraphStyle.defaultParagraphStyle().alignment().longValue());
    }

    /**
     * Values of <code>NSTextAlignmentCenter</code> and <code>NSTextAlignmentRight</code> differ between arm64 and
     * x86_64. Verified with the alignment written to RTF by AppKit.
     */
    @Test
    public void testTextAlignmentDifferingByArchitecture() {
        assertEquals("\\qc", rtfAlignment(NSTextAlignment.NSTextAlignmentCenter));
        assertEquals("\\qr", rtfAlignment(NSTextAlignment.NSTextAlignmentRight));
        assertEquals("\\qj", rtfAlignment(NSTextAlignment.NSTextAlignmentJustified));
        assertEquals("\\qc", rtfAlignment(AppKitConstants.NSCenterTextAlignment));
        assertEquals("\\qr", rtfAlignment(AppKitConstants.NSRightTextAlignment));
    }

    /**
     * @return RTF control word for alignment of paragraph written by AppKit
     */
    private static String rtfAlignment(final long alignment) {
        final NSMutableParagraphStyle style = NSMutableParagraphStyle.new_();
        style.setAlignment(new NSInteger(alignment));
        assertEquals(alignment, style.alignment().longValue());
        final NSDictionary attributes = NSDictionary.dictionaryWithObject_forKey(style.id(),
                AppKitConstants.NSParagraphStyleAttributeName().id());
        final NSAttributedString string = NSAttributedString.alloc().initWithString_attributes("Text", attributes);
        final NSData rtf = Rococoa.cast(string, NSAttributedStringAppKitDocumentFormats.class)
                .RTFFromRange_documentAttributes(range(0, 4), NSDictionary.dictionary());
        final String text = new String(rtf.bytes().getByteArray(0, rtf.length().intValue()), StandardCharsets.US_ASCII);
        for(String control : new String[]{"\\qc", "\\qr", "\\qj"}) {
            if(text.contains(control)) {
                return control;
            }
        }
        assertTrue(text, text.contains("\\pard"));
        return "\\ql";
    }
}
