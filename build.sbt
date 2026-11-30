ThisBuild / scalaVersion := "2.13.10"

lazy val root = (project in file("."))
  .settings(
    name := "rriscv",
    Compile / scalaSource := baseDirectory.value / "src",
    Test / scalaSource    := baseDirectory.value / "test",
    libraryDependencies ++= Seq(
      "edu.berkeley.cs" %% "chisel3"    % "3.6.0",
      "edu.berkeley.cs" %% "chiseltest" % "0.6.0" % "test"
    ),
    scalacOptions ++= Seq("-deprecation", "-feature", "-Xcheckinit"),
    addCompilerPlugin("edu.berkeley.cs" % "chisel3-plugin" % "3.6.0" cross CrossVersion.full)
  )
