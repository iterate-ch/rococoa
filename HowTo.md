# Rococoa How To

The examples use the mappings of `rococoa-foundation` and require an
[autorelease pool](Memory.md#the-autorelease-pool). See the [README](README.md#usage) for how to add Rococoa to your
project, and the [Whistlestop Tour](WhistlestopTour.md) for an introduction.

## Create an Objective-C instance

Use a factory method

```java
NSString string = NSString.stringWithString("Hello");
```

or create an empty instance

```java
NSMutableArray array = NSMutableArray.new_();
```

## Create a Java representation of an Objective-C class

Extend `NSObject` with an abstract class. Add instance methods as abstract methods, and class methods to a nested
interface. See the [Whistlestop Tour](WhistlestopTour.md) for a complete example and [Mappings](README.md#mappings) for
how declarations are mapped.

## Call methods with more than one parameter

Replace the colons in the selector with underscores and omit the last one. The method
`- (void)replaceObjectAtIndex:(NSUInteger)index withObject:(id)anObject` is declared as

```java
public abstract void replaceObjectAtIndex_withObject(NSUInteger index, NSObject anObject);
```

## Call methods that have the name of a Java keyword

Append an underscore, such as in `new_()` or `class_()`.

## Add Java behaviour to Rococoa wrappers

Add a method that is not abstract to your class

```java
public boolean isEmpty() {
    return this.count().intValue() == 0;
}
```

## Cast to another type

A Java cast fails, as the wrapper has the type declared by the method that returned it. Use

```java
NSString string = Rococoa.cast(array.objectAtIndex(new NSUInteger(0)), NSString.class);
```

This does not check the type of the Objective-C object.

## Call a method without a mapping

```java
ID info = Foundation.send(Foundation.getClass("NSProcessInfo"), "processInfo", ID.class);
String name = Foundation.send(info, "processName", String.class);
```

## Pass and return structures

Structures such as `NSRange`, `NSPoint`, `NSSize` and `NSRect` are passed and returned by value

```java
NSRange range = NSString.stringWithString("Hello World").rangeOfString("World");
```

For your own, extend `com.sun.jna.Structure` and implement `Structure.ByValue`.

## Get the error of a method

Pass an `ObjCObjectByReference` for `NSError **`

```java
ObjCObjectByReference error = new ObjCObjectByReference();
NSString content = NSString.CLASS.stringWithContentsOfFile_encoding_error(path,
        new NSUInteger(FoundationConstants.NSUTF8StringEncoding), error);
if (null == content) {
    System.err.println(error.getValueAs(NSError.class).localizedDescription());
}
```

## Implement a delegate or observer in Java

Any Java object with public methods named after the selectors can be used. The class does not need to implement an
interface.

```java
public class Observer {
    // Keep a reference for as long as the observer is registered
    private final ObjCObject proxy = Rococoa.proxy(this);

    public void register() {
        NSNotificationCenter.defaultCenter().addObserver_selector_name_object(
                proxy.id(), Foundation.selector("received:"), "MyNotification", null);
    }

    public void received(NSNotification notification) {
        System.out.println(notification.name());
    }
}
```

See [Memory Management](Memory.md#java-weak-references-and-rococoa-proxies) for why the reference is required.

## Pass a block

Declare a callback with the block as its first parameter, followed by the parameters of the block

```java
public interface EnumerationBlock extends Callback {
    void callback(Pointer block, ID obj, NSUInteger idx, Pointer stop);
}
```

```java
try (ObjCBlock block = ObjCBlock.create((EnumerationBlock) (literal, obj, idx, stop) ->
        System.out.println(idx + ": " + Foundation.toString(obj)))) {
    array.enumerateObjectsUsingBlock(block.id());
}
```

To call a block passed to a method implemented in Java, such as a completion handler, declare the parameter as `ID`

```java
try (ObjCBlock block = ObjCBlock.wrap(completionHandler)) {
    block.invokeVoid();
}
```

## Run on the main thread

AppKit must be called on the main thread. Use `Foundation.runOnMainThread` or `Foundation.callOnMainThread`. These
require a running event loop on the main thread, see [Loading NIBs](NIBLoading.md).

## Call functions

Functions of Foundation are available from `FoundationLibrary`

```java
String directory = FoundationLibrary.INSTANCE.NSTemporaryDirectory();
```

For others, declare a JNA library.

## Manage memory

See [Memory Management](Memory.md).

## See what's going on

Rococoa uses `java.util.logging`. To log all messages sent, set the level of both the logger and the handler in a file
`logging.properties`

```properties
handlers = java.util.logging.ConsoleHandler
java.util.logging.ConsoleHandler.level = ALL
org.rococoa.level = FINEST
```

and run with `-Djava.util.logging.config.file=logging.properties`.

## See more examples

Refer to the tests in [rococoa-cocoa](rococoa/rococoa-cocoa/src/test/java/org/rococoa).

## Get help

See [Contributing](HelpWanted.md).
