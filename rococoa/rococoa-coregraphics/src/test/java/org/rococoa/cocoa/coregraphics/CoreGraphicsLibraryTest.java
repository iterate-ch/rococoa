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

package org.rococoa.cocoa.coregraphics;

import com.sun.jna.Library;
import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.Structure;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.ptr.LongByReference;
import com.sun.jna.ptr.PointerByReference;
import org.junit.After;
import org.junit.Test;
import org.rococoa.cocoa.CGFloat;
import org.rococoa.cocoa.foundation.NSPoint;
import org.rococoa.cocoa.foundation.NSRect;
import org.rococoa.cocoa.foundation.NSSize;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

/**
 * Calls CoreGraphics with the generated mappings. Draws to memory only and does not require access to the window server.
 */
public class CoreGraphicsLibraryTest {

    /**
     * Keeps callbacks reachable that are called after the function they are passed to returned. The native function is
     * freed by JNA when the callback is garbage collected.
     */
    private static final List<Object> callbacks = new CopyOnWriteArrayList<>();

    @After
    public void clear() {
        callbacks.clear();
    }

    /**
     * Functions not included in the generated mappings
     */
    private interface CoreFoundation extends Library {
        CoreFoundation INSTANCE = Native.load("CoreFoundation", CoreFoundation.class);

        Pointer CFDataCreateMutable(Pointer allocator, long capacity);

        long CFDataGetLength(Pointer data);

        long CFGetTypeID(Pointer cf);

        long CFGetRetainCount(Pointer cf);

        void CFRelease(Pointer cf);
    }

    private static final CoreGraphicsLibrary cg = CoreGraphicsLibrary.INSTANCE;
    private static final CoreFoundation cf = CoreFoundation.INSTANCE;
    private static final double EPSILON = 1e-9;

    private static CGFloat f(final double value) {
        return new CGFloat(value);
    }

    private static NSRect rect(final double x, final double y, final double width, final double height) {
        return new NSRect(new NSPoint(x, y), new NSSize(width, height));
    }

    private static void assertPoint(final double x, final double y, final NSPoint point) {
        assertEquals(x, point.x.doubleValue(), EPSILON);
        assertEquals(y, point.y.doubleValue(), EPSILON);
    }

    private static void assertRect(final double x, final double y, final double width, final double height, final NSRect rect) {
        assertPoint(x, y, rect.origin);
        assertEquals(width, rect.size.width.doubleValue(), EPSILON);
        assertEquals(height, rect.size.height.doubleValue(), EPSILON);
    }

    private static Memory array(final double... values) {
        final Memory memory = new Memory(8L * values.length);
        memory.write(0, values, 0, values.length);
        return memory;
    }

    private static Memory string(final String value) {
        final Memory memory = new Memory(value.length() + 1L);
        memory.setString(0, value);
        return memory;
    }

    /**
     * Bitmap context with 8 bit RGBA pixels in memory
     */
    private static final class Bitmap implements AutoCloseable {
        final int width;
        final Memory pixels;
        final Pointer context;

        Bitmap(final int width, final int height) {
            this.width = width;
            this.pixels = new Memory(4L * width * height);
            this.pixels.clear();
            final Pointer space = cg.CGColorSpaceCreateDeviceRGB();
            this.context = cg.CGBitmapContextCreate(pixels, width, height, 8, 4L * width, space,
                    CGImageAlphaInfo.kCGImageAlphaPremultipliedLast);
            cg.CGColorSpaceRelease(space);
            assertNotNull(context);
        }

        /**
         * @param y Row from top
         */
        int[] pixel(final int x, final int y) {
            final int[] components = new int[4];
            for(int i = 0; i < components.length; i++) {
                components[i] = pixels.getByte(4L * (y * width + x) + i) & 0xFF;
            }
            return components;
        }

        @Override
        public void close() {
            cg.CGContextRelease(context);
        }
    }

