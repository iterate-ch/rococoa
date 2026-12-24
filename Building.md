# Building Rococoa

## Prerequisites

* macOS with [Xcode](https://developer.apple.com/xcode/). The command line tools are not sufficient, as the native
  library is built with `xcodebuild`.
* JDK 25. All modules other than `rococoa-ffm` and `rococoa-generator` are compiled for Java 8.
* [Maven](https://maven.apache.org) 3

## Build

```bash
git clone https://github.com/iterate-ch/rococoa.git
cd rococoa
```

Build and test all modules with

```bash
mvn verify --file rococoa/pom.xml
```

This builds `librococoa.dylib` as a universal binary for arm64 and x86_64 in `rococoa/rococoa-core/build/Release`. Use
`mvn install` instead to use the artifacts in other projects on your machine.

## Test

Set the system property `rococoa.msgsend` to `ffm`, `direct` or `jna` to run the tests with a specific backend

```bash
mvn verify --file rococoa/pom.xml -Drococoa.msgsend=jna
```

The [workflow](.github/workflows/test.yml) for pull requests runs the tests with all of them on arm64 and x86_64.

## Generate Mappings

The sources of `rococoa-foundation` and `rococoa-appkit` are checked in. Regenerating them is only required after
updating Xcode or changing the generator. See [Mappings](README.md#mappings).

## IntelliJ IDEA

Open `rococoa/pom.xml` as a project. Build once with Maven, as this copies the native libraries to the `target` folder
of the modules. To run tests from the IDE, set the working directory to the module of the test and add the VM options

```
--enable-native-access=ALL-UNNAMED -Djna.library.path=target
```

## Snapshots

Every push to `master` publishes [snapshots](README.md#maven-artifacts).
