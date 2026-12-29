ThisBuild / scalaVersion := sys.props("scala.version")

// sbt 1 puts class directories on the classpath without this; sbt 2 exports jars by default.
ThisBuild / exportJars := true

lazy val core = project

lazy val app = project
  .dependsOn(core)
  .settings(
    libraryDependencies ++= Seq(
      // Used by main code only: not an unused test library.
      "org.typelevel" %% "cats-core" % "2.13.0" % "compile;test",
      "org.slf4j"      % "slf4j-api" % "2.0.17" % Test
    )
  )

lazy val root = (project in file(".")).aggregate(core, app)

// Fails when a check logged an artifact it could not classify, such as the project's own classes.
lazy val checkClassified = taskKey[Unit]("Fail when a dependency check could not classify a used artifact.")
checkClassified := {
  val logs = ((ThisBuild / baseDirectory).value ** "*").filter { file =>
    file.isFile && file.getPath.contains("CompileDependencies")
  }.get()
  if (logs.isEmpty) sys.error("No dependency check logs found")
  logs.foreach { file =>
    if (IO.read(file).contains("Could not classify")) sys.error(s"Unclassified artifact logged in $file")
  }
}
