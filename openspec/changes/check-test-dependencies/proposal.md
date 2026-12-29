## Why

The plugin checks only the Compile configuration: it reads the Compile analysis and classpath, and it drops every
`% Test` library. Test code can therefore use a transitive library without declaring it, and a `% Test` library
that no test uses is never reported. No setting changes this; scoping the keys to `Test` still reads the Compile
analysis. cb372/sbt-explicit-dependencies#37 asks for the same.

## What Changes

- The four check tasks also exist in the `Test` configuration: `Test / undeclaredCompileDependencies`,
  `Test / undeclaredCompileDependenciesTest`, `Test / unusedCompileDependencies` and
  `Test / unusedCompileDependenciesTest`. They read `Test / compile` and `Test / externalDependencyClasspath`.
- Test undeclared: a library test code uses counts as declared when it is in compile, provided, optional or test.
- Test unused: only test-only libraries are reported (declared in test, not also in compile, provided or optional).
- Configuration names are compared by equality (the part before `->`, trimmed, lower case), not by prefix. A
  library with no configuration is in compile.
- The Test checks have no filters of their own: `Test / ...Filter` falls back to the unscoped filters.
- Entries of `internalDependencyClasspath` (the project's own classes and `dependsOn` projects) are skipped before
  classification, in Compile and in Test.
- The unscoped tasks behave as before.

## Capabilities

### New Capabilities

- None.

### Modified Capabilities

- `sbt2-explicit-dependency-analysis`: adds Test-scoped checks and exact configuration matching.

## Impact

- Both plugin variants (sbt 1 / Scala 2.12 and sbt 2 / Scala 3), the shared `Logic`, unit tests, a new scripted
  fixture `basic/test-scope`, and the README.
- `Logic.declared` takes a configuration predicate; `Logic.isCompileDependency` is removed. `Logic` is not a
  documented public API.
- A configuration such as `compile-internal` no longer counts as compile, because names are compared by equality.
