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

package org.rococoa.direct;

import com.sun.jna.Native;
import net.bytebuddy.ByteBuddy;
import net.bytebuddy.description.modifier.MethodManifestation;
import net.bytebuddy.description.modifier.Ownership;
import net.bytebuddy.description.modifier.Visibility;
import net.bytebuddy.dynamic.loading.ClassLoadingStrategy;
import org.rococoa.RococoaException;
import org.rococoa.spi.Signatures;
import org.rococoa.spi.TypedMessageSender;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Generates one class per signature declaring <code>public static native objc_msgSend(...)</code> with primitive
 * types and binds it with JNA direct mapping ({@link Native#register(Class, com.sun.jna.NativeLibrary)}).
 */
public class DirectMappingMessageSender extends TypedMessageSender {

    private static final String FUNCTION = "objc_msgSend";

    /**
     * Generated stub classes are defined once per JVM and shared between instances
     */
    private static final ConcurrentHashMap<String, MethodHandle> STUBS = new ConcurrentHashMap<>();

    @Override
    protected MethodHandle bind(final String key) {
        return STUBS.computeIfAbsent(key, this::generate);
    }

    private MethodHandle generate(final String key) {
        final MethodType type = Signatures.methodType(key);
        final MethodHandles.Lookup lookup = MethodHandles.lookup();
        final Class<?> stub = new ByteBuddy()
                .subclass(Object.class)
                .name(DirectMappingMessageSender.class.getPackage().getName() + ".DirectMsgSend$" + key)
                .defineMethod(FUNCTION, type.returnType(), Visibility.PUBLIC, Ownership.STATIC, MethodManifestation.NATIVE)
                .withParameters(type.parameterList())
                .withoutCode()
                .make()
                .load(DirectMappingMessageSender.class.getClassLoader(), ClassLoadingStrategy.UsingLookup.of(lookup))
                .getLoaded();
        Native.register(stub, library);
        try {
            return lookup.findStatic(stub, FUNCTION, type);
        } catch (NoSuchMethodException | IllegalAccessException e) {
            throw new RococoaException(e);
        }
    }
}
