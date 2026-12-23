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

package org.rococoa.spi;

import com.sun.jna.NativeLibrary;
import com.sun.jna.NativeMapped;
import com.sun.jna.NativeMappedConverter;
import com.sun.jna.Pointer;
import com.sun.jna.Structure;
import org.rococoa.Foundation;
import org.rococoa.ID;
import org.rococoa.ObjCObject;
import org.rococoa.Rococoa;
import org.rococoa.RococoaException;
import org.rococoa.Selector;

import java.lang.invoke.MethodHandle;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Reduces a message send to a primitive native signature, looks up (or creates) a {@link MethodHandle} bound to
 * <code>objc_msgSend</code> with exactly that signature, and converts arguments and the result the same way
 * {@link org.rococoa.internal.RococoaTypeMapper} does for the generic JNA path.
 * <p>
 * Signature keys use JVM descriptor characters: <code>V</code> void, <code>B</code> byte, <code>S</code> short,
 * <code>I</code> int, <code>J</code> long (also id, SEL and pointers), <code>F</code> float, <code>D</code> double.
 * The first character is the return kind, followed by the kinds of receiver, selector and arguments.
 */
public abstract class TypedMessageSender implements MessageSender {

    private static final Logger logging = Logger.getLogger("org.rococoa.spi");

    private static final char UNSUPPORTED = 0;

    private final ConcurrentHashMap<Long, MethodHandle> handles = new ConcurrentHashMap<>();
    /**
     * Handles for variadic calls by number of fixed arguments
     */
    private final ConcurrentHashMap<Integer, ConcurrentHashMap<Long, MethodHandle>> variadicHandles = new ConcurrentHashMap<>();

    /**
     * Handles for signatures with structures by value keyed by return and argument types
     */
    private final ConcurrentHashMap<List<Class<?>>, Optional<MethodHandle>> structureHandles = new ConcurrentHashMap<>();

    /**
     * libobjc, used to resolve <code>objc_msgSend</code>
     */
    protected final NativeLibrary library;

    protected TypedMessageSender() {
        this.library = NativeLibrary.getInstance("objc");
    }

    /**
     * @param key  Signature key including return kind
     * @return Method handle with primitive types matching the key
     */
    protected abstract MethodHandle bind(String key);

    /**
     * @return True if {@link #bindVariadic(String, int)} is implemented
     */
    protected boolean supportsVariadic() {
        return false;
    }

    /**
     * @return True if {@link #bindStructures(Class[])} is implemented
     */
    protected boolean supportsStructures() {
        return false;
    }

    /**
     * @param key   Signature key including return kind with variadic arguments promoted to <code>int</code>,
     *              <code>long</code> or <code>double</code>
     * @param fixed Number of fixed arguments excluding receiver and selector
     * @return Method handle with primitive types matching the key
     */
    protected MethodHandle bindVariadic(String key, int fixed) {
        throw new UnsupportedOperationException();
    }

    /**
     * @param types Return type followed by receiver, selector and argument types. Either primitive types of
     *              {@link Signatures#type(char)} or subclasses of {@link Structure.ByValue} passed and returned as
     *              instances of {@link Structure}
     * @return Method handle with parameter and return types matching the types or null if not supported
     */
    protected MethodHandle bindStructures(Class<?>[] types) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Object send(final Class<?> returnType, final ID receiver, final Selector selector, final boolean varArgs, final Object[] arguments) {
        // Terminate variadic arguments with nil for methods requiring nil termination not passed by callers. Additional
        // arguments are ignored otherwise.
        final Object[] args = varArgs && supportsVariadic() ? terminate(arguments) : arguments;
        if (selector == null) {
            return UNHANDLED;
        }
        final char returnKind = returnKind(returnType);
        if (returnKind == UNSUPPORTED) {
            return !varArgs && isStructureByValue(returnType) ? sendStructures(returnType, receiver, selector, args) : UNHANDLED;
        }
        if (receiver == null || receiver.isNull()) {
            // Messaging nil has no effect and returns zero
            return fromNative(returnType, selector, zero(returnKind));
        }
        // Fixed arguments of variadic methods are the named arguments of the selector
        final int fixed = varArgs && supportsVariadic() ? fixedArguments(selector) : -1;
        if (varArgs && fixed < 0) {
            return UNHANDLED;
        }
        final int count = args == null ? 0 : args.length;
        // Sentinel not included in fixed arguments
        if (count > MAX_ARGUMENTS || (varArgs ? count - 1 : count) < fixed) {
            return UNHANDLED;
        }
        // First pass without side effects to decide whether we can handle the call at all. The signature is packed
        // into a long with 3 bits per kind (return kind first) so that cache hits do not allocate a key.
        long signature = code(returnKind);
        for (int i = 0; i < count; i++) {
            final char kind = varArgs && i >= fixed ? promote(argumentKind(args[i])) : argumentKind(args[i]);
            if (kind == UNSUPPORTED) {
                return !varArgs && args[i] instanceof Structure.ByValue ? sendStructures(returnType, receiver, selector, args) : UNHANDLED;
            }
            signature = signature << BITS | code(kind);
        }
        final Object[] nativeArgs = new Object[count + 2];
        nativeArgs[0] = receiver.longValue();
        nativeArgs[1] = selector.longValue();
        for (int i = 0; i < count; i++) {
            nativeArgs[i + 2] = varArgs && i >= fixed ? promote(toNative(args[i])) : toNative(args[i]);
        }
        final MethodHandle handle = varArgs ? handle(variadicHandles.computeIfAbsent(fixed, n -> new ConcurrentHashMap<>()),
                signature, key -> bindVariadic(key, fixed)) : handle(handles, signature, this::bind);
        final Object result;
        try {
            result = (Object) handle.invokeExact(nativeArgs);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw new RococoaException(e);
        }
        return fromNative(returnType, selector, result);
    }

