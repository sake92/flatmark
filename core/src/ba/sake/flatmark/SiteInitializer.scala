package ba.sake.flatmark

/** Scaffolds the minimal files needed for a working Flatmark site. */
object SiteInitializer {

  /** Folders that may already exist in the target, e.g. after `git init`. */
  private val IgnoredExistingEntries = Set(".git")

  /** Writes a new site into `siteRoot`, creating it if needed.
    * @return
    *   the written files, or an error when `siteRoot` is a file or a non-empty folder
    */
  def init(siteRoot: os.Path): Either[String, Seq[os.Path]] =
    if os.exists(siteRoot) && !os.isDir(siteRoot) then Left(s"${siteRoot} is a file, not a folder.")
    else if os.exists(siteRoot) && os.list(siteRoot).exists(p => !IgnoredExistingEntries(p.last)) then
      Left(s"${siteRoot} is not empty. Choose an empty or new folder.")
    else {
      val siteName = siteRoot.last
      val files = Seq(
        siteRoot / "_config.yaml" ->
          s"""name: ${yamlString(siteName)}
             |description: A site built with Flatmark
             |""".stripMargin,
        siteRoot / "content/index.md" ->
          """---
            |title: Home
            |description: Home page
            |---
            |
            |# Hello, Flatmark!
            |
            |Edit `content/index.md` and save to see your changes.
            |""".stripMargin,
        siteRoot / ".gitignore" ->
          """_site/
            |_preview/
            |.flatmark-cache/
            |""".stripMargin
      )
      files.foreach { case (path, content) => os.write(path, content, createFolders = true) }
      Right(files.map(_._1))
    }

  private def yamlString(value: String): String =
    "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
}
