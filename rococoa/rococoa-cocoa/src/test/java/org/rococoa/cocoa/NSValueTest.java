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
import org.rococoa.cocoa.foundation.NSDate;
import org.rococoa.cocoa.foundation.NSNumber;
import org.rococoa.cocoa.foundation.NSPoint;
import org.rococoa.cocoa.foundation.NSRange;
import org.rococoa.cocoa.foundation.NSRect;
import org.rococoa.cocoa.foundation.NSSize;
import org.rococoa.cocoa.foundation.NSComparisonResult;
import org.rococoa.cocoa.foundation.NSValue;
import org.rococoa.test.RococoaTestCase;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.rococoa.cocoa.Ranges.range;

/**
 * Generated mappings of <code>NSValue</code>, <code>NSNumber</code> and <code>NSDate</code> passing and returning
 * primitives and structures by value
 */
public class NSValueTest extends RococoaTestCase {

    private static final double DELTA = 0.0001;

    @Test
    public void testRange() {
        final NSRange range = NSValue.valueWithRange(range(3, 7)).rangeValue();
        assertEquals(3, range.getLocation());
        assertEquals(7, range.getLength());
    }

    @Test
    public void testPointAndSize() {
        final NSPoint point = NSValue.valueWithPoint(new NSPoint(1.5, -2.5)).pointValue();
        assertEquals(1.5, point.x.doubleValue(), DELTA);
        assertEquals(-2.5, point.y.doubleValue(), DELTA);
        final NSSize size = NSValue.valueWithSize(new NSSize(640, 480)).sizeValue();
        assertEquals(640, size.width.doubleValue(), DELTA);
        assertEquals(480, size.height.doubleValue(), DELTA);
    }

    @Test
    public void testRect() {
        final NSRect rect = NSValue.valueWithRect(new NSRect(new NSPoint(10, 20), new NSSize(30, 40))).rectValue();
        assertEquals(10, rect.origin.x.doubleValue(), DELTA);
        assertEquals(20, rect.origin.y.doubleValue(), DELTA);
        assertEquals(30, rect.size.width.doubleValue(), DELTA);
        assertEquals(40, rect.size.height.doubleValue(), DELTA);
    }

    @Test
    public void testNumber() {
        assertEquals(-42, NSNumber.numberWithInt(-42).intValue());
        assertEquals(Long.MAX_VALUE, NSNumber.numberWithLongLong(Long.MAX_VALUE).longLongValue());
        assertEquals(Math.PI, NSNumber.numberWithDouble(Math.PI).doubleValue(), 0);
        assertTrue(NSNumber.numberWithBool(true).boolValue());
        assertFalse(NSNumber.numberWithBool(false).boolValue());
        assertEquals("42", NSNumber.numberWithInt(42).stringValue());
        assertEquals(NSComparisonResult.NSOrderedAscending,
                NSNumber.numberWithInt(1).compare(NSNumber.numberWithInt(2)).longValue());
    }

    @Test
    public void testDate() {
        final NSDate epoch = NSDate.dateWithTimeIntervalSince1970(0);
        assertEquals(0, epoch.timeIntervalSince1970(), 0);
        final NSDate later = epoch.dateByAddingTimeInterval(86400.5);
        assertEquals(86400.5, later.timeIntervalSince1970(), DELTA);
        assertEquals(0, later.earlierDate(epoch).timeIntervalSince1970(), 0);
        assertEquals(NSComparisonResult.NSOrderedDescending, later.compare(epoch).longValue());
        assertTrue(NSDate.date().timeIntervalSince1970() * 1000 >= System.currentTimeMillis() - 60000);
    }
}
