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

package org.rococoa.ffm;

import com.sun.jna.NativeLibrary;
import com.sun.jna.Pointer;
import com.sun.jna.Structure;
import org.rococoa.Foundation;
import org.rococoa.ID;
import org.rococoa.internal.CallbackThreads;
import org.rococoa.internal.OCInvocationCallbacks;
import org.rococoa.spi.CallbackTypes;
import org.rococoa.spi.ProxyMethods;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;

import static java.lang.foreign.ValueLayout.*;

/**
 * Implements the methods of Java objects with upcall stubs on a subclass of <code>ProxyForJava</code> created at
 * runtime for each Java class. Messages are dispatched by the Objective-C runtime directly to the Java method without
 * <code>forwardInvocation:</code>, <code>NSInvocation</code> and JNA callbacks. Methods with types not supported,
 * such as structures passed by reference, are still forwarded.
 */
public final class FfmProxyMethods implements ProxyMethods {
    private static final Logger logging = Logger.getLogger("org.rococoa.callback");

    private static final Linker LINKER = Linker.nativeLinker();
    private static final NativeLibrary OBJC = NativeLibrary.getInstance("objc");

    private static final MethodHandle OBJC_ALLOCATE_CLASS_PAIR = downcall("objc_allocateClassPair",
            FunctionDescriptor.of(JAVA_LONG, JAVA_LONG, ADDRESS, JAVA_LONG));
    private static final MethodHandle OBJC_REGISTER_CLASS_PAIR = downcall("objc_registerClassPair",
            FunctionDescriptor.ofVoid(JAVA_LONG));
    private static final MethodHandle CLASS_ADD_METHOD = downcall("class_addMethod",
            FunctionDescriptor.of(JAVA_BYTE, JAVA_LONG, JAVA_LONG, ADDRESS, ADDRESS));
    private static final MethodHandle CLASS_GET_INSTANCE_METHOD = downcall("class_getInstanceMethod",
            FunctionDescriptor.of(JAVA_LONG, JAVA_LONG, JAVA_LONG));
    private static final MethodHandle OBJECT_SET_CLASS = downcall("object_setClass",
            FunctionDescriptor.of(JAVA_LONG, JAVA_LONG, JAVA_LONG));
    private static final MethodHandle SEL_GET_NAME = downcall("sel_getName",
            FunctionDescriptor.of(ADDRESS, JAVA_LONG));
    private static final MethodHandle OBJC_MSG_SEND_SUPER = downcall("objc_msgSendSuper",
            FunctionDescriptor.ofVoid(ADDRESS, JAVA_LONG));

    private static final MethodHandle INVOKE;
    private static final MethodHandle RESPONDS_TO_SELECTOR;
    private static final MethodHandle DEALLOC;

