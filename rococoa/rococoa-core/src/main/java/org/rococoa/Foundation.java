/*
 * Copyright 2007, 2008 Duncan McGregor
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

import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.NativeLong;
import org.rococoa.internal.*;
import org.rococoa.internal.foundation.JnaFoundationFunctions;
import org.rococoa.spi.FoundationFunctions;
import org.rococoa.spi.MessageSender;
import org.rococoa.spi.NativeBackend;
import org.rococoa.spi.ProxyMethods;
import org.rococoa.spi.TypedMessageSender;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;


/**
 * The core of Rococoa - statics to handle selectors and messaging at a function call level.
 * <p>
 * Marshalling of Java types to C types is handled by JNA. Marshalling of Java
 * type to Objective-C types is handled by RococoaTypeMapper.
 * <p>
 * Not to be confused with the Mac Foundation or Core Foundation frameworks, most
 * users shouldn't need to access this class directly.
 *
 * @author duncan
 */
public abstract class Foundation {

    private static final Logger logging = Logger.getLogger("org.rococoa.foundation");

    private static final FoundationLibrary foundationLibrary;
    private static final MsgSendLibrary messageSendLibrary;
    private static final RococoaLibrary rococoaLibrary;

    /**
     * Fast path for message sends provided by the selected {@link NativeBackend}. Null to always use the generic
     * JNA path.
     */
    private static final MessageSender messageSender;

    /**
     * Core Foundation and runtime functions bound with the selected {@link NativeBackend}
     */
    private static final FoundationFunctions functions;

    /**
     * Methods implemented on proxies for Java objects by the selected {@link NativeBackend} or null
     */
    private static final ProxyMethods proxyMethods;

    private static final Map<String, Selector> selectorCache = new ConcurrentHashMap<>();

    static {
        logging.finest("Initializing Foundation");

        // Set JNA to convert java.lang.String to char* using UTF-8, and match that with
        // the way we tell CF to interpret our char*
        // May be removed if we use toStringViaUTF16
        System.setProperty("jna.encoding", "UTF8");

        Map<String, Object> messageSendLibraryOptions = new HashMap<>(1);
        messageSendLibraryOptions.put(Library.OPTION_INVOCATION_MAPPER, new MsgSendInvocationMapper());
        messageSendLibrary = Native.load("Foundation", MsgSendLibrary.class, messageSendLibraryOptions);

        foundationLibrary = Native.load("Foundation", FoundationLibrary.class);
        rococoaLibrary = Native.load("rococoa", RococoaLibrary.class);
        final NativeBackend backend = NativeBackends.select();
        if (backend == null) {
            messageSender = null;
            functions = new JnaFoundationFunctions();
            proxyMethods = null;
        } else {
            messageSender = backend.createMessageSender();
            functions = backend.createFoundationFunctions();
            proxyMethods = backend.createProxyMethods();
        }
        logging.finest("exit initializing Foundation");
    }

    private Foundation() {
        //
    }

    public static void nsLog(String format, Object thing) {
        ID formatAsCFString = cfString(format);
        try {
            foundationLibrary.NSLog(formatAsCFString, thing);
        } finally {
            cfRelease(formatAsCFString);
        }
    }

    /**
     * Return a CFString as an ID, toll-free bridged to NSString.
     * <p>
     * Note that the returned string must be freed with {@link #cfRelease(ID)}.
     */
    public static ID cfString(String s) {
        // Use a byte[] rather than letting jna do the String -> char* marshalling itself.
        // Turns out about 10% quicker for long strings.
        byte[] utf16Bytes = s.getBytes(StandardCharsets.UTF_16LE);
        return ID.fromLong(functions.CFStringCreateWithBytes(utf16Bytes, StringEncoding.kCFStringEncodingUTF16LE.value));
    }

    /**
     * Retain the NSObject with id
     */
    public static ID cfRetain(ID id) {
        if (logging.isLoggable(Level.FINEST)) {
            logging.finest(String.format("calling cfRetain(%s)", id));
        }
        return ID.fromLong(functions.CFRetain(id.longValue()));
    }

