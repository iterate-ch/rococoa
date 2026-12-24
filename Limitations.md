# Rococoa Limitations

See also the list of [issues](https://github.com/iterate-ch/rococoa/issues).

## Platforms

Only 64-bit macOS on arm64 and x86_64 is supported.

## Objective-C exceptions terminate the JVM

An `NSException` raised by a method called from Java cannot be caught in Java and terminates the process. Check
preconditions before calling, such as the bounds of an array for `objectAtIndex`.

## Objects are released when garbage collected

Objective-C objects are released in the finalizer of the Java wrapper. They are never released when finalization is
disabled in the JVM with `--finalization=disabled`. See [Memory Management](Memory.md).

## Selectors containing underscores

Underscores in the name of a Java method with parameters are replaced with colons. Use `Foundation.send` for selectors
that contain an underscore, such as `_setValue:`.

## Methods implemented in Java

* Methods must be public, and are matched to a selector by name and number of parameters only. Do not overload methods
  with the same number of parameters.
* Methods with parameter or return types that cannot be mapped are not called.

## Blocks

Parameters and return values of a callback implementing a block are not converted. Only use native types such as `ID`,
`Pointer` or `byte` for `BOOL`. See [How To](HowTo.md#pass-a-block).

## Variadic methods

Variadic methods are not part of the generated mappings. See [Mappings](README.md#mappings) for how to add them.
