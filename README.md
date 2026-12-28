#  Welcome to Rococoa

Rococoa is a generic Java binding to the Mac Objective-C object system. It
allows the creation and use of Objective-C objects in Java, and the
implementation of Objective-C interfaces in Java.

[![Java CI with Maven](https://github.com/iterate-ch/rococoa/actions/workflows/test.yml/badge.svg)](https://github.com/iterate-ch/rococoa/actions/workflows/test.yml)

```java
NSAutoreleasePool pool = NSAutoreleasePool.new_();
try {
    NSMutableArray array = NSMutableArray.arrayWithCapacity(new NSUInteger(1));
    array.addObject(NSString.stringWithString("Hello").id());
    System.out.println(array.description());
}
finally {
    pool.drain();
}
```

## Requirements

* macOS 10.13 or later on Apple silicon (arm64) or Intel (x86_64)
* Java 8 or later. The optional `rococoa-ffm` backend requires Java 25.

## Modules

| Artifact | Description |
| --- | --- |
| `rococoa-core` | Runtime to send messages to Objective-C objects and to implement Objective-C objects and blocks in Java |
| `librococoa` | Native library required by `rococoa-core` (type `dylib`) |
| `rococoa-ffm` | Optional backend using the Java Foreign Function & Memory API |
| `rococoa-direct` | Optional backend using JNA direct mapping |
| `rococoa-foundation` | Mappings for Foundation |
| `rococoa-appkit` | Mappings for AppKit |
| `rococoa-coregraphics` | Mappings for CoreGraphics |
| `rococoa-localauthentication` | Mappings for LocalAuthentication |
| `rococoa-servicemanagement` | Mappings for ServiceManagement |
| `rococoa-usernotifications` | Mappings for UserNotifications |
| `rococoa-security` | Mappings for trust and keychain functions of Security |
| `rococoa-securityinterface` | Mappings for SecurityInterface |
| `rococoa-quicklook` | Mappings for QuickLookUI and QuickLookThumbnailing |
| `rococoa-cocoa` | No classes of its own. Depends on `rococoa-foundation` and `rococoa-appkit` |

`rococoa-foundation` and `rococoa-appkit` are not part of release 0.11.2 and will first be available in 0.11.3. Until then
use the snapshots. In earlier releases `rococoa-cocoa` contains a smaller set of handwritten mappings.

## Usage

### Maven Artifacts

Artifacts are available in a repository hosted on Amazon S3. Refer to the
[releases](https://github.com/iterate-ch/rococoa/releases) for the latest version.

1. Add the repository to your project POM

    ```xml
    <repositories>
        <repository>
            <id>maven.cyberduck.io-release</id>
            <url>https://s3.eu-west-1.amazonaws.com/repo.maven.cyberduck.io/releases</url>
            <releases>
                <enabled>true</enabled>
            </releases>
            <snapshots>
                <enabled>false</enabled>
            </snapshots>
        </repository>
    </repositories>
    ```

    Snapshots of the `master` branch are published to
    `https://s3.eu-west-1.amazonaws.com/repo.maven.cyberduck.io/snapshots`.

    With Gradle, restrict the repository to the group `org.rococoa`, as it returns status 403 for artifacts it does
    not host

    ```kotlin
    repositories {
        mavenCentral()
        maven {
            url = uri("https://s3.eu-west-1.amazonaws.com/repo.maven.cyberduck.io/releases")
            content { includeGroup("org.rococoa") }
        }
    }
    ```

2. Add the dependency. The native library `librococoa` is a transitive dependency.

    ```xml
    <properties>
        <rococoa.version>0.11.2</rococoa.version>
    </properties>

    <dependencies>
        <dependency>
            <groupId>org.rococoa</groupId>
            <artifactId>rococoa-core</artifactId>
            <version>${rococoa.version}</version>
        </dependency>
    </dependencies>
    ```

3. Copy the native library to a directory without the version in its filename

    ```xml
    <plugin>
        <artifactId>maven-dependency-plugin</artifactId>
        <executions>
            <execution>
                <phase>generate-sources</phase>
                <goals>
                    <goal>copy-dependencies</goal>
                </goals>
                <configuration>
                    <includeTypes>dylib</includeTypes>
                    <stripVersion>true</stripVersion>
                    <outputDirectory>${project.build.directory}</outputDirectory>
                </configuration>
            </execution>
        </executions>
    </plugin>
    ```

    and run with the system property `jna.library.path` set to this directory.

4. Optionally add a backend for faster native calls. Without a backend, all calls go through JNA interface mapping.

    ```xml
    <dependency>
        <groupId>org.rococoa</groupId>
        <artifactId>rococoa-ffm</artifactId>
        <version>${rococoa.version}</version>
    </dependency>
    ```
    * `rococoa-ffm` binds `objc_msgSend` and Core Foundation functions with the Panama Foreign Function & Memory API. Run with `--enable-native-access=ALL-UNNAMED`.
    * `rococoa-direct` binds them with JNA direct mapping.

    With several backends on the class path, `rococoa-ffm` is preferred. Use the system property `rococoa.msgsend` with `ffm`, `direct` or `jna` to select one explicitly.

5. Optionally add the mappings for Foundation, AppKit and other frameworks. Each framework is mapped in its own module. Add a dependency for each module used, for example

    ```xml
    <dependency>
        <groupId>org.rococoa</groupId>
        <artifactId>rococoa-appkit</artifactId>
        <version>${rococoa.version}</version>
    </dependency>
    ```
    * `rococoa-foundation` contains the classes, protocols, enumerations, constants and functions of Foundation in the package `org.rococoa.cocoa.foundation`.
    * `rococoa-appkit` contains those of AppKit in the package `org.rococoa.cocoa.appkit` and depends on `rococoa-foundation`.
    * `rococoa-coregraphics` contains the functions, structures, callbacks, enumerations and constants of CoreGraphics in the package `org.rococoa.cocoa.coregraphics` and depends on `rococoa-foundation`.
    * `rococoa-localauthentication` contains the classes, protocols, enumerations and constants of LocalAuthentication in the package `org.rococoa.cocoa.localauthentication` and depends on `rococoa-foundation`.
    * `rococoa-servicemanagement` contains `SMAppService` and the functions, enumerations and constants of ServiceManagement in the package `org.rococoa.cocoa.servicemanagement` and depends on `rococoa-foundation`.
    * `rococoa-usernotifications` contains the classes, protocols, enumerations and constants of UserNotifications in the package `org.rococoa.cocoa.usernotifications` and depends on `rococoa-foundation`.
    * `rococoa-security` contains the functions and constants of Security for trust and keychain in the package `org.rococoa.cocoa.security` and depends on `rococoa-foundation`.
    * `rococoa-securityinterface` contains the classes, enumerations and constants of SecurityInterface in the package `org.rococoa.cocoa.securityinterface` and depends on `rococoa-appkit`.
    * `rococoa-quicklook` contains the classes, protocols, enumerations and constants of QuickLookUI and QuickLookThumbnailing in the package `org.rococoa.cocoa.quicklook` and depends on `rococoa-appkit`.

    See [Mappings](#mappings) for how Objective-C declarations are mapped.

## Mappings
The mappings are generated from the macOS SDK headers with `rococoa-generator` using libclang from Xcode. The generated
sources are checked in to `src/main/generated` of the module for each framework. To regenerate after updating Xcode run

```bash
mvn -f rococoa/rococoa-generator/pom.xml compile exec:java
```

or run the [workflow](.github/workflows/mappings.yml) _Generate Mappings_ with the macOS SDK to use, which opens a pull
request with the changes. For pull requests changing the generator or the mappings, the workflow verifies that the checked in
sources match those generated with the Xcode version in their `MANIFEST.MF`.

Declarations that cannot be mapped are listed in `rococoa/rococoa-generator/target/skipped.txt`. Generated classes
contain only what is declared in the headers. Add variadic methods or overloads with other parameter types by extending
the generated class or its `_Class` interface in your project, for example

```java
public interface NSArrayClass extends NSArray._Class {
    NSArray arrayWithObjects(NSObject... objects);
}
NSArray array = Rococoa.createClass("NSArray", NSArrayClass.class).arrayWithObjects(a, b);
```

Objective-C classes are only available once their framework is loaded. Generated packages are annotated with
`@NativeFramework`, and `Rococoa.createClass` and `Rococoa.create` load the frameworks named when a class is not found.
Types extending a generated class or `_Class` interface use the frameworks of the generated package. For your own
mappings of other frameworks annotate the package in `package-info.java`

```java
@NativeFramework("WebKit")
package com.example.webkit;

import org.rococoa.NativeFramework;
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
  constants and global variables are available from a class named after the framework such as `FoundationConstants`.
* Functions are available from a JNA library named after the framework such as `FoundationLibrary`.
* References of CoreGraphics such as `CGContextRef` are mapped to `Pointer`, `CGPoint`, `CGSize` and `CGRect` to
  `NSPoint`, `NSSize` and `NSRect`. References returned from functions with `Create` or `Copy` in the name are owned by
  the caller and must be released with the function documented. Function pointer types are mapped to JNA callbacks. Keep
  a reference to the implementation as long as it can be called.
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

* [Whistlestop Tour](WhistlestopTour.md) - Map your first Objective-C class
* [How To](HowTo.md) - Recipes for common tasks
* [Memory Management](Memory.md) - Autorelease pools and object ownership. Read this before shipping code.
* [Loading NIBs](NIBLoading.md) - Tutorial for a Cocoa application with a user interface
* [Limitations](Limitations.md)
* [Message Sending](ObjcMsgSend.md) - How `objc_msgSend` is called from Java
* [Building](Building.md)
* [Contributing](HelpWanted.md)

## Projects using Rococoa

* [Cyberduck](https://github.com/iterate-ch/cyberduck) - Libre file transfer client for macOS and Windows. Command line interface (CLI) for Linux, macOS and Windows.

## License

Rococoa is licensed under the [GNU Lesser General Public License](COPYING.LESSER) version 3 or later. _Make sure you
comply with the license when releasing an application that uses Rococoa._

This project is maintained by [iterate GmbH](https://iterate.ch/). See also the [Acknowledgements](Acknowledgements.md).
