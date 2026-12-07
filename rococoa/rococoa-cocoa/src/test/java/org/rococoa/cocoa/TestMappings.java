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

import org.rococoa.Rococoa;
import org.rococoa.cocoa.foundation.NSArray;
import org.rococoa.cocoa.foundation.NSData;
import org.rococoa.cocoa.foundation.NSDictionary;
import org.rococoa.cocoa.foundation.NSObject;
import org.rococoa.cocoa.foundation.NSUInteger;

/**
 * Additions to the generated mappings declared by extending generated types as done by consumers. Covers variadic
 * methods not generated and overloads with Java types converted by Rococoa.
 */
public final class TestMappings {

    private TestMappings() {
    }

    public interface NSArrayClass extends NSArray._Class {
        /**
         * <code>+ (instancetype)arrayWithObjects:(id)firstObj, ...</code>
         */
        NSArray arrayWithObjects(NSObject... objects);
    }

    public interface NSDictionaryClass extends NSDictionary._Class {
        /**
         * <code>+ (instancetype)dictionaryWithObjectsAndKeys:(id)firstObject, ...</code>
         */
        NSDictionary dictionaryWithObjectsAndKeys(NSObject... objects);
    }

    public interface NSDataClass extends NSData._Class {
        /**
         * <code>+ (instancetype)dataWithBytes:(const void *)bytes length:(NSUInteger)length</code>
         */
        NSData dataWithBytes_length(byte[] bytes, NSUInteger length);
    }

    public static abstract class NSDataWithBytes extends NSData {
        /**
         * <code>- (void)getBytes:(void *)buffer length:(NSUInteger)length</code>
         */
        public abstract void getBytes_length(byte[] buffer, NSUInteger length);
    }

    public static abstract class NSDictionaryWithObjectKeys extends NSDictionary {
        /**
         * <code>- (ObjectType)objectForKey:(KeyType)aKey</code>
         */
        public abstract NSObject objectForKey(NSObject aKey);
    }

    public static NSArrayClass nsArrayClass() {
        return Rococoa.createClass("NSArray", NSArrayClass.class);
    }

    public static NSDictionaryClass nsDictionaryClass() {
        return Rococoa.createClass("NSDictionary", NSDictionaryClass.class);
    }

    public static NSDataClass nsDataClass() {
        return Rococoa.createClass("NSData", NSDataClass.class);
    }
}
