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

import com.sun.jna.ptr.ByteByReference;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.rococoa.ObjCObjectByReference;
import org.rococoa.Rococoa;
import org.rococoa.cocoa.foundation.FoundationConstants;
import org.rococoa.cocoa.foundation.NSArray;
import org.rococoa.cocoa.foundation.NSDictionary;
import org.rococoa.cocoa.foundation.NSError;
import org.rococoa.cocoa.foundation.NSFileManager;
import org.rococoa.cocoa.foundation.NSNumber;
import org.rococoa.cocoa.foundation.NSString;
import org.rococoa.cocoa.foundation.NSURL;
import org.rococoa.test.RococoaTestCase;

import java.io.File;
import java.nio.file.Files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Generated mappings of <code>NSFileManager</code>, <code>NSURL</code> and <code>NSError</code> returned by reference
 */
public class NSFileManagerTest extends RococoaTestCase {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void testFileExists() throws Exception {
        final File file = folder.newFile("file.txt");
        final NSFileManager manager = NSFileManager.defaultManager();
        assertTrue(manager.fileExistsAtPath(file.getAbsolutePath()));
        assertFalse(manager.fileExistsAtPath(new File(folder.getRoot(), "missing").getAbsolutePath()));
        final ByteByReference directory = new ByteByReference();
        assertTrue(manager.fileExistsAtPath_isDirectory(folder.getRoot().getAbsolutePath(), directory));
        assertEquals(1, directory.getValue());
        assertTrue(manager.fileExistsAtPath_isDirectory(file.getAbsolutePath(), directory));
        assertEquals(0, directory.getValue());
    }

    @Test
    public void testAttributes() throws Exception {
        final File file = folder.newFile("file.txt");
        Files.write(file.toPath(), new byte[123]);
        final ObjCObjectByReference error = new ObjCObjectByReference();
        final NSDictionary attributes = NSFileManager.defaultManager().attributesOfItemAtPath_error(file.getAbsolutePath(), error);
        assertNotNull(attributes);
        assertNull(error.getValueAs(NSError.class));
        final NSNumber size = Rococoa.cast(attributes.objectForKey(FoundationConstants.NSFileSize().id()), NSNumber.class);
        assertEquals(123, size.longLongValue());
    }

    @Test
    public void testErrorByReference() {
        final ObjCObjectByReference error = new ObjCObjectByReference();
        final String missing = new File(folder.getRoot(), "missing").getAbsolutePath();
        assertNull(NSFileManager.defaultManager().attributesOfItemAtPath_error(missing, error));
        final NSError value = error.getValueAs(NSError.class);
        assertNotNull(value);
        assertEquals(FoundationConstants.NSCocoaErrorDomain().toString(), value.domain());
        assertEquals(FoundationConstants.NSFileReadNoSuchFileError, value.code().longValue());
        assertNotNull(value.localizedDescription());
    }

    @Test
    public void testCreateListAndRemoveDirectory() throws Exception {
        final NSFileManager manager = NSFileManager.defaultManager();
        final String directory = new File(folder.getRoot(), "a/b").getAbsolutePath();
        final ObjCObjectByReference error = new ObjCObjectByReference();
        assertTrue(manager.createDirectoryAtPath_withIntermediateDirectories_attributes_error(directory, true, null, error));
        folder.newFile("a/b/file.txt");
        final NSArray contents = manager.contentsOfDirectoryAtPath_error(directory, error);
        assertEquals(1, contents.count().intValue());
        assertEquals("file.txt", contents.componentsJoinedByString(","));
        assertTrue(manager.removeItemAtPath_error(new File(folder.getRoot(), "a").getAbsolutePath(), error));
        assertFalse(manager.fileExistsAtPath(directory));
    }

    @Test
    public void testURL() throws Exception {
        final File file = folder.newFile("file.txt");
        final NSURL url = NSURL.fileURLWithPath(file.getAbsolutePath());
        assertTrue(url.isFileURL());
        assertEquals("file", url.scheme());
        assertEquals("file.txt", url.lastPathComponent());
        assertEquals(file.getCanonicalPath(), new File(url.path()).getCanonicalPath());
        assertEquals("child", url.URLByAppendingPathComponent("child").lastPathComponent());
        final ObjCObjectByReference error = new ObjCObjectByReference();
        assertTrue(url.checkResourceIsReachableAndReturnError(error));
        assertFalse(NSURL.fileURLWithPath(new File(folder.getRoot(), "missing").getAbsolutePath())
                .checkResourceIsReachableAndReturnError(error));
        assertNotNull(error.getValueAs(NSError.class));
        final NSURL remote = NSURL.URLWithString("https://example.com/path?query");
        assertEquals("https", remote.scheme());
        assertEquals("example.com", remote.host());
        assertEquals("https://example.com/path?query", remote.absoluteString());
        assertNotNull(NSFileManager.defaultManager().temporaryDirectory().path());
        assertEquals("file.txt", NSString.stringWithString(file.getAbsolutePath()).lastPathComponent());
    }
}
