## Context

`usedDependencies` read `Compile / compile` and `Compile / externalDependencyClasspath`, and
`Logic.isCompileDependency` kept a library when one of its configurations started with compile, provided or
optional. The keys were set once, unscoped.

## Decisions

- **Same keys, scoped to Test.** The plugin adds the four check tasks with `inConfig(Test)`, so they exist in every
  project that enables it. New key names would break the familiar `Test / ...` form and CI scripts.
- **One predicate pair per checked configuration.** `Logic.CheckedConfig` holds the checked sbt configuration,
  `mayUse` (a declared library the code may use; else it is undeclared) and `mustUse` (a declared library the code
  must use; else it is unused), as predicates over the library's configuration names. Main: both are compile, provided or optional. Test: may use
  main or test libraries; must use only test-only libraries. A `compile;test` library used only by main code is
  therefore not reported by the Test check.
- **Exact configuration names.** `configNames` splits on `;`, takes the part before `->`, trims it and lowers it
  with `Locale.ROOT`. No configuration means compile.
- **No Test filters.** The filters are set unscoped only; `Test / ...Filter` delegates to them (through Runtime and
  Compile, so a `Compile / ...Filter` applies too).
- **Internal classpath skipped.** Entries of `config / internalDependencyClasspath` are dropped before
  classification, so the project's own classes and `dependsOn` jars are never treated as libraries. sbt 2 entries
  are converted with `fileConverter`; sbt 1 entries are compared as canonical files.

## Risks / Trade-offs

- With sbt 1.12.14, 2.0.4 and 2.1.1, Zinc did not list internal jars or class directories in `allLibraryDeps` in
  the tested layouts, so the skip is a guard; the scripted fixture checks that no artifact is logged as
  unclassified.
