package ba.sake.flatmark.generation

import java.io.File

class SassSuite extends munit.FunSuite {

  test("non-Windows always uses the plain sass command") {
    assertEquals(AssetPublisher.findSassExecutable("/nowhere", isWindows = false), "sass")
  }

  test("Windows finds npm's sass.cmd and follows PATH order") {
    val npmBin = os.temp.dir(prefix = "npm-")
    val standalone = os.temp.dir(prefix = "dart-sass-")
    os.write(npmBin / "sass.cmd", "")
    os.write(standalone / "sass.bat", "")
    val path = Seq("/nowhere", npmBin.toString, standalone.toString).mkString(File.pathSeparator)

    assertEquals(AssetPublisher.findSassExecutable(path, isWindows = true), (npmBin / "sass.cmd").toString)
  }

  test("Windows prefers sass.exe within the same folder") {
    val folder = os.temp.dir(prefix = "sass-")
    os.write(folder / "sass.bat", "")
    os.write(folder / "sass.exe", "")

    assertEquals(AssetPublisher.findSassExecutable(folder.toString, isWindows = true), (folder / "sass.exe").toString)
  }

  test("Windows falls back to sass.bat when nothing is on PATH") {
    assertEquals(AssetPublisher.findSassExecutable("", isWindows = true), "sass.bat")
  }
}
