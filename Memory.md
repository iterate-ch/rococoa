# Rococoa Memory Management

While Java has garbage collection, Objective-C memory management is based on
[reference counting](https://developer.apple.com/library/archive/documentation/Cocoa/Conceptual/MemoryMgmt/Articles/MemoryMgmt.html).
An object has a retain count of 1 when created, which is incremented with `retain` and decremented with `release`. The
memory is reclaimed when the count falls to 0. Automatic Reference Counting (ARC) is a feature of the Objective-C and
Swift compilers and does not apply to calls from Java.

## Object ownership

Rococoa retains an Objective-C object when it is wrapped in a Java object, and releases it when the Java object is
garbage collected. You do not usually need to call `retain` or `release`.

Objects returned from methods with a name starting with `alloc` or `new`, or containing `copy`, are already owned by the
caller and are therefore not retained again.

This only applies to types extending `ObjCObject`, such as `NSObject`. When using an `ID` you are responsible for memory
management. Use `Rococoa.wrap(id, NSString.class)` to get a managed object.

## The autorelease pool

Objects not owned by the caller are usually put into an autorelease pool, which releases them when it is drained. Make
sure that there is a pool on the current thread before you call any Objective-C method

```java
NSAutoreleasePool pool = NSAutoreleasePool.new_();
try {
    // Call Objective-C methods
}
finally {
    pool.drain();
}
```

* Drain a pool on the same thread that created it.
* Objects can outlive the pool, and will if you keep a reference to the Java object.
* When your code is called from the main event loop, as a result of a button press for example, there is already a pool
  which is drained once the event is handled.
* On your own threads create a pool for each unit of work. In long loops drain and recreate it regularly.

Set the environment variable `OBJC_DEBUG_MISSING_POOLS=YES` to have the Objective-C runtime log objects autoreleased
without a pool

```
objc[87132]: MISSING POOLS: (0x1ee696300) Object 0x158705140 of class __NSCFString autoreleased with no pool in place - just leaking - break on objc_autoreleaseNoPool() to debug
```

## Java weak references and Rococoa proxies

Always keep a strong reference in Java to the object returned from `Rococoa.proxy` for as long as it is used from
Objective-C. Otherwise the proxy is released when the Java object is garbage collected, while it may still be referenced
from an object in the Objective-C runtime. Keeping a reference to the Java object implementing the methods is not
sufficient, unless it holds the proxy in a field

```java
public class WindowController {
    private final ObjCObject proxy = Rococoa.proxy(this);
}
```

Some examples where this applies are

* Delegates and data sources implemented in Java. These are usually not retained by Cocoa.
* Objects returned from methods implemented in Java, such as those of a data source.
* Observers registered with `NSNotificationCenter`. Remove the observer before giving up the reference.

## Blocks

A block created with `ObjCBlock.create` is kept alive until it is closed and all copies made by Objective-C are
released. Close it as soon as you have passed it to the method, even if it is called later. A block that is never closed
is never reclaimed.

## Buffers

Memory allocated with `com.sun.jna.Memory` is freed when the Java object is garbage collected. Keep a reference if
Objective-C uses it after the method returns.