    @Test
    public void testGeometry() {
        final NSRect a = rect(0, 0, 10, 20);
        final NSRect b = rect(5, 5, 10, 10);
        assertRect(5, 5, 5, 10, cg.CGRectIntersection(a, b));
        assertRect(0, 0, 15, 20, cg.CGRectUnion(a, b));
        assertRect(1, 2, 8, 16, cg.CGRectInset(a, f(1), f(2)));
        assertEquals(15, cg.CGRectGetMaxX(b).doubleValue(), EPSILON);
        assertTrue(cg.CGRectContainsPoint(a, new NSPoint(9, 19)));
        assertFalse(cg.CGRectContainsPoint(a, new NSPoint(11, 19)));
        assertTrue(cg.CGPointEqualToPoint(new NSPoint(1, 2), new NSPoint(1, 2)));
        assertTrue(cg.CGRectIsNull(cg.CGRectIntersection(a, rect(100, 100, 1, 1))));
        // Results in out parameters
        final NSRect slice = new NSRect();
        final NSRect remainder = new NSRect();
        cg.CGRectDivide(a, slice.getPointer(), remainder.getPointer(), f(3), CGRectEdge.CGRectMinXEdge);
        slice.read();
        remainder.read();
        assertRect(0, 0, 3, 20, slice);
        assertRect(3, 0, 7, 20, remainder);
    }

    @Test
    public void testStructureConstants() {
        assertPoint(0, 0, CoreGraphicsConstants.CGPointZero());
        assertRect(0, 0, 0, 0, CoreGraphicsConstants.CGRectZero());
        assertTrue(cg.CGRectIsNull(CoreGraphicsConstants.CGRectNull()));
        assertTrue(cg.CGRectIsInfinite(CoreGraphicsConstants.CGRectInfinite()));
        final CGAffineTransform identity = CoreGraphicsConstants.CGAffineTransformIdentity();
        assertTrue(cg.CGAffineTransformIsIdentity(identity));
        // Copy of constant can be modified
        identity.tx = f(1);
        assertFalse(cg.CGAffineTransformIsIdentity(identity));
        assertTrue(cg.CGAffineTransformIsIdentity(CoreGraphicsConstants.CGAffineTransformIdentity()));
    }

    @Test
    public void testAffineTransform() {
        final CGAffineTransform rotation = cg.CGAffineTransformMakeRotation(f(Math.PI / 2));
        assertPoint(0, 1, cg.CGPointApplyAffineTransform(new NSPoint(1, 0), rotation));
        final CGAffineTransform translation = cg.CGAffineTransformMakeTranslation(f(10), f(20));
        // Rotates first
        final CGAffineTransform both = cg.CGAffineTransformConcat(rotation, translation);
        assertPoint(10, 21, cg.CGPointApplyAffineTransform(new NSPoint(1, 0), both));
        assertPoint(1, 0, cg.CGPointApplyAffineTransform(new NSPoint(10, 21), cg.CGAffineTransformInvert(both)));
        final CGAffineTransform made = cg.CGAffineTransformMake(f(1), f(2), f(3), f(4), f(5), f(6));
        assertEquals(1, made.a.doubleValue(), 0);
        assertEquals(2, made.b.doubleValue(), 0);
        assertEquals(3, made.c.doubleValue(), 0);
        assertEquals(4, made.d.doubleValue(), 0);
        assertEquals(5, made.tx.doubleValue(), 0);
        assertEquals(6, made.ty.doubleValue(), 0);
        assertTrue(cg.CGAffineTransformEqualToTransform(made, made));
        assertFalse(cg.CGAffineTransformEqualToTransform(made, both));
        assertRect(10, 20, 2, 3, cg.CGRectApplyAffineTransform(rect(0, 0, 2, 3), translation));
        final NSSize scaled = cg.CGSizeApplyAffineTransform(new NSSize(2, 3), cg.CGAffineTransformMakeScale(f(2), f(3)));
        assertEquals(4, scaled.width.doubleValue(), EPSILON);
        assertEquals(9, scaled.height.doubleValue(), EPSILON);
    }

