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

package org.rococoa;

import com.sun.jna.Callback;
import com.sun.jna.CallbackReference;
import com.sun.jna.Function;
import com.sun.jna.Library;
import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.NativeLibrary;
import com.sun.jna.NativeLong;
import com.sun.jna.Pointer;
import com.sun.jna.Structure;
import org.rococoa.internal.AutoreleaseBatcher;
import org.rococoa.internal.CallbackThreads;
import org.rococoa.internal.RococoaTypeMapper;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Objective-C block using the stable
 * <a href="https://clang.llvm.org/docs/Block-ABI-Apple.html">Block ABI</a>.
 * <p>
 * Use {@link #create(Callback)} to implement a block in Java to pass as an argument to an Objective-C method such as
 * a completion handler. The single method of the callback receives the pointer to the block literal as its first
 * parameter followed by the parameters of the block. As an example, a block of type
 * <code>void (^)(id obj, NSUInteger idx, BOOL *stop)</code> is implemented with
 * <pre>
 * interface EnumerationBlock extends Callback {
 *     void callback(Pointer block, ID obj, NSUInteger idx, Pointer stop);
 * }
 * try (ObjCBlock block = ObjCBlock.create((EnumerationBlock) (literal, obj, idx, stop) -&gt; { ... })) {
 *     array.enumerateObjectsUsingBlock(block.id());
 * }
 * </pre>
 * Parameters and return values of the callback are not converted with the type mapping used for Objective-C method
 * calls. Declare them with native types only: {@link ID} or {@link Pointer} for objects, <code>byte</code> for
 * <code>BOOL</code>, subclasses of {@link NativeLong} for <code>NSInteger</code> and <code>NSUInteger</code> and
 * structures by value. Using <code>boolean</code>, {@link String} or {@link ObjCObject} is not supported.
 * Objects returned from the callback must not be owned by the caller (return autoreleased objects).
 * <p>
 * The block is allocated as a stack block. Objective-C copies it to the heap when it retains it beyond the duration
 * of the method call, which is tracked with copy and dispose helpers. The block and the Java callback are therefore
 * kept alive until both {@link #close()} has been called and all copies made by Objective-C have been released.
 * <b>A block that is never closed is never reclaimed.</b>
 * <p>
 * Use {@link #wrap(ID)} to invoke a block passed from Objective-C such as a completion handler parameter of a
 * delegate method implemented in Java. The block is copied to allow invoking it after the delegate method has
 * returned and released on {@link #close()}, or when garbage collected if not closed. Closing while the block is
 * being invoked on another thread defers the release until the invocation has returned.
 */
public final class ObjCBlock implements AutoCloseable {
    private static final Logger logger = Logger.getLogger("org.rococoa.block");

    private static final NativeLibrary system = NativeLibrary.getInstance("System");
    private static final Function copy = system.getFunction("_Block_copy");
    private static final Function release = system.getFunction("_Block_release");
    private static final Pointer NSConcreteStackBlock = system.getGlobalVariableAddress("_NSConcreteStackBlock");

    private static final int BLOCK_HAS_COPY_DISPOSE = 1 << 25;
    private static final int BLOCK_HAS_SIGNATURE = 1 << 30;

    /*
     * struct Block_literal {
     *     void *isa;
     *     int flags;
     *     int reserved;
     *     void (*invoke)(void *, ...);
     *     struct Block_descriptor *descriptor;
     *     long cookie; // imported variable used to look up the Java instance in copy and dispose helpers
     * };
     */
    private static final int ISA_OFFSET = 0;
    private static final int FLAGS_OFFSET = Native.POINTER_SIZE;
    private static final int RESERVED_OFFSET = FLAGS_OFFSET + 4;
    private static final int INVOKE_OFFSET = RESERVED_OFFSET + 4;
    private static final int DESCRIPTOR_OFFSET = INVOKE_OFFSET + Native.POINTER_SIZE;
    private static final int COOKIE_OFFSET = DESCRIPTOR_OFFSET + Native.POINTER_SIZE;
    private static final int LITERAL_SIZE = COOKIE_OFFSET + 8;

    /*
     * struct Block_descriptor {
     *     unsigned long reserved;
     *     unsigned long size;
     *     void (*copy)(void *dst, const void *src);
     *     void (*dispose)(const void *src);
     *     const char *signature;
     * };
     */
    private static final int DESCRIPTOR_SIZE = 5 * Native.POINTER_SIZE;

    private static final int FINALIZE_AUTORELEASE_BATCH_SIZE = 1000;

    private static final Map<String, Object> options
            = Collections.<String, Object>singletonMap(Library.OPTION_TYPE_MAPPER, new RococoaTypeMapper());

    /**
     * Blocks created in Java that must be kept alive as they are still referenced from Java or Objective-C
     */
    private static final Map<Long, ObjCBlock> registry = new ConcurrentHashMap<Long, ObjCBlock>();
    private static final AtomicLong cookies = new AtomicLong();

    private interface CopyHelper extends Callback {
        void callback(Pointer dst, Pointer src);
    }

    private interface DisposeHelper extends Callback {
        void callback(Pointer src);
    }

    private static final CopyHelper copyHelper = new CopyHelper() {
        @Override
        public void callback(final Pointer dst, final Pointer src) {
            CallbackThreads.enter();
            try {
                final ObjCBlock block = registry.get(src.getLong(COOKIE_OFFSET));
                if(null == block || !block.reference()) {
                    // Cannot fail the copy. Callback may be collected while the copy is still referenced from Objective-C.
                    logger.severe(String.format("Copy of block %s already closed. Copy will crash when invoked after garbage collection.", src));
                }
            }
            finally {
                CallbackThreads.exit();
            }
        }
    };

    private static final DisposeHelper disposeHelper = new DisposeHelper() {
        @Override
        public void callback(final Pointer src) {
            CallbackThreads.enter();
            try {
                final ObjCBlock block = registry.get(src.getLong(COOKIE_OFFSET));
                if(null == block) {
                    logger.severe(String.format("Dispose of unknown block %s", src));
                    return;
                }
                block.unreference();
            }
            finally {
                CallbackThreads.exit();
            }
        }
    };

    /**
     * Implement a block in Java
     *
     * @param callback Callback with a single method taking the pointer to the block literal as its first parameter
     *                 followed by the parameters of the block
     * @return Block to pass to Objective-C using {@link #id()}. Close when no longer used from Java.
     */
    public static ObjCBlock create(final Callback callback) {
        return create(null, callback);
    }

    /**
     * Implement a block in Java with a type signature as required by some APIs inspecting the block such as
     * <code>NSXPCConnection</code>
     *
     * @param signature Objective-C type encoding of the block such as <code>v@?@</code> for
     *                  <code>void (^)(id)</code> or <code>null</code>
     * @param callback  Callback with a single method taking the pointer to the block literal as its first parameter
     *                  followed by the parameters of the block
     * @return Block to pass to Objective-C using {@link #id()}. Close when no longer used from Java.
     */
    public static ObjCBlock create(final String signature, final Callback callback) {
        if(null == callback) {
            throw new IllegalArgumentException("Missing callback");
        }
        return new ObjCBlock(signature, callback);
    }

    /**
     * Retain a block passed from Objective-C to allow invoking it from Java
     *
     * @param block Block such as completion handler passed to delegate method
     * @return Copy of block. Close when no longer used to release.
     */
    public static ObjCBlock wrap(final ID block) {
        if(null == block || block.isNull()) {
            throw new IllegalArgumentException("Missing block");
        }
        return new ObjCBlock(copy.invokePointer(new Object[]{new Pointer(block.longValue())}));
    }

    private final Pointer block;
    private final AtomicBoolean closed = new AtomicBoolean();

    // Only set for blocks created in Java
    private final Callback callback;
    private final Memory literal;
    private final Memory descriptor;
    private final Memory signature;
    private final long cookie;
    private final AtomicInteger references;

    private ObjCBlock(final Pointer block) {
        this.block = block;
        this.callback = null;
        this.literal = null;
        this.descriptor = null;
        this.signature = null;
        this.cookie = 0L;
        this.references = new AtomicInteger(1);
    }

    private ObjCBlock(final String signature, final Callback callback) {
        this.callback = wrap(callback);
        this.cookie = cookies.incrementAndGet();
        this.references = new AtomicInteger(1);
        if(null == signature) {
            this.signature = null;
        }
        else {
            final byte[] bytes = Native.toByteArray(signature, "US-ASCII");
            this.signature = new Memory(bytes.length);
            this.signature.write(0, bytes, 0, bytes.length);
        }
        this.descriptor = new Memory(DESCRIPTOR_SIZE);
        this.descriptor.clear();
        this.descriptor.setNativeLong(Native.POINTER_SIZE, new NativeLong(LITERAL_SIZE));
        this.descriptor.setPointer(2L * Native.POINTER_SIZE, CallbackReference.getFunctionPointer(copyHelper));
        this.descriptor.setPointer(3L * Native.POINTER_SIZE, CallbackReference.getFunctionPointer(disposeHelper));
        this.descriptor.setPointer(4L * Native.POINTER_SIZE, this.signature);
        this.literal = new Memory(LITERAL_SIZE);
        this.literal.clear();
        this.literal.setPointer(ISA_OFFSET, NSConcreteStackBlock);
        this.literal.setInt(FLAGS_OFFSET, BLOCK_HAS_COPY_DISPOSE | (null == signature ? 0 : BLOCK_HAS_SIGNATURE));
        this.literal.setPointer(INVOKE_OFFSET, CallbackReference.getFunctionPointer(this.callback));
        this.literal.setPointer(DESCRIPTOR_OFFSET, descriptor);
        this.literal.setLong(COOKIE_OFFSET, cookie);
        this.block = literal;
        registry.put(cookie, this);
    }

    /**
     * Wrap callback to register the native thread with {@link CallbackThreads} to avoid failing detach when
     * nested in other callbacks and to write structures returned by value to native memory as JNA does not.
     *
     * @return Proxy for callback or callback if no callback interface is found
     */
    private static Callback wrap(final Callback callback) {
        final Class<?> type = findCallbackInterface(callback.getClass());
        if(null == type) {
            return callback;
        }
        Method method = null;
        for(Method m : type.getMethods()) {
            if(!Modifier.isStatic(m.getModifiers()) && !m.isDefault()) {
                method = m;
            }
        }
        if(null == method) {
            return callback;
        }
        method.setAccessible(true);
        final Method callbackMethod = method;
        return (Callback) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, new InvocationHandler() {
            @Override
            public Object invoke(final Object proxy, final Method m, final Object[] args) throws Throwable {
                if(!callbackMethod.equals(m)) {
                    return invokeTarget(m, args);
                }
                CallbackThreads.enter();
                try {
                    final Object result = invokeTarget(m, args);
                    if(result instanceof Structure.ByValue) {
                        ((Structure) result).write();
                    }
                    return result;
                }
                finally {
                    CallbackThreads.exit();
                }
            }

            private Object invokeTarget(final Method m, final Object[] args) throws Throwable {
                try {
                    return m.invoke(callback, args);
                }
                catch(InvocationTargetException e) {
                    throw e.getCause();
                }
            }
        });
    }

    private static Class<?> findCallbackInterface(final Class<?> type) {
        for(Class<?> c = type; c != null; c = c.getSuperclass()) {
            for(Class<?> i : c.getInterfaces()) {
                if(Callback.class.isAssignableFrom(i) && i != Callback.class) {
                    return i;
                }
            }
        }
        return null;
    }

    /**
     * @return Block to pass as an argument to Objective-C
     */
    public ID id() {
        if(closed.get()) {
            throw new IllegalStateException(String.format("Block %s already closed", block));
        }
        return ID.fromLong(Pointer.nativeValue(block));
    }

    /**
     * Invoke block with no return value
     *
     * @param args Arguments of block excluding the block literal
     */
    public void invokeVoid(final Object... args) {
        this.invoke(void.class, args);
    }

    /**
     * Invoke block
     *
     * @param returnType Return type of block
     * @param args       Arguments of block excluding the block literal. Objective-C objects, strings and booleans
     *                   are converted as for method calls.
     * @return Return value of block
     */
    @SuppressWarnings("unchecked")
    public <T> T invoke(final Class<T> returnType, final Object... args) {
        // Hold a reference for the duration of the invocation to defer release by a concurrent close
        if(closed.get() || !this.reference()) {
            throw new IllegalStateException(String.format("Block %s already closed", block));
        }
        try {
            final Object[] arguments = new Object[args.length + 1];
            arguments[0] = block;
            System.arraycopy(args, 0, arguments, 1, args.length);
            final Function function = Function.getFunction(block.getPointer(INVOKE_OFFSET));
            if(ObjCObject.class.isAssignableFrom(returnType)) {
                // Objects returned from blocks are not owned by the caller. Avoid the type mapper inferring
                // ownership from a selector name in the arguments.
                final ID result = (ID) function.invoke(ID.class, arguments, options);
                return result.isNull() ? null : (T) Rococoa.wrap(result, (Class<? extends ObjCObject>) returnType, true);
            }
            return (T) function.invoke(returnType, arguments, options);
        }
        finally {
            this.unreference();
        }
    }

    /**
     * Release reference from Java. For blocks created in Java, the callback is kept alive while copies of the block
     * are retained by Objective-C. For wrapped blocks, the copy of the block is released.
     */
    @Override
    public void close() {
        if(!closed.compareAndSet(false, true)) {
            return;
        }
        this.unreference();
    }

    /**
     * Release wrapped block if not closed. Blocks created in Java are only collected after being closed.
     */
    @Override
    protected void finalize() throws Throwable {
        try {
            // No autorelease pool on finalizer thread for objects autoreleased when releasing the block
            final AutoreleaseBatcher batcher = AutoreleaseBatcher.forThread(FINALIZE_AUTORELEASE_BATCH_SIZE);
            this.close();
            batcher.operate();
        }
        finally {
            super.finalize();
        }
    }

    /**
     * @return False if no longer referenced
     */
    private boolean reference() {
        for(; ; ) {
            final int count = references.get();
            if(count == 0) {
                return false;
            }
            if(references.compareAndSet(count, count + 1)) {
                return true;
            }
        }
    }

    private void unreference() {
        if(references.decrementAndGet() == 0) {
            if(null == callback) {
                release.invokeVoid(new Object[]{block});
            }
            else {
                if(logger.isLoggable(Level.FINEST)) {
                    logger.finest(String.format("Unregister block %s", block));
                }
                registry.remove(cookie);
            }
        }
    }

    /**
     * @return True if block created in Java is still referenced from Java or Objective-C
     */
    boolean isAlive() {
        return null != callback && registry.containsKey(cookie);
    }

    @Override
    public String toString() {
        return String.format("[ObjCBlock 0x%x]", Pointer.nativeValue(block));
    }
}
