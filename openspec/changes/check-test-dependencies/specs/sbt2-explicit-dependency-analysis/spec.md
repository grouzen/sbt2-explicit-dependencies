## ADDED Requirements

### Requirement: Check Test dependencies
The plugin SHALL provide `undeclaredCompileDependencies`, `undeclaredCompileDependenciesTest`, `unusedCompileDependencies` and `unusedCompileDependenciesTest` scoped to the `Test` configuration in every project that enables it. The Test-scoped tasks SHALL derive used libraries from the project's Test compiler analysis and Test external classpath. Test code MAY use libraries declared in compile, provided, optional or test without them being reported as undeclared. Only libraries declared in test and not also in compile, provided or optional SHALL be reported as unused by the Test check. The Test-scoped tasks SHALL use the unscoped filters unless a build sets its own.

#### Scenario: Test code uses an undeclared transitive library
- **WHEN** Test source code references a class from a resolved transitive dependency that is not directly declared
- **THEN** `Test / undeclaredCompileDependencies` reports that module and `Test / undeclaredCompileDependenciesTest` fails

#### Scenario: A test-only library is not used
- **WHEN** a library is declared only in the test configuration and Test source code does not use it
- **THEN** `Test / unusedCompileDependencies` reports that module and `Test / unusedCompileDependenciesTest` fails

#### Scenario: A main and test library is used by main code only
- **WHEN** a library is declared as `compile;test` and only Compile source code uses it
- **THEN** neither the Compile nor the Test unused check reports it

#### Scenario: The unscoped filter applies to the Test check
- **WHEN** the unscoped `unusedCompileDependenciesFilter` excludes a module that the Test check would report
- **THEN** `Test / unusedCompileDependenciesTest` succeeds

### Requirement: Skip internal classpath entries
The diagnostics SHALL skip used artifacts that are entries of the checked configuration's internal dependency classpath, such as the project's own classes and jars of projects it depends on, before associating artifacts with module identities.

#### Scenario: Test code uses its own project and a dependsOn project
- **WHEN** Test source code uses classes of its own project and of a `dependsOn` project packaged as jars
- **THEN** the plugin does not log those artifacts as unclassified

## MODIFIED Requirements

### Requirement: Respect dependency scope and filters
The unscoped analysis SHALL consider dependencies relevant to compilation, including compile, provided, and optional declarations, and SHALL exclude test- and runtime-only declarations; the Test-scoped analysis follows "Check Test dependencies". A library with no configuration SHALL be treated as compile. Configuration names SHALL be compared exactly, using the part before `->`, trimmed and lower-cased, so a name that only starts with compile is not compile. Each diagnostic SHALL apply its corresponding configurable module filter before reporting or failing for a module.

#### Scenario: Runtime-only dependency is excluded
- **WHEN** a dependency is declared only in the Runtime configuration
- **THEN** it is not reported as unused by `unusedCompileDependencies`

#### Scenario: Configuration names are compared exactly
- **WHEN** a dependency is declared in a configuration whose name only starts with `compile`
- **THEN** it is not treated as a Compile dependency

#### Scenario: Filter suppresses a diagnostic
- **WHEN** a configured module filter excludes a module otherwise found by a diagnostic
- **THEN** that module is omitted from the task result, output, and failure decision

### Requirement: Diagnose from the compilation result
The diagnostics SHALL derive used external libraries from the sbt analysis of the checked configuration (Compile for the unscoped tasks, Test for the Test-scoped tasks) rather than from the full resolved dependency graph. If a used artifact cannot be associated with a module identity, the plugin SHALL emit a diagnostic log message and continue analysing other artifacts.

#### Scenario: Resolved but unused transitive dependency
- **WHEN** a transitive dependency is resolved but no Compile source uses it
- **THEN** it is not reported as an undeclared dependency

#### Scenario: Artifact identity cannot be recovered
- **WHEN** a used external artifact has no recoverable module identity
- **THEN** the plugin logs that the artifact could not be classified and completes the task for the remaining artifacts
