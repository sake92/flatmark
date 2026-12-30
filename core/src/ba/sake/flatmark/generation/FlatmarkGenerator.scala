package ba.sake.flatmark.generation

import ba.sake.flatmark.*
import ba.sake.flatmark.markdown.FlatmarkMarkdownRenderer
import ba.sake.flatmark.search.SearchEntry
import ba.sake.flatmark.ssr.{FlatmarkSsr, WebDriverHolder}
import ba.sake.flatmark.templates.FlatmarkTemplateHandler
import ba.sake.tupson.{JsonRW, toJson}
import org.slf4j.LoggerFactory

import java.net.URLClassLoader
import java.time.Clock
import scala.util.control.NonFatal

/** @param mode
  *   `Build` leaves unpublished pages out, `Preview` (used by `serve`) renders and marks them.
  * @param clock
  *   source of "now" for deciding whether a `publish_date` is in the future
  * @param baseUrlOverride
  *   replaces the configured `base_url`; `serve` passes its own address, so the preview links to itself instead of to
  *   the production site
  */
final class FlatmarkGenerator(
    ssrServerUrl: String,
    webDriverHolder: WebDriverHolder,
    updateTheme: Boolean,
    mode: GenerationMode,
    clock: Clock = Clock.systemUTC(),
    baseUrlOverride: Option[String] = None
) {
  private val logger = LoggerFactory.getLogger(getClass.getName)

  def generate(siteRootFolder: os.Path, useCache: Boolean): Boolean =
    tryGenerate(siteRootFolder, useCache).isRight

  /** Like [[generate]], but returns the error message on failure. The error is logged too. */
  def tryGenerate(siteRootFolder: os.Path, useCache: Boolean): Either[String, Unit] =
    try Right(generateOrThrow(siteRootFolder, useCache))
    catch {
      // expected problems (broken templates, bad front matter...) are reported without a stack trace
      case e: FlatmarkException =>
        logger.error(s"Site generation failed:\n${e.getMessage}")
        logger.debug("Stack trace", e)
        Left(e.getMessage)
      case NonFatal(e) =>
        logger.error("Error during site generation", e)
        Left(s"Unexpected error, see the terminal for details:\n${e}")
    }

  private[flatmark] def generateOrThrow(siteRootFolder: os.Path, useCache: Boolean): Unit = {
    FlatmarkGenerator.siteFolderProblem(siteRootFolder).foreach(problem => throw FlatmarkException(problem))

    val loadedSiteConfig = SiteConfigLoader.load(siteRootFolder)
    val siteConfig = baseUrlOverride.fold(loadedSiteConfig)(url => loadedSiteConfig.copy(base_url = Some(url)))
    val sources = SiteSourceLoader.load(siteRootFolder)
    val plan = SitePlanner.plan(sources, siteConfig, mode, clock.instant())
    logUnpublished(sources.contentFolder, plan)

    val cacheFolder = siteRootFolder / ".flatmark-cache"
    val themeFolder = Option.when(siteConfig.theme.enabled)(
      ThemeResolver.resolve(
        siteConfig.theme.source,
        siteRootFolder / "_themes",
        cacheFolder / "themes",
        updateTheme
      )
    )
    val fileCache = FileCache(cacheFolder, useCache)
    val markdownRenderer = FlatmarkMarkdownRenderer(
      CachingFlatmarkSsr(FlatmarkSsr(ssrServerUrl, webDriverHolder), fileCache)
    )
    val templateClassLoader = new URLClassLoader(
      (Array(siteRootFolder / "_i18n") ++ themeFolder.map(_ / "_i18n").toArray).map(_.toIO.toURI.toURL),
      Thread.currentThread.getContextClassLoader
    )

    def hasLayout(name: String): Boolean = {
      val layout = os.RelPath(s"_layouts/${name}")
      os.exists(siteRootFolder / layout) || themeFolder.exists(folder => os.exists(folder / layout))
    }
    val tagPagesEnabled = hasLayout("tag.html")

    try
      TransactionalSiteOutput.publish(siteRootFolder, mode.outputFolderName) { outputFolder =>
        val templateHandler =
          FlatmarkTemplateHandler(templateClassLoader, siteRootFolder, themeFolder, markdownRenderer)
        val renderer = PageRenderer(
          siteConfig,
          sources.contentFolder,
          outputFolder,
          markdownRenderer,
          templateHandler,
          sources.dataYamls,
          plan,
          tagPagesEnabled
        )
        val assets = AssetPublisher(siteRootFolder, outputFolder, themeFolder)

        assets.publishThemeStatic()
        assets.compileSass()

        val contentResults = plan.contentFiles.flatMap { file =>
          val route = plan.route(file)
          renderer.render(
            file,
            plan.pageConfig(file),
            plan.publicationStatus(file),
            route.language,
            plan.languageRoutes(file),
            paginateItems = None,
            plan.listings(route.language, tagPagesEnabled)
          )
        }

        val contentByLanguageAndCategory = plan.contentByLanguageAndCategory(contentResults)
        val contentByLanguageAndTag = plan.contentByLanguageAndTag(contentResults)
        val listingsByLanguage =
          plan.listingsByLanguage(contentByLanguageAndCategory, contentByLanguageAndTag, tagPagesEnabled)
        val indexResults = plan.indexFiles.flatMap { file =>
          val route = plan.route(file)
          renderer.render(
            file,
            plan.pageConfig(file),
            plan.publicationStatus(file),
            route.language,
            plan.languageRoutes(file),
            paginateItems = Some(plan.itemsForIndex(file, contentByLanguageAndCategory)),
            listingsByLanguage(route.language.toLanguageTag)
          )
        }

        // generated tag pages; a content file at the same path takes precedence
        if tagPagesEnabled then
          plan.usedLanguages.foreach { language =>
            val listings = listingsByLanguage(language.toLanguageTag)
            listings.tags.values.filter(_.items.nonEmpty).foreach { tag =>
              val path = plan.tagPath(language, tag.key)
              if !os.exists(outputFolder / path) then
                renderer.renderTagPage(path, language, plan.tagLanguageRoutes(tag.key), tag, listings)
            }
          }
        if hasLayout("tags.html") then
          plan.usedLanguages.filter(plan.hasTaggedContent).foreach { language =>
            val path = plan.tagsIndexPath(language)
            if !os.exists(outputFolder / path) then
              renderer.renderTagsIndexPage(
                path,
                plan.tagsIndexUrl(language),
                language,
                plan.tagsIndexLanguageRoutes,
                listingsByLanguage(language.toLanguageTag)
              )
          }

        assets.publishSiteStatic()
        FeedGenerator(siteConfig, outputFolder).generate(
          plan.usedLanguages,
          contentByLanguageAndCategory,
          listingsByLanguage
        )
        if siteConfig.search.enabled then {
          if hasLayout("search-results.html") && !os.exists(outputFolder / "search/results.html") then
            renderer.renderSearchPage(listingsByLanguage(siteConfig.lang.toLanguageTag))

          val entries = (contentResults ++ indexResults).map { result =>
            SearchEntry(title = result.page.title, url = result.page.url, text = result.page.text)
          }
          os.write.over(outputFolder / "search/entries.json", entries.toJson(), createFolders = true)
        }
      }
    finally templateClassLoader.close()
  }

  private def logUnpublished(contentFolder: os.Path, plan: SitePlan): Unit = {
    def describe(files: Seq[os.Path]): String =
      files
        .map { file =>
          s"  - ${file.relativeTo(contentFolder)} (${plan.publicationStatus(file).unpublishedReason.getOrElse("")})"
        }
        .mkString("\n")
    if plan.excludedFiles.nonEmpty then
      logger.info(s"Skipping ${plan.excludedFiles.size} unpublished page(s):\n${describe(plan.excludedFiles)}")
    val included = plan.includedUnpublishedFiles
    if included.nonEmpty then
      logger.warn(
        s"Preview includes ${included.size} unpublished page(s), they will NOT be part of `flatmark build`:\n" +
          describe(included)
      )
  }
}

object FlatmarkGenerator {

  /** Why `siteRootFolder` can't be a Flatmark site, e.g. because of a mistyped path. None if it looks fine. */
  def siteFolderProblem(siteRootFolder: os.Path): Option[String] = {
    val contentFolder = siteRootFolder / "content"
    if !os.exists(siteRootFolder) then Some(s"Site folder does not exist: ${siteRootFolder}")
    else if !os.isDir(siteRootFolder) then Some(s"Not a folder: ${siteRootFolder}")
    else if !os.exists(contentFolder) then
      Some(
        s"No 'content/' folder in ${siteRootFolder}, so it is not a Flatmark site. " +
          "Pass the site's folder with --input, or create a new site with 'flatmark init'."
      )
    else if !os.isDir(contentFolder) then Some(s"Not a folder: ${contentFolder}")
    else None
  }
}
