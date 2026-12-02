package ba.sake.flatmark.generation

import ba.sake.flatmark.FlatmarkException
import org.slf4j.LoggerFactory

import scala.util.Properties

private[generation] final class AssetPublisher(
    siteRootFolder: os.Path,
    outputFolder: os.Path,
    themeFolder: Option[os.Path]
) {
  private val logger = LoggerFactory.getLogger(getClass.getName)

  def publishThemeStatic(): Unit =
    themeFolder.foreach(folder => copyFolder(folder / "static"))

  def publishSiteStatic(): Unit =
    copyFolder(siteRootFolder / "static")

  def compileSass(): Unit = {
    val sassFolder = siteRootFolder / "_sass"
    if os.exists(sassFolder) then {
      logger.debug("Compiling Sass files to styles/...")
      val executable = AssetPublisher.findSassExecutable(sys.env.getOrElse("PATH", ""), Properties.isWin)
      // relative paths keep Windows drive letters ("C:") out of Sass's "in:out" argument
      val output = outputFolder.relativeTo(siteRootFolder) / "styles"
      val stderr = new StringBuilder
      val result =
        try
          os.call(
            (executable, "--no-source-map", s"_sass:${output}"),
            cwd = siteRootFolder,
            stdout = os.ProcessOutput.Readlines(_ => ()),
            stderr = os.ProcessOutput.Readlines(line => stderr.append(line).append('\n')),
            timeout = 120000,
            check = false
          )
        catch {
          case e: java.io.IOException =>
            throw FlatmarkException(
              s"Could not run the Sass compiler '${executable}', needed because the site has a _sass/ folder. " +
                "Install Dart Sass (https://sass-lang.com/install) and make sure 'sass' is on your PATH.",
              e
            )
        }
      if result.exitCode != 0 then
        throw FlatmarkException(s"Sass compilation failed with exit code ${result.exitCode}:\n${stderr.result()}")
      else if stderr.nonEmpty then logger.warn(s"Sass reported:\n${stderr.result()}")
    }
  }

  private def copyFolder(folder: os.Path): Unit =
    if os.exists(folder) then
      os.walk(folder).foreach { file =>
        if os.isFile(file) then
          os.copy(
            file,
            outputFolder / file.relativeTo(folder),
            replaceExisting = true,
            createFolders = true,
            mergeFolders = true,
            followLinks = false
          )
      }
}

private[generation] object AssetPublisher {

  /** Finds the Sass executable. On Windows, Dart Sass is installed as `sass.exe`, `sass.cmd` (npm) or `sass.bat`
    * (standalone release), and launching it needs the exact file name, so `PATH` is searched in order for each.
    */
  def findSassExecutable(path: String, isWindows: Boolean): String =
    if !isWindows then "sass"
    else {
      val folders = path.split(java.io.File.pathSeparator).toSeq.filter(_.nonEmpty)
      val candidates = for {
        folder <- folders
        name <- Seq("sass.exe", "sass.cmd", "sass.bat")
        file = java.nio.file.Paths.get(folder, name)
        if java.nio.file.Files.isRegularFile(file)
      } yield file.toString
      candidates.headOption.getOrElse("sass.bat")
    }
}