    @Test
    public void testColorSpace() {
        final Pointer space = cg.CGColorSpaceCreateWithName(CoreGraphicsConstants.kCGColorSpaceSRGB());
        assertNotNull(space);
        assertEquals(cg.CGColorSpaceGetTypeID(), cf.CFGetTypeID(space));
        assertEquals(3, cg.CGColorSpaceGetNumberOfComponents(space));
        assertEquals(CGColorSpaceModel.kCGColorSpaceModelRGB, cg.CGColorSpaceGetModel(space));
        final Pointer color = cg.CGColorCreate(space, array(0.25, 0.5, 0.75, 1));
        assertEquals(4, cg.CGColorGetNumberOfComponents(color));
        assertArrayEquals(new double[]{0.25, 0.5, 0.75, 1}, cg.CGColorGetComponents(color).getDoubleArray(0, 4), EPSILON);
        assertEquals(1, cg.CGColorGetAlpha(color).doubleValue(), EPSILON);
        // Owned by the caller
        assertEquals(1, cf.CFGetRetainCount(color));
        cg.CGColorRetain(color);
        assertEquals(2, cf.CFGetRetainCount(color));
        cg.CGColorRelease(color);
        cg.CGColorRelease(color);
        cg.CGColorSpaceRelease(space);
    }

    @Test
    public void testDrawBitmap() {
        try(Bitmap bitmap = new Bitmap(20, 10)) {
            assertEquals(20, cg.CGBitmapContextGetWidth(bitmap.context));
            assertEquals(10, cg.CGBitmapContextGetHeight(bitmap.context));
            assertEquals(bitmap.pixels.share(0), cg.CGBitmapContextGetData(bitmap.context));
            cg.CGContextSetRGBFillColor(bitmap.context, f(1), f(0), f(0), f(1));
            cg.CGContextFillRect(bitmap.context, rect(0, 0, 5, 5));
            cg.CGContextSaveGState(bitmap.context);
            cg.CGContextTranslateCTM(bitmap.context, f(10), f(0));
            assertEquals(10, cg.CGContextGetCTM(bitmap.context).tx.doubleValue(), EPSILON);
            cg.CGContextSetRGBFillColor(bitmap.context, f(0), f(0), f(1), f(1));
            cg.CGContextFillRect(bitmap.context, rect(0, 5, 10, 5));
            cg.CGContextRestoreGState(bitmap.context);
            cg.CGContextFlush(bitmap.context);
            // Origin is in the lower left corner with rows stored from the top
            assertArrayEquals(new int[]{255, 0, 0, 255}, bitmap.pixel(2, 7));
            assertArrayEquals(new int[]{0, 0, 255, 255}, bitmap.pixel(15, 2));
            assertArrayEquals(new int[]{0, 0, 0, 0}, bitmap.pixel(2, 2));
            assertArrayEquals(new int[]{0, 0, 0, 0}, bitmap.pixel(15, 7));

            final Pointer image = cg.CGBitmapContextCreateImage(bitmap.context);
            assertEquals(20, cg.CGImageGetWidth(image));
            assertEquals(10, cg.CGImageGetHeight(image));
            assertEquals(32, cg.CGImageGetBitsPerPixel(image));
            assertEquals(CGImageAlphaInfo.kCGImageAlphaPremultipliedLast, cg.CGImageGetAlphaInfo(image));
            try(Bitmap copy = new Bitmap(20, 10)) {
                cg.CGContextDrawImage(copy.context, rect(0, 0, 20, 10), image);
                cg.CGContextFlush(copy.context);
                assertArrayEquals(new int[]{255, 0, 0, 255}, copy.pixel(2, 7));
                assertArrayEquals(new int[]{0, 0, 255, 255}, copy.pixel(15, 2));
            }
            cg.CGImageRelease(image);
        }
    }

