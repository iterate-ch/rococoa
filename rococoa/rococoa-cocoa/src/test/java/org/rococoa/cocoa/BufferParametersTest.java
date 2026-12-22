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

import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import org.junit.Test;
import org.rococoa.ObjCObject;
import org.rococoa.Rococoa;
import org.rococoa.cocoa.appkit.NSBitmapImageRep;
import org.rococoa.cocoa.foundation.NSArray;
import org.rococoa.cocoa.foundation.NSData;
import org.rococoa.cocoa.foundation.NSDictionary;
import org.rococoa.cocoa.foundation.NSIndexSet;
import org.rococoa.cocoa.foundation.NSInteger;
import org.rococoa.cocoa.foundation.NSNumber;
import org.rococoa.cocoa.foundation.NSString;
import org.rococoa.cocoa.foundation.NSUInteger;
import org.rococoa.test.RococoaTestCase;

import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.rococoa.cocoa.Ranges.range;

/**
 * Buffer and array parameters mapped to {@link Pointer} with memory allocated by the caller for all elements
 */
public class BufferParametersTest extends RococoaTestCase {

    /**
     * @return Native array of object identifiers
     */
    private static Memory ids(final ObjCObject... objects) {
        final Memory memory = new Memory((long) Native.POINTER_SIZE * objects.length);
        for(int i = 0; i < objects.length; i++) {
            memory.setPointer((long) Native.POINTER_SIZE * i, new Pointer(objects[i].id().longValue()));
        }
        return memory;
    }

    private static NSNumber[] numbers(final int count) {
        final NSNumber[] numbers = new NSNumber[count];
        for(int i = 0; i < count; i++) {
            numbers[i] = NSNumber.numberWithInt(i * 10);
        }
        return numbers;
    }

    @Test
    public void testGetCharacters() {
        final Memory buffer = new Memory(5 * Character.BYTES);
        NSString.stringWithString("Hello World").getCharacters_range(buffer, range(6, 5));
        assertEquals("World", new String(buffer.getByteArray(0, 5 * Character.BYTES), StandardCharsets.UTF_16LE));
    }

    @Test
    public void testGetAllCharacters() {
        final Memory buffer = new Memory(5 * Character.BYTES);
        NSString.stringWithString("Hello").getCharacters(buffer);
        assertEquals("Hello", new String(buffer.getByteArray(0, 5 * Character.BYTES), StandardCharsets.UTF_16LE));
    }

    /**
     * One value for every sample of the pixel
     */
    @Test
    public void testPixel() {
        final NSBitmapImageRep image = NSBitmapImageRep.CLASS.alloc()
                .initWithBitmapDataPlanes_pixelsWide_pixelsHigh_bitsPerSample_samplesPerPixel_hasAlpha_isPlanar_colorSpaceName_bytesPerRow_bitsPerPixel(
                        null, new NSInteger(2), new NSInteger(2), new NSInteger(8), new NSInteger(4), true, false,
                        "NSDeviceRGBColorSpace", new NSInteger(0), new NSInteger(0));
        final long[] samples = {10, 20, 30, 255};
        final Memory pixel = new Memory((long) Native.LONG_SIZE * samples.length);
        pixel.write(0, samples, 0, samples.length);
        image.setPixel_atX_y(pixel, new NSInteger(1), new NSInteger(1));
        final Memory result = new Memory(pixel.size());
        image.getPixel_atX_y(result, new NSInteger(1), new NSInteger(1));
        assertArrayEquals(samples, result.getLongArray(0, samples.length));
    }

    @Test
    public void testStringWithCharacters() {
        final byte[] characters = "Grüezi".getBytes(StandardCharsets.UTF_16LE);
        final Memory buffer = new Memory(characters.length);
        buffer.write(0, characters, 0, characters.length);
        assertEquals("Grüezi", NSString.stringWithCharacters_length(buffer, new NSUInteger(6)).toString());
    }

    @Test
    public void testArrayWithObjects() {
        final NSNumber[] numbers = numbers(3);
        final NSArray array = NSArray.arrayWithObjects_count(ids(numbers), new NSUInteger(numbers.length));
        assertEquals(numbers.length, array.count().intValue());
        for(int i = 0; i < numbers.length; i++) {
            assertEquals(i * 10, Rococoa.cast(array.objectAtIndex(new NSUInteger(i)), NSNumber.class).intValue());
        }
    }

    @Test
    public void testGetObjects() {
        final NSNumber[] numbers = numbers(5);
        final NSArray array = NSArray.arrayWithObjects_count(ids(numbers), new NSUInteger(numbers.length));
        final Memory buffer = new Memory((long) Native.POINTER_SIZE * 3);
        array.getObjects_range(buffer, range(1, 3));
        for(int i = 0; i < 3; i++) {
            assertEquals(numbers[i + 1].id().longValue(), Pointer.nativeValue(buffer.getPointer((long) Native.POINTER_SIZE * i)));
        }
    }

    @Test
    public void testDictionaryWithObjectsForKeys() {
        final NSNumber[] objects = numbers(2);
        final NSString[] keys = {NSString.stringWithString("zero"), NSString.stringWithString("ten")};
        final NSDictionary dictionary = NSDictionary.dictionaryWithObjects_forKeys_count(ids(objects), ids(keys), new NSUInteger(2));
        assertEquals(2, dictionary.count().intValue());
        assertEquals(10, Rococoa.cast(dictionary.objectForKey(keys[1].id()), NSNumber.class).intValue());
        final Memory objectsBuffer = new Memory((long) Native.POINTER_SIZE * 2);
        final Memory keysBuffer = new Memory((long) Native.POINTER_SIZE * 2);
        dictionary.getObjects_andKeys_count(objectsBuffer, keysBuffer, new NSUInteger(2));
        for(int i = 0; i < 2; i++) {
            final long key = Pointer.nativeValue(keysBuffer.getPointer((long) Native.POINTER_SIZE * i));
            final long object = Pointer.nativeValue(objectsBuffer.getPointer((long) Native.POINTER_SIZE * i));
            // Order of entries not defined
            assertEquals(key == keys[0].id().longValue() ? objects[0].id().longValue() : objects[1].id().longValue(), object);
        }
    }

    @Test
    public void testGetIndexes() {
        final NSIndexSet indexes = NSIndexSet.indexSetWithIndexesInRange(range(3, 4));
        final Memory buffer = new Memory((long) Native.LONG_SIZE * 4);
        assertEquals(4, indexes.getIndexes_maxCount_inIndexRange(buffer, new NSUInteger(4), null).intValue());
        for(int i = 0; i < 4; i++) {
            assertEquals(3 + i, buffer.getLong((long) Native.LONG_SIZE * i));
        }
    }

    @Test
    public void testDataWithBytes() {
        final byte[] bytes = "Hello".getBytes(StandardCharsets.US_ASCII);
        final Memory memory = new Memory(bytes.length);
        memory.write(0, bytes, 0, bytes.length);
        final NSData data = NSData.dataWithBytes_length(memory, new NSUInteger(bytes.length));
        assertEquals(bytes.length, data.length().intValue());
        final Memory buffer = new Memory(bytes.length);
        data.getBytes_length(buffer, new NSUInteger(bytes.length));
        assertEquals("Hello", new String(buffer.getByteArray(0, bytes.length), StandardCharsets.US_ASCII));
    }
}
