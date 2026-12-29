/*
 * Copyright 2018-2023 Chris Birchall
 * Copyright 2026 Michael Nedokushev
 * Licensed under the Apache License, Version 2.0.
 * Modified for this independent sbt port by Michael Nedokushev, 2026.
 */
package explicitdeps

import sbt.librarymanagement.{ Binary, Configuration, Configurations, Full, ModuleFilter, ModuleID }
import sbt.util.Logger

import java.util.Locale

object Logic {
  private val compileConfig = Configurations.Compile.name
  private val testConfig    = Configurations.Test.name
  private val mainConfigs   = Set(Configurations.Compile, Configurations.Provided, Configurations.Optional).map(_.name)

  /** A library declared in compile, provided or optional, by its configuration names. */
  private val isMain: Set[String] => Boolean = _.exists(mainConfigs)

  /**
   * The configuration names a library is declared in: `compile;test->test` gives compile and test, none gives compile.
   */
  private[explicitdeps] def configNames(module: ModuleID): Set[String] =
    module.configurations.fold(Set(compileConfig))(
      _.split(";").iterator
        .map(_.split("->").head.trim.toLowerCase(Locale.ROOT))
        .filter(_.nonEmpty)
        .toSet
    )

  /**
   * The sbt configuration whose code is checked, and which declared libraries that code may use (else they are
   * undeclared) and must use (else they are unused), by their configuration names.
   */
  sealed abstract class CheckedConfig(
    val config: Configuration,
    val mayUse: Set[String] => Boolean,
    val mustUse: Set[String] => Boolean
  )

  object CheckedConfig {
    case object Main extends CheckedConfig(Configurations.Compile, isMain, isMain)

    /** Test code may use main and test libraries, but only test-only libraries must be used by it. */
    case object Test
        extends CheckedConfig(
          Configurations.Test,
          names => isMain(names) || names(testConfig),
          names => names(testConfig) && !isMain(names)
        )
  }

  def declared(libraryDeps: Seq[ModuleID], include: Set[String] => Boolean, log: Logger): Set[Dependency] = {
    val result = libraryDeps
      .filter(module => include(configNames(module)))
      .filterNot(isScalaLibrary)
      .map { module =>
        val crossVersion =
          module.crossVersion.isInstanceOf[Binary] || module.crossVersion.isInstanceOf[Full]
        Dependency(module.organization, module.name, module.revision, crossVersion)
      }
      .toSet
    log.debug(s"Declared dependencies:\n${result.mkString("  ", "\n  ", "")}")
    result
  }

  def undeclared(
    project: String,
    used: Set[Dependency],
    declared: Set[Dependency],
    filter: ModuleFilter,
    log: Logger
  ): Set[Dependency] =
    report(
      project,
      used diff declared,
      filter,
      "The project depends on the following libraries for compilation but they are not declared in libraryDependencies",
      "The project explicitly declares all the libraries that it directly depends on for compilation. Good job!",
      log
    )

  def unused(
    project: String,
    used: Set[Dependency],
    required: Set[Dependency],
    filter: ModuleFilter,
    log: Logger
  ): Set[Dependency] =
    report(
      project,
      required diff used,
      filter,
      "The following libraries are declared in libraryDependencies but are not needed for compilation",
      "The project has no unused dependencies declared in libraryDependencies. Good job!",
      log
    )

  private def report(
    project: String,
    candidates: Set[Dependency],
    filter: ModuleFilter,
    problem: String,
    success: String,
    log: Logger
  ): Set[Dependency] = {
    val result = candidates.filter(dep => filter(ModuleID(dep.organization, dep.name, dep.version)))
    if (result.nonEmpty) {
      log.warn(
        s"$project >>> $problem:\n - ${result.toList.sortBy(dep => s"${dep.organization} ${dep.name}").mkString("\n - ")}"
      )
    } else log.info(s"$project >>> $success")
    result
  }

  private def isScalaLibrary(module: ModuleID): Boolean =
    Set("scala-library", "scalajs-library", "scala3-library").contains(module.name)
}
