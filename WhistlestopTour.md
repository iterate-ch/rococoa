# Rococoa Whistlestop Tour

This tour maps `NSMutableArray` from scratch to show how mappings work. The
[generated mappings](README.md#mappings) of `rococoa-foundation` already include this class, so you only need to do this
for classes of other frameworks. The tour uses `NSObject`, `NSString` and `NSUInteger` of the generated mappings.

First [add Rococoa to your project](README.md#usage), including `rococoa-foundation`.

**I'm about to gloss over some memory management issues. Please don't ship code based on Rococoa without reading
[Memory Management](Memory.md).**

## Map a class

Create an abstract class named after the Objective-C class, extending `NSObject`

```java
public abstract class NSMutableArray extends NSObject {
}
```

To create an instance in Objective-C, we would call the class method
`+ (instancetype)arrayWithCapacity:(NSUInteger)numItems`. Class methods are declared in a nested interface

```java
public abstract class NSMutableArray extends NSObject {

    public static final _Class CLASS = Rococoa.createClass("NSMutableArray", _Class.class);

    public interface _Class extends NSObject._Class {
        NSMutableArray arrayWithCapacity(NSUInteger numItems);
    }
}
```

The names `_Class` and `CLASS` are just a convention. The method name must be the same as in Objective-C. The types must
have the same size, so use `NSUInteger` and not `int`. The `instancetype` returned is known to be an `NSMutableArray`,
so we may as well say so. `Rococoa.createClass` creates the implementation for the Objective-C class with the given
name.

## Create an instance

Let's create an instance and call the method `- (NSString *)description`, already mapped in `NSObject`

```java
NSAutoreleasePool pool = NSAutoreleasePool.new_();
try {
    NSMutableArray array = NSMutableArray.CLASS.arrayWithCapacity(new NSUInteger(3));
    assertEquals("(\n)", array.description());
}
finally {
    pool.drain();
}
```

It's not much of a description, but you've created an Objective-C object and called a method on it. The autorelease pool
is omitted in the following examples, but always required.

## Add methods

Provided that it is implemented in Objective-C, adding a method is simply a question of declaring it. For
`- (NSUInteger)count` and `- (void)addObject:(id)anObject` add

```java
public abstract NSUInteger count();

public abstract void addObject(NSObject anObject);
```

to `NSMutableArray`. The type `id` is any object, so we use `NSObject`.

```java
NSMutableArray array = NSMutableArray.CLASS.arrayWithCapacity(new NSUInteger(3));
assertEquals(0, array.count().intValue());

array.addObject(NSString.stringWithString("Hello"));
assertEquals(1, array.count().intValue());
assertEquals("(\n    Hello\n)", array.description());
```

## Strings

As passing strings around is pretty fundamental, Rococoa converts between `NSString` and `java.lang.String` for
parameters and return values. Add an overload

```java
public abstract void addObject(String string);
```

and call it with

```java
array.addObject("Goodbye");
assertEquals(2, array.count().intValue());
```

## Return objects

Elements of the array can be of any type, so declare `- (id)objectAtIndex:(NSUInteger)index` as

```java
public abstract NSObject objectAtIndex(NSUInteger index);
```

The method `equals` calls `isEqual:`, so we can compare with an `NSString`

```java
NSObject first = array.objectAtIndex(new NSUInteger(0));
assertEquals(NSString.stringWithString("Hello"), first);
```

To use the methods of `NSString`, convert it with `Rococoa.cast`. A Java cast does not work, as `first` only wraps the
Objective-C object as an `NSObject`.

```java
NSString string = Rococoa.cast(first, NSString.class);
assertEquals("Hello", string.toString());
```

## The complete class

```java
import org.rococoa.Rococoa;
import org.rococoa.cocoa.foundation.NSObject;
import org.rococoa.cocoa.foundation.NSUInteger;

public abstract class NSMutableArray extends NSObject {

    public static final _Class CLASS = Rococoa.createClass("NSMutableArray", _Class.class);

    public interface _Class extends NSObject._Class {
        NSMutableArray arrayWithCapacity(NSUInteger numItems);
    }

    public abstract NSUInteger count();

    public abstract void addObject(NSObject anObject);

    public abstract void addObject(String string);

    public abstract NSObject objectAtIndex(NSUInteger index);
}
```

That's the end of our quick tour. See [How To](HowTo.md) for more.
