/* Copyright 2026 Michael Nedokushev. Licensed under Apache-2.0. */
package explicitdeps

import munit.FunSuite
import sbt.librarymanagement.{ CrossVersion, ModuleID }
import sbt.util.Logger

import java.nio.file.Files

class LogicSuite extends FunSuite {
  private val log = Logger.Null

  private def module(name: String, configurations: Option[String]): ModuleID =
    ModuleID("org.example", name, "1.0.0").withConfigurations(configurations)

  private def dependency(name: String): Dependency = Dependency("org.example", name, "1.0.0", false)

  test("declared Scala-cross-versioned module retains its identity") {
    val module = ModuleID("org.typelevel", "cats-core", "2.13.0").cross(CrossVersion.binary)
    assertEquals(
      Logic.declared(Seq(module), Logic.CheckedConfig.Main.mayUse, log),
      Set(Dependency("org.typelevel", "cats-core", "2.13.0", true))
    )
  }

  test("a library with no configuration is in compile") {
    assertEquals(Logic.configNames(module("a", None)), Set("compile"))
  }

  test("each configuration of a library is named without its mapping") {
    assertEquals(Logic.configNames(module("a", Some("compile;test->test"))), Set("compile", "test"))
    assertEquals(Logic.configNames(module("a", Some(" Compile->default(compile) ; Test "))), Set("compile", "test"))
  }

  test("a configuration that only starts with compile is not compile") {
    assertEquals(
      Logic.declared(Seq(module("a", Some("compilefoo"))), Logic.CheckedConfig.Main.mayUse, log),
      Set.empty[Dependency]
    )
  }

  test("main code may and must use compile, provided and optional libraries only") {
    val modules  = Seq(
      module("plain", None),
      module("provided", Some("provided")),
      module("optional", Some("optional")),
      module("test", Some("test")),
      module("runtime", Some("runtime"))
    )
    val expected = Set(dependency("plain"), dependency("provided"), dependency("optional"))
    assertEquals(Logic.declared(modules, Logic.CheckedConfig.Main.mayUse, log), expected)
    assertEquals(Logic.declared(modules, Logic.CheckedConfig.Main.mustUse, log), expected)
  }

  test("test code may use main and test libraries") {
    val modules = Seq(
      module("plain", None),
      module("provided", Some("provided")),
      module("test", Some("test")),
      module("runtime", Some("runtime"))
    )
    assertEquals(
      Logic.declared(modules, Logic.CheckedConfig.Test.mayUse, log),
      Set(dependency("plain"), dependency("provided"), dependency("test"))
    )
  }

  test("test code must use only its test-only libraries") {
    val modules = Seq(
      module("plain", None),
      module("both", Some("compile;test")),
      module("provided-test", Some("provided;test")),
      module("test", Some("test->default"))
    )
    assertEquals(Logic.declared(modules, Logic.CheckedConfig.Test.mustUse, log), Set(dependency("test")))
  }

  test("unmatched artifact has no cache-layout identity when no POM or Ivy metadata exists") {
    val jar = Files.createTempFile("explicitdeps-unknown", ".jar").toFile
    try assertEquals(BoringStuff.jarFileToDependency(ScalaVersion("3", "3.8.4"), log)(jar), None)
    finally jar.delete()
  }
}
