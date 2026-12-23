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

package org.rococoa.internal;

import com.sun.jna.Function;
import com.sun.jna.Library;
import com.sun.jna.NativeLibrary;
import com.sun.jna.NativeLong;
import com.sun.jna.Structure;
import org.rococoa.ID;
import org.rococoa.RococoaException;
import org.rococoa.Selector;
import org.rococoa.spi.TypedMessageSender;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Collections;

/**
 * Very special case InvocationHandler that invokes the correct message dispatch
 * function for different return types.
 * <p>
 * Either objc_msgSend or objc_msgSend_stret should be called, depending on the
 * return type. The latter is usually for struct by value, but the former is
 * used for small structs on Intel! Oh and the call has to be mangled in all
 * cases as the result is returned on the stack, but is different sizes
 * depending on its type. Luckily jna and libffi take care of the details -
 * provided they know what the return type is.
 * <p>
 * This InvocationHandler is passed the return type as the first arg to the method call that it
 * intercepts, it uses it to determine which function to call, and removes it before
 * calling invoking.
 *
 * @author duncan
 * @see "http://www.cocoabuilder.com/archive/message/cocoa/2006/6/25/166236"
 * @see "http://developer.apple.com/mac/library/documentation/DeveloperTools/Conceptual/LowLevelABI/Mac_OS_X_ABI_Function_Calls.pdf"
 * @see "http://www.sealiesoftware.com/blog/archive/2008/10/30/objc_explain_objc_msgSend_stret.html"
 * <p>
 * Note also that there is a objc_msgSend_fret that is used supposed to be for
 * floating point return types, but that I haven't (yet) had to use.
 * @see "http://www.sealiesoftware.com/blog/archive/2008/11/16/objc_explain_objc_msgSend_fpret.html"
 */
class MsgSendHandler implements InvocationHandler {

    /**
     * Offset in call flags of the number of fixed arguments for variadic calls. Private in {@link Function}.
     *
     * @see Function#USE_VARARGS
     */
    private final static int USE_VARARGS_SHIFT = 7;

    private final static int I386_STRET_CUTOFF = 9;
    private final static int IA64_STRET_CUTOFF = 17;

    private final static int STRET_CUTOFF = NativeLong.SIZE == 8 ? IA64_STRET_CUTOFF : I386_STRET_CUTOFF;

    public final static boolean AARCH64 = System.getProperty("os.arch").trim().equalsIgnoreCase("aarch64");
    public final static boolean PPC = System.getProperty("os.arch").trim().equalsIgnoreCase("ppc");

    private final NativeLibrary lib;
    private final Function objc_msgSend;
    private final Function objc_msgSend_stret;

    private final RococoaTypeMapper rococoaTypeMapper = new RococoaTypeMapper();

    public MsgSendHandler(final NativeLibrary lib) {
        this.lib = lib;
        this.objc_msgSend = lib.getFunction("objc_msgSend");
        this.objc_msgSend_stret = AARCH64 ? null : lib.getFunction("objc_msgSend_stret");
    }

    public Object invoke(final Object proxy, final Method method, final Object[] args) {
        final Class<?> returnTypeForThisCall = (Class<?>) args[0];
        final Object[] arguments = flatten(args);
        Function function = this.functionFor(returnTypeForThisCall);
        // Only set up as variadic for variadic messages as libffi rejects unpromoted float arguments in variadic calls
        if (MsgSendInvocationMapper.SYNTHETIC_SEND_VARARGS_MSG.equals(method)) {
            final int fixed = fixedArguments((Selector) args[2], arguments.length - 1);
            for (int i = fixed; i < arguments.length; i++) {
                arguments[i] = TypedMessageSender.promote(arguments[i]);
            }
            // Cached by library for name and flags
            function = lib.getFunction(function.getName(), fixed << USE_VARARGS_SHIFT);
        }
        return function.invoke(returnTypeForThisCall, arguments,
                Collections.singletonMap(Library.OPTION_TYPE_MAPPER, rococoaTypeMapper));
    }

    /**
     * Variadic arguments are passed on the stack on arm64 and named arguments in registers.
     *
     * @param count Number of arguments including receiver and selector
     * @return Number of arguments including receiver and selector named in selector
     */
    private static int fixedArguments(final Selector selector, final int count) {
        final int named = TypedMessageSender.fixedArguments(selector);
        // Assume a single named argument if name of selector is not known
        return Math.min(2 + (named < 0 ? 1 : named), count);
    }

    /**
     * @param args Return type, receiver, selector and array of message arguments
     * @return Receiver, selector and message arguments. Terminated with null for variadic methods requiring nil
     * termination, ignored by all others.
     */
    private static Object[] flatten(final Object[] args) {
        final Object[] arguments = (Object[]) args[3];
        final int count = arguments == null ? 0 : arguments.length;
        final Object[] flattened = new Object[2 + count + 1];
        flattened[0] = args[1];
        flattened[1] = args[2];
        if (count > 0) {
            System.arraycopy(arguments, 0, flattened, 2, count);
        }
        return flattened;
    }

    private Function functionFor(Class<?> returnTypeForThisCall) {
        if (AARCH64) {
            return objc_msgSend;
        }
        boolean isStruct = Structure.class.isAssignableFrom(returnTypeForThisCall);
        boolean isStructByValue = isStruct && Structure.ByValue.class.isAssignableFrom(returnTypeForThisCall);
        if (!isStructByValue) {
            return objc_msgSend;
        }
        try {
            if (PPC) {
                // on ppc32 structs never return in registers
                return objc_msgSend_stret;
            }
            // on i386 structs with sizeof exactly equal to 1, 2, 4, or 8 return in registers
            Structure prototype = (Structure) returnTypeForThisCall.getDeclaredConstructor().newInstance();
            return prototype.size() < STRET_CUTOFF ? objc_msgSend : objc_msgSend_stret;
        } catch (InstantiationException | IllegalAccessException | NoSuchMethodException | InvocationTargetException e) {
            throw new RococoaException(e);
        }
    }
}
