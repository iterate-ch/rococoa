#  Welcome to Rococoa

Rococoa is a generic Java binding to the Mac Objective-C object system. It 
allows the creation and use of Objective-C objects in Java, and the 
implementation of Objective-C interfaces in Java.

[![Java CI with Maven](https://github.com/iterate-ch/rococoa/actions/workflows/test.yml/badge.svg)](https://github.com/iterate-ch/rococoa/actions/workflows/test.yml)

## Rococoa Acknowledgements
Rococoa owes much to the following people and organisations
  * [JNA](https://github.com/java-native-access/jna) does all the heavy lifting of calling into Cocoa and marshaling parameters. Timothy Wall also added pass struct by value and other extension points to make our life simpler.
  * [Paul Loy](http://www.keteracel.com) was the alpha guinea-pig.
  * Simon Taylor, Gareth Sylvester-Bradley and Dion Crannitch for Objective-C help.
  * Richard Care, Matt Bowers, Andy Collins and Morgan David let it go.
  * [Apple Inc](http://www.apple.com) produced Quicktime, Java on Mac OS, the Cocoa-Java Bridge and Quicktime for Java, then killed at least 2 of them.
If you know Java and Cocoa your name could be on this list! [Get involved!](HelpWanted.md). This project is now maintained by [iterate GmbH](https://iterate.ch/).

## Projects using Rococoa

_Make sure you comply with the GNU Lesser General Public License when releasing an application that uses Rococoa._

  * [Cyberduck](https://github.com/iterate-ch/cyberduck) - Libre file transfer client for macOS and Windows. Command line interface (CLI) for Linux, macOS and Windows.

## Usage
### Maven Artifacts (LGPL)
Maven artifacts are available in a repository hosted on Amazon S3.

1. Use the following Maven configuration in your project POM to reference artifacts
     ```xml
    <repositories>
        <repository>
            <id>maven.cyberduck.io-release</id>
            <url>https://s3.eu-west-1.amazonaws.com/repo.maven.cyberduck.io/releases</url>
            <layout>default</layout>
            <releases>
                <enabled>true</enabled>
            </releases>
            <snapshots>
                <enabled>false</enabled>
            </snapshots>
        </repository>
    </repositories>
    ```

2. Add the dependencies as follows
    ```
    <dependency>
        <groupId>org.rococoa</groupId>
        <artifactId>rococoa-core</artifactId>
        <version>0.9.1</version>
    </dependency>
    <dependency>
        <groupId>org.rococoa</groupId>
        <artifactId>librococoa</artifactId>
        <version>0.9.1</version>
        <type>dylib</type>
        <scope>runtime</scope>
    </dependency>
    ```

3. Optionally add a backend for faster native calls. Without a backend, all calls go through JNA interface mapping.
    ```
    <dependency>
        <groupId>org.rococoa</groupId>
        <artifactId>rococoa-ffm</artifactId>
        <version>${rococoa.version}</version>
    </dependency>
    ```
    * `rococoa-ffm` binds `objc_msgSend` and Core Foundation functions with the Panama Foreign Function & Memory API. Run with `--enable-native-access=ALL-UNNAMED`.
    * `rococoa-direct` binds them with JNA direct mapping.

    With several backends on the class path, `rococoa-ffm` is preferred. Use the system property `rococoa.msgsend` with `ffm`, `direct` or `jna` to select one explicitly.

4. Optionally add the mappings for Foundation and AppKit.
    ```
    <dependency>
        <groupId>org.rococoa</groupId>
        <artifactId>rococoa-appkit</artifactId>
        <version>${rococoa.version}</version>
    </dependency>
    ```
    * `rococoa-foundation` contains the classes, protocols, enumerations, constants and functions of Foundation in the package `org.rococoa.cocoa.foundation`.
    * `rococoa-appkit` contains those of AppKit in the package `org.rococoa.cocoa.appkit` and depends on `rococoa-foundation`.

    See [Mappings](#mappings) for how Objective-C declarations are mapped.

## Mappings
The Foundation and AppKit mappings are generated from the macOS SDK headers with `rococoa-generator` using libclang
from Xcode. The generated sources are checked in to `src/main/generated` of the `rococoa-foundation` and
`rococoa-appkit` modules. To regenerate after updating Xcode run

```bash
mvn -f rococoa/rococoa-generator/pom.xml compile exec:java
```

Declarations that cannot be mapped are listed in `rococoa/rococoa-generator/target/skipped.txt`. Generated classes
contain only what is declared in the headers. Add variadic methods or overloads with other parameter types by extending
the generated class or its `_Class` interface in your project, for example

```java
public interface NSArrayClass extends NSArray._Class {
    NSArray arrayWithObjects(NSObject... objects);
}
NSArray array = Rococoa.createClass("NSArray", NSArrayClass.class).arrayWithObjects(a, b);
```

Calls are made on the calling thread. Use `Foundation.runOnMainThread` or `Foundation.callOnMainThread` for APIs
that must be called on the main thread such as AppKit.

* Classes are mapped to abstract classes with a nested `_Class` interface for class methods available from the static
  field `CLASS`. Methods returning `instancetype` are redeclared in subclasses with a covariant return type.
* Protocols are mapped to interfaces. A protocol with the same name as a class gets the suffix `Protocol`.
* Categories are merged into the class when declared in the same framework. Categories of AppKit on Foundation classes
  are mapped to subclasses named after the category such as `NSStringDrawing` to use with `Rococoa.cast`.
* Properties are mapped to a getter and a setter for writable properties.
* The Java method name is the selector with colons replaced by underscores such as `setValue_forKey`. A trailing
  underscore is appended to Java keywords such as `new_`.
* Named enumerations are mapped to a class with constants such as `NSStringCompareOptions`. Anonymous enumerations,
  constants and global variables are available from `FoundationConstants` and `AppKitConstants`.
* Functions are available from the JNA libraries `FoundationLibrary` and `AppKitLibrary`.
* `NSString *` is mapped to `String` except for global variables. `id` is mapped to `ID` for parameters and to
  `NSObject` for return values. Blocks are mapped to `ID`, use `ObjCBlock` to implement them. `char *` and other
  pointers are mapped to `Pointer`, out parameters for objects to `ObjCObjectByReference`.
* Parameters such as `NSUInteger *` are mapped to `Pointer` unless listed in
  [single-values.txt](rococoa/rococoa-generator/src/main/resources/org/rococoa/generator/single-values.txt) as reviewed
  to take the address of a single value, which are mapped to a type such as `NSUIntegerByReference`. For buffers and
  arrays pass a `Memory` large enough for all elements. After updating Xcode review new entries in
  `rococoa-generator/target/pointer-parameters.txt`.
* Availability is documented with `@since` and deprecations are annotated with `@Deprecated`.

## Documentation
 * [Building](Building.md)
 * [How To](HowTo.md)
 * [Take the Whistlestop Tour](WhistlestopTour.md)
 * [Limitations](Limitations.md)
 * [Memory](Memory.md)
 * [NIBLoading](NIBLoading.md)
 * [ObjcMsgSend](ObjcMsgSend.md)
 * [Help Wanted](HelpWanted.md)
 * [How To](HowTo.md)
