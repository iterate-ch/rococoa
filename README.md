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

## Documentation
 * [Building](Building.md)
 * [How To](HowTo.md)
 * [Take the Whistlestop Tour](WhistlestopTour.md)
 * [Limitations](Limitations.md)
 * [Memory](Memory.md)
 * [NIBLoading](NIBLoading.md)
 * [ObjcMsgSend](ObjcMsgSend.md)
 * [Quicktime](Quicktime.md)
 * [Help Wanted](HelpWanted.md)
 * [How To](HowTo.md)
