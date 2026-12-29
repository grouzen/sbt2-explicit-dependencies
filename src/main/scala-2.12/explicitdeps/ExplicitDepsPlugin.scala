/*
 * Copyright 2018-2023 Chris Birchall
 * Copyright 2026 Michael Nedokushev
 * Licensed under the Apache License, Version 2.0.
 * Modified for this independent sbt port by Michael Nedokushev, 2026.
 */
package explicitdeps

import sbt.Keys._
import sbt.librarymanagement.{ DependencyFilter, ModuleFilter }
import sbt.{ ScalaVersion => _, _ }

object ExplicitDepsPlugin extends AutoPlugin {
  trait Implicits {
    implicit val moduleFilterRemoveValue: Remove.Value[ModuleFilter, ModuleFilter] =
      new Remove.Value[ModuleFilter, ModuleFilter] {
        override def removeValue(a: ModuleFilter, b: ModuleFilter): ModuleFilter = a - b
      }
  }

  object autoImport extends Implicits {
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
  }

  import autoImport._
  override def trigger                               = allRequirements
  override def requires                              = plugins.IvyPlugin
  override lazy val projectSettings: Seq[Setting[_]] =
    Seq(
      undeclaredCompileDependenciesFilter := DependencyFilter.moduleFilter(),
      unusedCompileDependenciesFilter     := DependencyFilter.moduleFilter()
    ) ++ checks(Logic.CheckedConfig.Main) ++ inConfig(Test)(checks(Logic.CheckedConfig.Test))

  /**
   * The checks of the code in `checked.config`. The filters are not set here: `Test / ...Filter` falls back to the
   * unscoped ones.
   */
  private def checks(checked: Logic.CheckedConfig): Seq[Setting[_]] = Seq(
    undeclaredCompileDependencies     := {
      val log = streams.value.log
      Logic.undeclared(
        name.value,
        usedDependencies(checked.config).value,
        Logic.declared(libraryDependencies.value, checked.mayUse, log),
        undeclaredCompileDependenciesFilter.value,
        log
      )
    },
    undeclaredCompileDependenciesTest := {
      if (undeclaredCompileDependencies.value.nonEmpty) throw UndeclaredCompileDependenciesException
    },
    unusedCompileDependencies         := {
      val log = streams.value.log
      Logic.unused(
        name.value,
        usedDependencies(checked.config).value,
        Logic.declared(libraryDependencies.value, checked.mustUse, log),
        unusedCompileDependenciesFilter.value,
        log
      )
    },
    unusedCompileDependenciesTest     := {
      if (unusedCompileDependencies.value.nonEmpty) throw UnusedCompileDependenciesException
    }
  )

  private lazy val csrCacheDirectoryValueTask = Def.task {
    val extracted = Project.extract(state.value)
    val settings  = extracted.session.original
    settings.find(_.key.key.label == "csrCacheDirectory").map { setting =>
      setting.init.evaluate(extracted.structure.data).toString
    }
  }

  private def usedDependencies(config: Configuration) = Def.task {
    val log               = streams.value.log
    val scala             = ScalaVersion(scalaBinaryVersion.value, scalaVersion.value)
    val analysis          = (config / compile).value.asInstanceOf[sbt.internal.inc.Analysis]
    val csrCacheDirectory = csrCacheDirectoryValueTask.value
    val baseDirectory     = appConfiguration.value.baseDirectory().getCanonicalFile.toPath.toString
    // Own classes and dependsOn projects (jars with exportJars) are not libraries.
    val internalFiles     = (config / internalDependencyClasspath).value.map(_.data.getCanonicalFile).toSet
    analysis.relations.allLibraryDeps
      .asInstanceOf[Set[AnyRef]]
      .map(ref => toFile(ref, csrCacheDirectory, baseDirectory))
      .filterNot(file => internalFiles(file.getCanonicalFile))
      .flatMap(BoringStuff.jarFileToDependency(scala, log))
      .filterNot(dep => Set("scala-library", "scalajs-library", "scala3-library").contains(dep.name))
  }

  private def toFile(ref: AnyRef, csrCacheDirectory: Option[String], baseDirectory: String): java.io.File =
    if (ref.getClass.getSimpleName.contains("VirtualFile")) {
      val id   = ref.getClass.getMethod("id").invoke(ref).toString
      val path = id
        .replace("${CSR_CACHE}", csrCacheDirectory.getOrElse(""))
        .replace("${BASE}", baseDirectory)
      new java.io.File(path)
    } else ref.asInstanceOf[java.io.File]
}
