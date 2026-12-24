# Calling objc_msgSend from Java

The compiler translates an Objective-C message such as `[array count]` to a call of the runtime function
[`objc_msgSend`](https://developer.apple.com/documentation/objectivec/objc_msgsend), which jumps to the implementation
of the method. It must therefore be called as if it had the signature of the method. In C this is done by casting the
function pointer

```objc
BOOL equal = ((BOOL (*)(id, SEL, id)) objc_msgSend)(string, @selector(isEqual:), other);
```

Rococoa does the same at runtime using the types of the arguments and the return type of the Java method. This is why
the types in your mapping must match the declaration in Objective-C. Declaring an `NSUInteger` parameter as `int`, for
example, passes 32 instead of 64 bits.

## Structures

| Architecture | Returned structure | Function |
| --- | --- | --- |
| arm64 | Any | `objc_msgSend` |
| x86_64 | Up to 16 bytes, such as `NSPoint`, `NSSize` and `NSRange` | `objc_msgSend` |
| x86_64 | More than 16 bytes, such as `NSRect` | `objc_msgSend_stret` |

On x86_64, larger structures are returned in memory provided by the caller, which `objc_msgSend_stret` accounts for. See
[objc_msgSend_stret explained](http://www.sealiesoftware.com/blog/archive/2008/10/30/objc_explain_objc_msgSend_stret.html).

## Floating point

`float` and `double` are returned with `objc_msgSend`. The function `objc_msgSend_fpret` is only required for
`long double` on x86_64, which has no equivalent in Java.

## Variadic methods

On arm64, variadic arguments are passed on the stack, whereas named arguments are passed in registers. See
[Addressing architectural differences](https://developer.apple.com/documentation/apple-silicon/addressing-architectural-differences-in-your-macos-code).

A call is variadic if the Java method is declared with varargs, or if more arguments are passed than there are colons in
the selector. The colons determine the number of named arguments. Variadic arguments are promoted as in C, with `float`
passed as `double`, and terminated with `nil`.

## Backends

See [Usage](README.md#maven-artifacts) for how to select a backend.

| Backend | Implementation |
| --- | --- |
| `jna` | JNA interface mapping with a generic call for all signatures. Always available. |
| `direct` | Generates a class with a native method for each signature, registered with JNA direct mapping |
| `ffm` | Links a method handle for each signature with the Foreign Function & Memory API |

Signatures not supported by a backend are called with JNA interface mapping. With `direct` these include variadic calls
and structures passed or returned by value.

## Calls from Objective-C to Java

`Rococoa.proxy` returns an Objective-C object of the class `ProxyForJava` in `librococoa`. Messages are forwarded as an
`NSInvocation` to a JNA callback, which calls the matching Java method.

The `ffm` backend instead creates a subclass of `ProxyForJava` for each Java class, with its methods implemented by
upcall stubs. Only methods with types it does not support, such as structures passed by reference, are forwarded.
