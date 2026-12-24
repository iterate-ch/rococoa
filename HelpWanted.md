# Contributing to Rococoa

## Questions and Issues

* Ask questions in the [discussions](https://github.com/iterate-ch/rococoa/discussions).
* Report defects as an [issue](https://github.com/iterate-ch/rococoa/issues). Include the version of macOS and Java, the
  processor architecture and the backend used (`ffm`, `direct` or `jna`). For crashes attach the `hs_err_pid*.log`
  written by the JVM.

## Pull Requests

Follow [Building](Building.md) to build and test. Tests for pull requests run on arm64 and x86_64 with each of the
backends.

## Mappings

The classes in `rococoa-foundation` and `rococoa-appkit` are generated. Do not edit the files in `src/main/generated`
but change `rococoa-generator` and [regenerate](README.md#mappings).

Contributions are welcome for

* Declarations currently not mapped, listed in `rococoa/rococoa-generator/target/skipped.txt` after running the
  generator.
* Reviewing pointer parameters for
  [single-values.txt](rococoa/rococoa-generator/src/main/resources/org/rococoa/generator/single-values.txt).
* Mappings for other frameworks.