    @Test
    public void testPathApplier() {
        final Pointer path = cg.CGPathCreateMutable();
        final CGAffineTransform transform = cg.CGAffineTransformMakeTranslation(f(100), f(0));
        transform.write();
        cg.CGPathMoveToPoint(path, transform.getPointer(), f(1), f(2));
        cg.CGPathAddLineToPoint(path, null, f(3), f(4));
        cg.CGPathCloseSubpath(path);
        assertPoint(101, 2, cg.CGPathGetCurrentPoint(path));
        assertRect(3, 2, 98, 2, cg.CGPathGetBoundingBox(path));
        final List<Integer> types = new ArrayList<>();
        final List<Double> coordinates = new ArrayList<>();
        final CGPathApplierFunction applier = new CGPathApplierFunction() {
            @Override
            public void callback(final Pointer info, final Pointer element) {
                final CGPathElement e = Structure.newInstance(CGPathElement.class, element);
                e.read();
                types.add(e.type);
                if(e.type != CGPathElementType.kCGPathElementCloseSubpath) {
                    coordinates.add(e.points.getDouble(0));
                    coordinates.add(e.points.getDouble(8));
                }
            }
        };
        cg.CGPathApply(path, null, applier);
        assertEquals(Arrays.asList(CGPathElementType.kCGPathElementMoveToPoint,
                CGPathElementType.kCGPathElementAddLineToPoint, CGPathElementType.kCGPathElementCloseSubpath), types);
        assertEquals(Arrays.asList(101d, 2d, 3d, 4d), coordinates);
        cg.CGPathRelease(path);
    }

    /**
     * Callbacks passed in structure
     */
    @Test
    public void testShadingFunctionCallbacks() {
        final AtomicInteger evaluated = new AtomicInteger();
        final AtomicInteger released = new AtomicInteger();
        final CGFunctionCallbacks functions = new CGFunctionCallbacks();
        functions.evaluate = new CGFunctionEvaluateCallback() {
            @Override
            public void callback(final Pointer info, final Pointer in, final Pointer out) {
                evaluated.incrementAndGet();
                // Green
                out.write(0, new double[]{0, 1, 0, 1}, 0, 4);
            }
        };
        functions.releaseInfo = new CGFunctionReleaseInfoCallback() {
            @Override
            public void callback(final Pointer info) {
                released.incrementAndGet();
            }
        };
        functions.write();
        callbacks.add(functions);
        final Pointer function = cg.CGFunctionCreate(null, 1, array(0, 1), 4, array(0, 1, 0, 1, 0, 1, 0, 1), functions.getPointer());
        final Pointer space = cg.CGColorSpaceCreateDeviceRGB();
        final Pointer shading = cg.CGShadingCreateAxial(space, new NSPoint(0, 0), new NSPoint(10, 0), function, true, true);
        assertNotNull(shading);
        try(Bitmap bitmap = new Bitmap(10, 10)) {
            cg.CGContextDrawShading(bitmap.context, shading);
            cg.CGContextFlush(bitmap.context);
            assertArrayEquals(new int[]{0, 255, 0, 255}, bitmap.pixel(5, 5));
        }
        assertTrue(evaluated.get() > 0);
        cg.CGShadingRelease(shading);
        cg.CGColorSpaceRelease(space);
        assertEquals(1, cf.CFGetRetainCount(function));
        cg.CGFunctionRelease(function);
        assertEquals(1, released.get());
    }

    @Test
    public void testDataProviderReleaseCallback() {
        final Memory data = new Memory(16);
        final List<Long> released = new ArrayList<>();
        final CGDataProviderReleaseDataCallback callback = new CGDataProviderReleaseDataCallback() {
            @Override
            public void callback(final Pointer info, final Pointer data, final long size) {
                released.add(size);
            }
        };
        callbacks.add(callback);
        final Pointer provider = cg.CGDataProviderCreateWithData(null, data, 16, callback);
        assertEquals(cg.CGDataProviderGetTypeID(), cf.CFGetTypeID(provider));
        cg.CGDataProviderRelease(provider);
        assertEquals(Arrays.asList(16L), released);
    }