    static {
        final MethodHandles.Lookup lookup = MethodHandles.lookup();
        try {
            INVOKE = lookup.findVirtual(ProxyMethod.class, "invoke",
                    MethodType.methodType(Object.class, long.class, Object[].class));
            RESPONDS_TO_SELECTOR = lookup.findVirtual(ProxyClass.class, "respondsToSelector",
                    MethodType.methodType(byte.class, long.class, long.class, long.class));
            DEALLOC = lookup.findVirtual(ProxyClass.class, "dealloc",
                    MethodType.methodType(void.class, long.class, long.class));
        }
        catch (NoSuchMethodException | IllegalAccessException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    /**
     * Callbacks by address of proxy. Weak references such that the lifetime of the Java object is controlled by the
     * holder of the proxy as for messages forwarded with JNA callbacks. Removed when the proxy is deallocated.
     */
    private static final ConcurrentHashMap<Long, WeakReference<OCInvocationCallbacks>> instances = new ConcurrentHashMap<>();

    private static final AtomicInteger counter = new AtomicInteger();

    /**
     * Objective-C subclass for Java class. Failure creating the class is not cached and thrown for every proxy of the
     * Java class instead of silently falling back to forwarding all messages. Methods with types not supported are
     * still forwarded without failing the class.
     */
    private static final ClassValue<ProxyClass> classes = new ClassValue<>() {
        @Override
        protected ProxyClass computeValue(final Class<?> type) {
            try {
                return define(type);
            }
            catch (RuntimeException | Error e) {
                throw e;
            }
            catch (Throwable e) {
                throw new IllegalStateException(String.format("Failure creating Objective-C class for %s", type), e);
            }
        }
    };

    /**
     * @throws RuntimeException Failure creating Objective-C class for Java object or setting it on proxy
     */
    @Override
    public void bind(final ID proxy, final OCInvocationCallbacks callbacks) {
        final ProxyClass proxyClass = classes.get(callbacks.getJavaObject().getClass());
        instances.put(proxy.longValue(), new WeakReference<>(callbacks));
        try {
            final long ignored = (long) OBJECT_SET_CLASS.invokeExact(proxy.longValue(), proxyClass.objcClass);
        }
        catch (Throwable e) {
            instances.remove(proxy.longValue());
            throw new IllegalStateException(e);
        }
    }

    /**
     * @return Objective-C class name of proxies for Java class
     */
    static String className(final ID proxy) {
        try {
            final MethodHandle getClassName = downcall("object_getClassName", FunctionDescriptor.of(ADDRESS, JAVA_LONG));
            return ((MemorySegment) getClassName.invokeExact(proxy.longValue())).reinterpret(Long.MAX_VALUE).getString(0);
        }
        catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * @return Number of proxies with methods implemented by this backend not yet deallocated
     */
    static int instances() {
        return instances.size();
    }

    private static ProxyClass define(final Class<?> type) throws Throwable {
        final long superclass = Foundation.getClass("ProxyForJava").longValue();
        final String prefix = "RococoaProxy_" + type.getSimpleName().replaceAll("[^A-Za-z0-9_]", "_") + "_";
        long objcClass = 0;
        while (objcClass == 0) {
            objcClass = (long) OBJC_ALLOCATE_CLASS_PAIR.invokeExact(superclass,
                    Arena.global().allocateFrom(prefix + counter.incrementAndGet()), 0L);
        }
        final ProxyClass proxyClass = new ProxyClass(type, superclass, objcClass);
        int count = 0;
        for (Method method : type.getMethods()) {
            if (method.getDeclaringClass() == Object.class) {
                continue;
            }
            if (!method.equals(OCInvocationCallbacks.methodForSelector(type, ProxyMethod.selector(method)))) {
                // Not called for selector such as other overloads or types not mappable
                continue;
            }
            final ProxyMethod target = ProxyMethod.create(method);
            if (target == null) {
                // Types not supported
                continue;
            }
            final long selector = Foundation.selector(target.selector).longValue();
            if ((long) CLASS_GET_INSTANCE_METHOD.invokeExact(superclass, selector) != 0) {
                // Implemented by ProxyForJava or NSObject and therefore never forwarded
                continue;
            }
            final MethodHandle handle = MethodHandles.dropArguments(
                    INVOKE.bindTo(target).asCollector(Object[].class, target.types.length), 1, long.class);
            addMethod(objcClass, selector, handle, target.descriptor, OCInvocationCallbacks.ocMethodSignatureAsString(method));
            count++;
        }
        addMethod(objcClass, Foundation.selector("respondsToSelector:").longValue(), RESPONDS_TO_SELECTOR.bindTo(proxyClass),
                FunctionDescriptor.of(JAVA_BYTE, JAVA_LONG, JAVA_LONG, JAVA_LONG), "c@::");
        addMethod(objcClass, Foundation.selector("dealloc").longValue(), DEALLOC.bindTo(proxyClass),
                FunctionDescriptor.ofVoid(JAVA_LONG, JAVA_LONG), "v@:");
        OBJC_REGISTER_CLASS_PAIR.invokeExact(objcClass);
        if (logging.isLoggable(Level.FINE)) {
            logging.fine(String.format("Implemented %d methods of %s on Objective-C proxy", count, type));
        }
        return proxyClass;
    }

    private static void addMethod(final long objcClass, final long selector, final MethodHandle target,
                                  final FunctionDescriptor descriptor, final String types) throws Throwable {
        // Never freed as the class cannot be disposed while instances may exist
        final MemorySegment stub = LINKER.upcallStub(target.asType(descriptor.toMethodType()), descriptor, Arena.global());
        final byte ignored = (byte) CLASS_ADD_METHOD.invokeExact(objcClass, selector, stub, Arena.global().allocateFrom(types));
    }

    private static MethodHandle downcall(final String name, final FunctionDescriptor descriptor) {
        return LINKER.downcallHandle(MemorySegment.ofAddress(Pointer.nativeValue(OBJC.getFunction(name))), descriptor);
    }

    private static OCInvocationCallbacks callbacks(final long self) {
        final WeakReference<OCInvocationCallbacks> reference = instances.get(self);
        return reference == null ? null : reference.get();
    }

    /**
     * Objective-C class for proxies of a Java class
     */
    private static final class ProxyClass {
        private final Class<?> type;
        private final long superclass;
        private final long objcClass;
        /**
         * Result of <code>respondsToSelector:</code> by selector
         */
        private final ConcurrentHashMap<Long, Boolean> responds = new ConcurrentHashMap<>();

        ProxyClass(final Class<?> type, final long superclass, final long objcClass) {
            this.type = type;
            this.superclass = superclass;
            this.objcClass = objcClass;
        }

        /**
         * Same result as <code>-[ProxyForJava respondsToSelector:]</code> without calling back to Java for the
         * method signature
         */
        byte respondsToSelector(final long self, final long cmd, final long selector) {
            try {
                return responds.computeIfAbsent(selector, s -> {
                    final String name = selectorName(s);
                    return "hash".equals(name) || "isEqual:".equals(name)
                            || OCInvocationCallbacks.methodForSelector(type, name) != null;
                }) ? (byte) 1 : (byte) 0;
            }
            catch (Throwable e) {
                logging.log(Level.SEVERE, "Exception responding to selector", e);
                return 0;
            }
        }

        void dealloc(final long self, final long cmd) {
            instances.remove(self);
            try (Arena arena = Arena.ofConfined()) {
                // struct objc_super
                final MemorySegment receiver = arena.allocate(JAVA_LONG, 2);
                receiver.setAtIndex(JAVA_LONG, 0, self);
                receiver.setAtIndex(JAVA_LONG, 1, superclass);
                OBJC_MSG_SEND_SUPER.invokeExact(receiver, cmd);
            }
            catch (Throwable e) {
                logging.log(Level.SEVERE, "Exception deallocating proxy", e);
            }
        }

        private static String selectorName(final long selector) {
            try {
                return ((MemorySegment) SEL_GET_NAME.invokeExact(selector)).reinterpret(Long.MAX_VALUE).getString(0);
            }
            catch (Throwable e) {
                throw new IllegalStateException(e);
            }
        }
    }

    /**
     * Converts arguments and result of a Java method called from Objective-C
     */
    private static final class ProxyMethod {
        private final Method method;
        private final String selector;
        private final Class<?>[] types;
        /**
         * Kinds of argument types with {@link CallbackTypes#UNSUPPORTED} for structures
         */
        private final char[] kinds;
        private final Class<?> returnType;
        private final char returnKind;
        private final FunctionDescriptor descriptor;
        /**
         * Zero returned on failure for structure return types
         */
        private final MemorySegment zero;

        private ProxyMethod(final Method method, final String selector, final char[] kinds, final char returnKind,
                            final FunctionDescriptor descriptor, final MemorySegment zero) {
            this.method = method;
            this.selector = selector;
            this.types = method.getParameterTypes();
            this.kinds = kinds;
            this.returnType = method.getReturnType();
            this.returnKind = returnKind;
            this.descriptor = descriptor;
            this.zero = zero;
        }

        /**
         * @return Null if a parameter or the return type is not supported
         */
        static ProxyMethod create(final Method method) {
            final Class<?>[] types = method.getParameterTypes();
            final char[] kinds = new char[types.length];
            final MemoryLayout[] layouts = new MemoryLayout[types.length + 2];
            // Receiver and selector
            layouts[0] = JAVA_LONG;
            layouts[1] = JAVA_LONG;
            for (int i = 0; i < types.length; i++) {
                kinds[i] = CallbackTypes.kind(types[i], false);
                layouts[i + 2] = layout(types[i], kinds[i]);
                if (layouts[i + 2] == null) {
                    return null;
                }
            }
            final Class<?> returnType = method.getReturnType();
            final char returnKind = CallbackTypes.kind(returnType, true);
            final FunctionDescriptor descriptor;
            MemorySegment zero = null;
            if (returnKind == 'V') {
                // Clear result register as callers may read a result as with forwarding which returns zero
                descriptor = FunctionDescriptor.of(JAVA_LONG, layouts);
            }
            else {
                final MemoryLayout layout = layout(returnType, returnKind);
                if (layout == null) {
                    return null;
                }
                descriptor = FunctionDescriptor.of(layout, layouts);
                if (returnKind == CallbackTypes.UNSUPPORTED) {
                    zero = Arena.global().allocate(layout);
                }
            }
            return new ProxyMethod(method, selector(method), kinds, returnKind, descriptor, zero);
        }

        /**
         * @return Selector name for method
         */
        static String selector(final Method method) {
            final String name = method.getName().replace('_', ':');
            return method.getParameterCount() == 0 ? name : name + ":";
        }

        /**
         * @return Layout of kind or structure passed by value. Null if not supported.
         */
        private static MemoryLayout layout(final Class<?> type, final char kind) {
            if (kind != CallbackTypes.UNSUPPORTED) {
                return FfmMessageSender.layout(kind);
            }
            if (Structure.ByValue.class.isAssignableFrom(type)) {
                return StructureLayouts.layout(type.asSubclass(Structure.class));
            }
            return null;
        }

        /**
         * Called from the upcall stub. Must not throw.
         *
         * @param self Proxy receiving message
         * @param args Native arguments following receiver and selector
         * @return Native result
         */
        Object invoke(final long self, final Object[] args) {
            final OCInvocationCallbacks callbacks = callbacks(self);
            if (callbacks == null) {
                logging.severe(String.format("No Java object for proxy %s receiving %s", ID.fromLong(self), selector));
                return zero();
            }
            try {
                CallbackThreads.enter();
                try {
                    if (logging.isLoggable(Level.FINEST)) {
                        logging.finest(String.format("callback invoking %s on %s", selector, callbacks.getJavaObject()));
                    }
                    final Object[] arguments = new Object[args.length];
                    for (int i = 0; i < args.length; i++) {
                        arguments[i] = kinds[i] == CallbackTypes.UNSUPPORTED
                                ? toStructure(types[i].asSubclass(Structure.class), (MemorySegment) args[i])
                                : CallbackTypes.toJava(types[i], args[i]);
                    }
                    final Object result = callbacks.invoke(selector, method, arguments);
                    if (returnKind == 'V') {
                        return 0L;
                    }
                    return returnKind == CallbackTypes.UNSUPPORTED
                            ? fromStructure((Structure) result)
                            : CallbackTypes.toNative(returnType, returnKind, result);
                }
                finally {
                    CallbackThreads.exit();
                }
            }
            catch (Throwable e) {
                try {
                    callbacks.uncaughtException(e);
                }
                catch (Throwable ignored) {
                    // Must not propagate to native code
                }
                return zero();
            }
        }

        private Object zero() {
            if (returnKind == 'V') {
                return 0L;
            }
            return returnKind == CallbackTypes.UNSUPPORTED ? zero : CallbackTypes.zero(returnKind);
        }

        private static Structure toStructure(final Class<? extends Structure> type, final MemorySegment value) {
            final Structure structure = StructureLayouts.newInstance(type);
            MemorySegment.copy(value, 0, segment(structure), 0, structure.size());
            structure.read();
            return structure;
        }

        private MemorySegment fromStructure(final Structure result) {
            if (result == null) {
                return zero;
            }
            result.write();
            // Copied to the return value by the upcall stub after this method returns when result may already be
            // collected and its memory freed. Memory of the copy is kept by the segment returned.
            final MemorySegment copy = Arena.ofAuto().allocate(descriptor.returnLayout().orElseThrow());
            MemorySegment.copy(segment(result), 0, copy, 0, copy.byteSize());
            return copy;
        }

        private static MemorySegment segment(final Structure structure) {
            return MemorySegment.ofAddress(Pointer.nativeValue(structure.getPointer())).reinterpret(structure.size());
        }
    }
}