    private static MethodHandle handle(final ConcurrentHashMap<Long, MethodHandle> cache, final long signature,
                                       final Function<String, MethodHandle> binder) {
        final MethodHandle handle = cache.get(signature);
        if (handle != null) {
            return handle;
        }
        return cache.computeIfAbsent(signature, packed -> {
            final String key = key(packed);
            final MethodHandle h = binder.apply(key);
            return h.asType(h.type().generic()).asSpreader(Object[].class, key.length() - 1);
        });
    }

    private static boolean isStructureByValue(final Class<?> type) {
        return Structure.class.isAssignableFrom(type) && Structure.ByValue.class.isAssignableFrom(type);
    }

    /**
     * Send message with structures by value in arguments or return type
     */
    private Object sendStructures(final Class<?> returnType, final ID receiver, final Selector selector, final Object[] args) {
        if (!supportsStructures() || receiver == null || receiver.isNull()) {
            // Leave messaging nil with structure return type to the generic path
            return UNHANDLED;
        }
        final int count = args == null ? 0 : args.length;
        final Class<?>[] types = new Class<?>[count + 3];
        if (isStructureByValue(returnType)) {
            types[0] = returnType;
        }
        else {
            // Supported as checked by caller
            types[0] = Signatures.type(returnKind(returnType));
        }
        types[1] = long.class;
        types[2] = long.class;
        for (int i = 0; i < count; i++) {
            if (args[i] instanceof Structure.ByValue) {
                types[i + 3] = args[i].getClass();
                continue;
            }
            final char kind = argumentKind(args[i]);
            if (kind == UNSUPPORTED) {
                return UNHANDLED;
            }
            types[i + 3] = Signatures.type(kind);
        }
        final Optional<MethodHandle> bound = structureHandles.computeIfAbsent(Arrays.asList(types), key -> {
            final MethodHandle h;
            try {
                h = bindStructures(types);
            }
            catch (RuntimeException | LinkageError e) {
                // Leave signatures not supported by the backend to the generic path
                logging.log(Level.WARNING, String.format("Failure binding %s", key), e);
                return Optional.empty();
            }
            return h == null ? Optional.empty()
                    : Optional.of(h.asType(h.type().generic()).asSpreader(Object[].class, types.length - 1));
        });
        if (!bound.isPresent()) {
            return UNHANDLED;
        }
        final Object[] nativeArgs = new Object[count + 2];
        nativeArgs[0] = receiver.longValue();
        nativeArgs[1] = selector.longValue();
        for (int i = 0; i < count; i++) {
            nativeArgs[i + 2] = args[i] instanceof Structure.ByValue ? args[i] : toNative(args[i]);
        }
        final Object result;
        try {
            result = (Object) bound.get().invokeExact(nativeArgs);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw new RococoaException(e);
        }
        return fromNative(returnType, selector, result);
    }

    /**
     * Kinds in order of their 3-bit code starting at 1 so that 0 never denotes a kind
     */
    private static final String KINDS = "VBSIJFD";
    private static final int BITS = 3;
    /**
     * Return kind plus arguments must fit into 63 bits
     */
    static final int MAX_ARGUMENTS = 63 / BITS - 1;

    private static long code(final char kind) {
        return KINDS.indexOf(kind) + 1;
    }

    /**
     * @param signature Packed signature without receiver and selector
     * @return Key with return kind followed by receiver, selector and argument kinds
     */
    static String key(long signature) {
        final StringBuilder reversed = new StringBuilder();
        while (signature != 0) {
            reversed.append(KINDS.charAt((int) (signature & ((1 << BITS) - 1)) - 1));
            signature >>>= BITS;
        }
        // Last appended is the return kind
        final StringBuilder key = new StringBuilder().append(reversed.charAt(reversed.length() - 1)).append("JJ");
        for (int i = reversed.length() - 2; i >= 0; i--) {
            key.append(reversed.charAt(i));
        }
        return key.toString();
    }

    /**
     * @return Zero value of kind as returned by <code>objc_msgSend</code> for nil receiver
     */
    static Object zero(final char kind) {
        switch (kind) {
            case 'B':
                return (byte) 0;
            case 'S':
                return (short) 0;
            case 'I':
                return 0;
            case 'J':
                return 0L;
            case 'F':
                return 0f;
            case 'D':
                return 0d;
            default:
                return null;
        }
    }