    /**
     * Release the NSObject with id
     */
    public static void cfRelease(ID id) {
        if (logging.isLoggable(Level.FINEST)) {
            logging.finest(String.format("calling cfRelease(%s)", id));
        }
        functions.CFRelease(id.longValue());
    }

    public static CFIndex cfGetRetainCount(ID cfTypeRef) {
        final CFIndex count = new CFIndex();
        count.setValue(functions.CFGetRetainCount(cfTypeRef.longValue()));
        return count;
    }

    public static String toString(ID cfString) {
        return toStringViaUTF8(cfString);
    }

    /* Experimental */
    static String toStringViaUTF16(ID cfString) {
        int lengthInChars = (int) functions.CFStringGetLength(cfString.longValue());
        int potentialLengthInBytes = 3 * lengthInChars + 1; // UTF16 fully escaped 16 bit chars, plus nul

        byte[] buffer = new byte[potentialLengthInBytes];
        if (!functions.CFStringGetCString(cfString.longValue(), buffer, StringEncoding.kCFStringEncodingUTF16LE.value)) {
            throw new RococoaException("Could not convert string");
        }
        return new String(buffer, StandardCharsets.UTF_16LE).substring(0, lengthInChars);
    }

    static String toStringViaUTF8(ID cfString) {
        int lengthInChars = (int) functions.CFStringGetLength(cfString.longValue());
        int potentialLengthInBytes = 3 * lengthInChars + 1; // UTF8 fully escaped 16 bit chars, plus nul

        byte[] buffer = new byte[potentialLengthInBytes];
        if (!functions.CFStringGetCString(cfString.longValue(), buffer, StringEncoding.kCFStringEncodingUTF8.value)) {
            throw new RococoaException("Could not convert string");
        }
        return Native.toString(buffer);
    }

    /**
     * Get the ID of the NSClass with className
     */
    public static ID getClass(String className) {
        if (logging.isLoggable(Level.FINEST)) {
            logging.finest(String.format("calling objc_getClass(%s)", className));
        }
        ID classID = ID.fromLong(functions.objc_getClass(className));
        if (classID.isNull()) {
            throw new RococoaException(new ClassNotFoundException(className));
        }
        return classID;
    }

    /**
     * Get the ID of the class of object without sending a message
     */
    public static ID classOf(ID object) {
        return ID.fromLong(functions.object_getClass(object.longValue()));
    }

    public static Selector selector(String selectorName) {
        return selectorCache.computeIfAbsent(selectorName, name -> new Selector(name, functions.sel_registerName(name)));
    }

    /**
     * The value is not dereferenced as it may not be a registered selector, such as the initial value
     * of an out parameter. The name is resolved lazily in {@link Selector#getName()}.
     *
     * @param value Native <code>SEL</code> value
     * @return Selector or null if value is zero
     */
    public static Selector selector(NativeLong value) {
        if (value == null || value.longValue() == 0) {
            return null;
        }
        return new Selector(null, value.longValue());
    }

    static String selectorName(Selector selector) {
        return foundationLibrary.sel_getName(selector);
    }

    @SuppressWarnings("unchecked")
    public static <T> T send(ID receiver, String selectorName, Class<T> returnType, Object... args) {
        return send(receiver, selectorName, returnType, null, args);
    }

    @SuppressWarnings("unchecked")
    public static <T> T send(ID receiver, String selectorName, Class<T> returnType, Method method, Object... args) {
        return send(receiver, selector(selectorName), returnType, method, args);
    }

    @SuppressWarnings("unchecked")
    public static <T> T send(ID receiver, Selector selector, Class<T> returnType, Object... args) {
        return send(receiver, selector, returnType, null, args);
    }

