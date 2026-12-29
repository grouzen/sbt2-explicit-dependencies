## 1. Shared logic

- [x] 1.1 Replace `isCompileDependency` with exact configuration names (`configNames`) and `CheckedConfig` predicates.
- [x] 1.2 `Logic.declared` takes the predicate; `Logic.unused` names its parameter for the libraries the code must use.
- [x] 1.3 MUnit tests: no configuration, mappings, prefix names, Main and Test predicates.

## 2. Plugin wiring

- [x] 2.1 sbt 2: `checks(checked)` for Compile (unscoped) and `inConfig(Test)`; filters unscoped only.
- [x] 2.2 sbt 1: the same wiring.
- [x] 2.3 Skip `config / internalDependencyClasspath` entries before classification in both variants.
- [x] 2.4 Key descriptions name Compile and Test.

## 3. Verification and docs

- [x] 3.1 Scripted fixture `basic/test-scope`.
- [x] 3.2 README: the Test checks and filter fallback.