    /**
     * @return Number of arguments in selector name or -1 if unknown
     */
    public static int fixedArguments(final Selector selector) {
        final String name = selector.getName();
        if (name == null) {
            return -1;
        }
        int count = 0;
        for (int i = 0; i < name.length(); i++) {
            if (name.charAt(i) == ':') {
                count++;
            }
        }
        return count;
    }

    private static Object[] terminate(final Object[] args) {
        if (args == null) {
            return new Object[1];
        }
        return Arrays.copyOf(args, args.length + 1);
    }

    /**
     * Default argument promotion of C for variadic arguments
     */
    static char promote(final char kind) {
        switch (kind) {
            case 'B':
            case 'S':
                return 'I';
            case 'F':
                return 'D';
            default:
                return kind;
        }
    }

    /**
     * @return Value converted to <code>int</code> or <code>double</code> as of the default argument promotion of C for
     * variadic arguments
     */
    public static Object promote(final Object value) {
        if (value instanceof Byte || value instanceof Short) {
            return ((Number) value).intValue();
        }
        if (value instanceof Float) {
            return ((Float) value).doubleValue();
        }
        return value;
    }

    static char returnKind(final Class<?> type) {
        if (type == void.class || type == Void.class) {
            return 'V';
        }
        if (type == boolean.class || type == Boolean.class || type == byte.class || type == Byte.class) {
            return 'B';
        }
        if (type == short.class || type == Short.class) {
            return 'S';
        }
        if (type == int.class || type == Integer.class) {
            return 'I';
        }
        if (type == long.class || type == Long.class) {
            return 'J';
        }
        if (type == float.class || type == Float.class) {
            return 'F';
        }
        if (type == double.class || type == Double.class) {
            return 'D';
        }
        if (ObjCObject.class.isAssignableFrom(type) || type == String.class || type == Pointer.class) {
            return 'J';
        }
        if (NativeMapped.class.isAssignableFrom(type)) {
            // ID, Selector, NSInteger, CFIndex, ...
            return primitiveKind(NativeMappedConverter.getInstance(type).nativeType());
        }
        // Structures by value, char, arrays, ...
        return UNSUPPORTED;
    }

    static char argumentKind(final Object arg) {
        if (arg == null) {
            return 'J';
        }
        if (arg instanceof ObjCObject || arg instanceof String || arg instanceof Pointer) {
            return 'J';
        }
        if (arg instanceof Boolean) {
            // See BoolConverter
            return 'I';
        }
        if (arg instanceof NativeMapped) {
            return primitiveKind(((NativeMapped) arg).nativeType());
        }
        return primitiveKind(arg.getClass());
    }

    private static char primitiveKind(final Class<?> type) {
        if (type == Byte.class || type == byte.class) {
            return 'B';
        }
        if (type == Short.class || type == short.class) {
            return 'S';
        }
        if (type == Integer.class || type == int.class) {
            return 'I';
        }
        if (type == Long.class || type == long.class) {
            return 'J';
        }
        if (type == Float.class || type == float.class) {
            return 'F';
        }
        if (type == Double.class || type == double.class) {
            return 'D';
        }
        return UNSUPPORTED;
    }

    static Object toNative(final Object arg) {
        if (arg == null) {
            return 0L;
        }
        if (arg instanceof ObjCObject) {
            return ((ObjCObject) arg).id().longValue();
        }
        if (arg instanceof String) {
            // See StringTypeConverter
            final ID id = Foundation.cfString((String) arg);
            Foundation.sendReturnsID(id, "autorelease");
            return id.longValue();
        }
        if (arg instanceof Pointer) {
            return Pointer.nativeValue((Pointer) arg);
        }
        if (arg instanceof Boolean) {
            return (Boolean) arg ? 1 : 0;
        }
        if (arg instanceof NativeMapped) {
            return ((NativeMapped) arg).toNative();
        }
        return arg;
    }

    static Object fromNative(final Class<?> returnType, final Selector selector, final Object result) {
        if (result == null) {
            return null;
        }
        if (returnType == boolean.class || returnType == Boolean.class) {
            return (Byte) result != 0;
        }
        if (returnType.isPrimitive() || result.getClass() == returnType) {
            return result;
        }
        if (ObjCObject.class.isAssignableFrom(returnType)) {
            final long address = (Long) result;
            if (address == 0) {
                return null;
            }
            // See ObjCObjectTypeConverter
            final boolean retain = !Foundation.selectorNameMeansWeOwnReturnedObject(selector.getName());
            return Rococoa.wrap(ID.fromLong(address), returnType.asSubclass(ObjCObject.class), retain);
        }
        if (returnType == String.class) {
            final long address = (Long) result;
            return address == 0 ? null : Foundation.toString(ID.fromLong(address));
        }
        if (returnType == Pointer.class) {
            final long address = (Long) result;
            return address == 0 ? null : new Pointer(address);
        }
        if (NativeMapped.class.isAssignableFrom(returnType)) {
            return NativeMappedConverter.getInstance(returnType).fromNative(result, null);
        }
        throw new RococoaException(String.format("Unexpected return type %s", returnType));
    }
}