    /**
     * Send message with selector to receiver, passing args, expecting returnType.
     * <p>
     * Note that you are responsible for memory management if returnType is ID.
     *
     * @param returnType Expected return type mapping
     * @param method     Used to determine if variadic function call is required. Not required when passing more
     *                   arguments than named in the selector, which is always a variadic function call.
     * @param args       Message arguments excluding receiver and selector
     */
    @SuppressWarnings("unchecked")
    public static <T> T send(ID receiver, Selector selector, Class<T> returnType, Method method, Object... args) {
        if (logging.isLoggable(Level.FINEST)) {
            logging.finest(String.format("sending (%s) %s.%s(%s)",
                    returnType.getSimpleName(), receiver, selector.getName(), new VarArgsUnpacker(args)));
        }
        final boolean varArgs = (method != null && method.isVarArgs()) || hasVariadicArguments(selector, args);
        if (messageSender != null) {
            final Object result = messageSender.send(returnType, receiver, selector, varArgs, args);
            if (result != MessageSender.UNHANDLED) {
                return (T) result;
            }
        }
        if (varArgs) {
            return (T) messageSendLibrary.syntheticSendVarArgsMessage(returnType, receiver, selector, args);
        }
        return (T) messageSendLibrary.syntheticSendMessage(returnType, receiver, selector, args);
    }

    /**
     * @return True if there are more arguments than named in the selector
     */
    private static boolean hasVariadicArguments(final Selector selector, final Object[] args) {
        if (args == null || args.length == 0) {
            return false;
        }
        final int fixed = TypedMessageSender.fixedArguments(selector);
        return fixed >= 0 && args.length > fixed;
    }

    /**
     * Convenience as this happens a lot in tests.
     * <p>
     * Note that you are responsible for memory management for the returned ID
     */
    public static ID sendReturnsID(ID receiver, String selectorName, Object... args) {
        return send(receiver, selector(selectorName), ID.class, args);
    }

    /**
     * Convenience as this happens a lot in tests.
     */
    public static void sendReturnsVoid(ID receiver, String selectorName, Object... args) {
        send(receiver, selector(selectorName), void.class, args);
    }

    public static boolean isMainThread() {
        return MainThreadUtils.isMainThread();
    }

    /**
     * Return the result of calling callable on the main Cococoa thread.
     */
    public static <T> T callOnMainThread(final Callable<T> callable) {
        return MainThreadUtils.callOnMainThread(rococoaLibrary, callable);
    }

    /**
     * Run runnable on the main Cococoa thread, waiting for completion.
     */
    public static void runOnMainThread(final Runnable runnable) {
        MainThreadUtils.runOnMainThread(rococoaLibrary, runnable, true);
    }

    /**
     * Run runnable on the main Cococoa thread, optionally waiting for completion.
     */
    public static void runOnMainThread(Runnable runnable, boolean waitUntilDone) {
        MainThreadUtils.runOnMainThread(rococoaLibrary, runnable, waitUntilDone);
    }

    /**
     * Create an Objective-C object which delegates to callbacks when methods
     * are invoked on it.
     * <p>
     * Object is created with alloc, so is owned by the caller.
     */
    public static ID newOCProxy(OCInvocationCallbacks callbacks) {
        return newOCProxy(callbacks, proxyMethods);
    }

    /**
     * @param methods Methods implemented on the proxy or null to forward all messages
     * @throws RuntimeException Failure implementing methods on the proxy. No silent fallback to forwarding.
     */
    static ID newOCProxy(OCInvocationCallbacks callbacks, ProxyMethods methods) {
        final ID proxy = rococoaLibrary.proxyForJavaObject(
                callbacks.selectorInvokedCallback,
                callbacks.methodSignatureCallback);
        if (methods != null) {
            try {
                methods.bind(proxy, callbacks);
            }
            catch (RuntimeException | Error e) {
                // Do not leak the proxy owned by the caller
                cfRelease(proxy);
                throw e;
            }
        }
        return proxy;
    }

    public static boolean selectorNameMeansWeOwnReturnedObject(String selectorName) {
        // From Memory Management Programming Guide for Cocoa
        // This is the fundamental rule:
        // You take ownership of an object if you create it using a method whose
        // name begins with 'alloc' or 'new' or contains 'copy' (for example,
        // alloc, newObject, or mutableCopy), or if you send it a retain
        // message. You are responsible for relinquishing ownership of objects
        // you own using release or autorelease. Any other time you receive an
        // object, you must not release it.

        // Note that this does not appear to be an infallible rule - see
        // https://rococoa.dev.java.net/servlets/ReadMsg?list=dev&msgNo=71
        return selectorName.startsWith("alloc") ||
                selectorName.startsWith("new") ||
                selectorName.toLowerCase().contains("copy");
    }

}