    @Test
    public void testPDFDocument() {
        final Pointer data = cf.CFDataCreateMutable(null, 0);
        final Pointer consumer = cg.CGDataConsumerCreateWithCFData(data);
        final NSRect box = rect(0, 0, 200, 100);
        box.write();
        final Pointer context = cg.CGPDFContextCreate(consumer, box.getPointer(), null);
        for(int i = 0; i < 2; i++) {
            cg.CGPDFContextBeginPage(context, null);
            cg.CGContextFillRect(context, rect(10, 10, 20, 20));
            cg.CGPDFContextEndPage(context);
        }
        cg.CGPDFContextClose(context);
        cg.CGContextRelease(context);
        cg.CGDataConsumerRelease(consumer);
        assertTrue(cf.CFDataGetLength(data) > 0);

        final Pointer provider = cg.CGDataProviderCreateWithCFData(data);
        final Pointer document = cg.CGPDFDocumentCreateWithProvider(provider);
        assertNotNull(document);
        assertEquals(2, cg.CGPDFDocumentGetNumberOfPages(document));
        final IntByReference major = new IntByReference();
        final IntByReference minor = new IntByReference();
        cg.CGPDFDocumentGetVersion(document, major, minor);
        assertEquals(1, major.getValue());
        final Pointer page = cg.CGPDFDocumentGetPage(document, 1);
        assertRect(0, 0, 200, 100, cg.CGPDFPageGetBoxRect(page, CGPDFBox.kCGPDFMediaBox));
        // Values returned by reference
        final PointerByReference pages = new PointerByReference();
        assertTrue(cg.CGPDFDictionaryGetDictionary(cg.CGPDFDocumentGetCatalog(document), string("Pages"), pages));
        final LongByReference count = new LongByReference();
        assertTrue(cg.CGPDFDictionaryGetInteger(pages.getValue(), string("Count"), count));
        assertEquals(2, count.getValue());
        assertFalse(cg.CGPDFDictionaryGetInteger(pages.getValue(), string("Missing"), count));
        cg.CGPDFDocumentRelease(document);
        cg.CGDataProviderRelease(provider);
        cf.CFRelease(data);
    }

    /**
     * Buffer of multiple elements not mapped to a type for a single element
     */
    @Test
    public void testEventUnicodeString() {
        final String text = "Rococoa";
        final Pointer event = cg.CGEventCreateKeyboardEvent(null, (short) 0, true);
        assertNotNull(event);
        final Memory characters = new Memory(2L * text.length());
        for(int i = 0; i < text.length(); i++) {
            // Characters are written as wchar_t with four bytes by JNA
            characters.setShort(2L * i, (short) text.charAt(i));
        }
        cg.CGEventKeyboardSetUnicodeString(event, text.length(), characters);
        final Memory buffer = new Memory(2L * 32);
        final LongByReference length = new LongByReference();
        cg.CGEventKeyboardGetUnicodeString(event, 32, length, buffer);
        assertEquals(text.length(), length.getValue());
        final StringBuilder result = new StringBuilder();
        for(short c : buffer.getShortArray(0, text.length())) {
            result.append((char) c);
        }
        assertEquals(text, result.toString());
        assertEquals(CGEventType.kCGEventKeyDown, cg.CGEventGetType(event));
        cf.CFRelease(event);
    }

    @Test
    public void testBufferParametersNotMappedByReference() throws Exception {
        assertArrayEquals(new Class<?>[]{int.class, int.class, Pointer.class, Pointer.class, Pointer.class, IntByReference.class},
                CoreGraphicsLibrary.class.getMethod("CGGetDisplayTransferByTable", int.class, int.class, Pointer.class,
                        Pointer.class, Pointer.class, IntByReference.class).getParameterTypes());
        assertNotNull(CoreGraphicsLibrary.class.getMethod("CGGetActiveDisplayList", int.class, Pointer.class, IntByReference.class));
    }
}
