/*
 * Copyright 2018-2023 Chris Birchall
 * Copyright 2026 Michael Nedokushev
 * Licensed under the Apache License, Version 2.0.
 * Modified for this independent sbt port by Michael Nedokushev, 2026.
 */
package explicitdeps

import sbt.*
import sbt.Keys.*
import sbt.librarymanagement.{ DependencyFilter, ModuleFilter }

object ExplicitDepsPlugin extends AutoPlugin:
  trait Implicits:
    implicit val moduleFilterRemoveValue: Remove.Value[ModuleFilter, ModuleFilter] =
      new Remove.Value[ModuleFilter, ModuleFilter]:
        override def removeValue(a: ModuleFilter, b: ModuleFilter): ModuleFilter = a - b

  object autoImport extends Implicits:
    val undeclaredCompileDependencies       =
      taskKey[Set[Dependency]]("Find libraries used but not directly declared (by Compile code, or Test code in Test).")
    val undeclaredCompileDependenciesTest   =
      taskKey[Unit]("Fail when libraries are used but not directly declared (by Compile code, or Test code in Test).")
    val undeclaredCompileDependenciesFilter = settingKey[ModuleFilter]("Filter undeclared dependencies.")
    val unusedCompileDependencies           =
      taskKey[Set[Dependency]](
        "Find declared libraries not used by Compile code (or, in Test, test-only ones not used by Test code)."
      )
    val unusedCompileDependenciesTest       =
      taskKey[Unit]("Fail when declared libraries are unused (Compile ones, or in Test, test-only ones).")
    val unusedCompileDependenciesFilter     = settingKey[ModuleFilter]("Filter unused dependencies.")

  import autoImport.*
  override def trigger                               = allRequirements
  override def requires                              = plugins.IvyPlugin
  override lazy val projectSettings: Seq[Setting[?]] =
    Seq(
      undeclaredCompileDependenciesFilter := DependencyFilter.moduleFilter(),
      unusedCompileDependenciesFilter     := DependencyFilter.moduleFilter()
    ) ++ checks(Logic.CheckedConfig.Main) ++ inConfig(Test)(checks(Logic.CheckedConfig.Test))

  /**
   * The checks of the code in `checked.config`. The filters are not set here: `Test / ...Filter` falls back to the
   * unscoped ones.
   */
  private def checks(checked: Logic.CheckedConfig): Seq[Setting[?]] = Seq(
    undeclaredCompileDependencies     := Def.uncached {
      val log = streams.value.log
      Logic.undeclared(
        name.value,
        usedDependencies(checked.config).value,
        Logic.declared(libraryDependencies.value, checked.mayUse, log),
        undeclaredCompileDependenciesFilter.value,
        log
      )
    },
    undeclaredCompileDependenciesTest := Def.uncached {
      if undeclaredCompileDependencies.value.nonEmpty then throw UndeclaredCompileDependenciesException
    },
    unusedCompileDependencies         := Def.uncached {
      val log = streams.value.log
      Logic.unused(
        name.value,
        usedDependencies(checked.config).value,
        Logic.declared(libraryDependencies.value, checked.mustUse, log),
        unusedCompileDependenciesFilter.value,
        log
      )
    },
    unusedCompileDependenciesTest     := Def.uncached {
      if unusedCompileDependencies.value.nonEmpty then throw UnusedCompileDependenciesException
    }
  )

  private def usedDependencies(config: Configuration) = Def.task {
    val log           = streams.value.log
    val converter     = fileConverter.value
    val analysis      = (config / compile).value.asInstanceOf[sbt.internal.inc.Analysis]
    val scala         = explicitdeps.ScalaVersion(scalaBinaryVersion.value, scalaVersion.value)
    val modulesByPath = (config / externalDependencyClasspath).value.flatMap { entry =>
      entry
        .get(moduleIDStr)
        .map(Classpaths.moduleIdJsonKeyFormat.read)
        .map(module => converter.toPath(entry.data).normalize -> module)
    }.toMap
    // Own classes and dependsOn projects (jars with exportJars) are not libraries.
    val internalPaths =
      (config / internalDependencyClasspath).value.map(entry => converter.toPath(entry.data).normalize).toSet

    analysis.relations.allLibraryDeps
      .map(ref => converter.toPath(ref).normalize)
      .filterNot(internalPaths)
      .flatMap { path =>
        modulesByPath.get(path).map(module => dependencyFromModule(module, scala)) match
          case some @ Some(_) => some
          case None           =>
            val recovered = BoringStuff.jarFileToDependency(scala, log)(path.toFile)
            recovered.foreach(_ =>
              log.warn(
                s"Recovered module metadata from cache files for unmatched artifact: ${path.toFile.getAbsolutePath}"
              )
            )
            recovered.orElse {
              log.warn(s"Could not classify used compile artifact: $path")
              None
            }
      }
      .filterNot(dep => Set("scala-library", "scalajs-library", "scala3-library").contains(dep.name))
      .toSet
  }

  private def dependencyFromModule(
    module: sbt.librarymanagement.ModuleID,
    scala: explicitdeps.ScalaVersion
  ): Dependency =
    val binarySuffix = s"_${scala.binary}"
    val fullSuffix   = s"_${scala.full}"
    if module.name.endsWith(binarySuffix) then
      Dependency(module.organization, module.name.stripSuffix(binarySuffix), module.revision, true)
    else if module.name.endsWith(fullSuffix) then
      Dependency(module.organization, module.name.stripSuffix(fullSuffix), module.revision, true)
    else
      Dependency(
        module.organization,
        module.name,
        module.revision,
        module.crossVersion.isInstanceOf[sbt.librarymanagement.Binary | sbt.librarymanagement.Full]
      )
