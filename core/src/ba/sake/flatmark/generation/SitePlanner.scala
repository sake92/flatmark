package ba.sake.flatmark.generation

import ba.sake.flatmark.*

import org.slf4j.LoggerFactory

import java.time.{Instant, LocalDateTime, ZoneOffset, ZonedDateTime}
import java.util.Locale
import scala.collection.immutable.ListMap

private[generation] final case class ContentRoute(
    file: os.Path,
    language: Locale,
    logicalPath: String,
    url: String
)

/** Category and tag listings exposed as `site.categories` and `site.tags`. */
private[generation] final case class SiteListings(
    categories: ListMap[String, CategoryContext],
    tags: ListMap[String, TagContext]
)

private[generation] final class SitePlan private[generation] (
    val contentFiles: Seq[os.Path],
    val indexFiles: Seq[os.Path],
    val pageConfigs: Map[os.Path, PageConfig],
    val publicationStatuses: Map[os.Path, PublicationStatus],
    val excludedFiles: Seq[os.Path],
    val usedLanguages: Seq[Locale],
    private val siteConfig: SiteConfig,
    private val translationsLanguageCodes: Set[String],
    private val routesByFile: Map[os.Path, ContentRoute],
    private val routesByLanguageAndLogicalPath: Map[(String, String), ContentRoute]
) {
  def pageConfig(file: os.Path): PageConfig = pageConfigs(file)
  def publicationStatus(file: os.Path): PublicationStatus = publicationStatuses(file)

  /** Unpublished source files that are part of this plan (only in preview mode). */
  def includedUnpublishedFiles: Seq[os.Path] =
    (contentFiles ++ indexFiles).filterNot(publicationStatus(_).isPublished).sorted

  def route(file: os.Path): ContentRoute = routesByFile(file)

  // tags used by non-index content pages, per language tag
  private val usedTagsByLanguage: Map[String, Set[String]] =
    contentFiles.groupMapReduce(file => route(file).language.toLanguageTag)(file => pageConfig(file).tags.toSet)(_ ++ _)

  // number of non-index content pages per (language tag, tag key)
  private val tagCounts: Map[(String, String), Int] =
    contentFiles
      .flatMap(file => pageConfig(file).tags.distinct.map(key => route(file).language.toLanguageTag -> key))
      .groupMapReduce(identity)(_ => 1)(_ + _)

  def tagCount(language: Locale, key: String): Int = tagCounts.getOrElse(language.toLanguageTag -> key, 0)

  def hasTaggedContent(language: Locale): Boolean =
    usedTagsByLanguage.get(language.toLanguageTag).exists(_.nonEmpty)

  def hasTaggedContent(language: Locale, key: String): Boolean =
    usedTagsByLanguage.get(language.toLanguageTag).exists(_.contains(key))

  /** Configured tags in config order, followed by unconfigured tags used in this language, sorted by key. */
  def tagKeys(language: Locale): Seq[String] = {
    val unconfigured =
      usedTagsByLanguage.getOrElse(language.toLanguageTag, Set.empty).filterNot(siteConfig.tags.contains)
    siteConfig.tags.keys.toSeq ++ unconfigured.toSeq.sorted
  }

  def tagPath(language: Locale, key: String): os.RelPath =
    os.RelPath(s"${languagePathPrefix(language)}tags/${key}.html")

  def tagsIndexPath(language: Locale): os.RelPath = os.RelPath(s"${languagePathPrefix(language)}tags/index.html")

  def tagsIndexUrl(language: Locale): String = s"/${languagePathPrefix(language)}tags"

  /** URL of a generated tag page, if one is generated for this language. */
  def tagUrl(language: Locale, key: String, tagPagesEnabled: Boolean): Option[String] =
    Option.when(tagPagesEnabled && hasTaggedContent(language, key))(s"/${tagPath(language, key)}")

  def tagLanguageRoutes(key: String): Seq[(Locale, String)] =
    usedLanguages.map { language =>
      val url = if hasTaggedContent(language, key) then s"/${tagPath(language, key)}" else languageHomeUrl(language)
      language -> url
    }

  def tagsIndexLanguageRoutes: Seq[(Locale, String)] =
    usedLanguages.map { language =>
      language -> (if hasTaggedContent(language) then tagsIndexUrl(language) else languageHomeUrl(language))
    }

  def tagContexts(
      language: Locale,
      tagPagesEnabled: Boolean,
      contentByTag: Map[String, Seq[PageContext]] = Map.empty
  ): ListMap[String, TagContext] =
    ListMap.from(tagKeys(language).map { key =>
      val config = siteConfig.tags.get(key)
      key -> TagContext(
        key,
        config.map(_.label).getOrElse(key),
        config.map(_.description).getOrElse(""),
        tagUrl(language, key, tagPagesEnabled),
        tagCount(language, key),
        contentByTag.getOrElse(key, Seq.empty)
      )
    })

  def listings(language: Locale, tagPagesEnabled: Boolean): SiteListings =
    SiteListings(categoryContexts(language), tagContexts(language, tagPagesEnabled))

  def contentByLanguageAndTag(results: Seq[TemplateContext]): Map[(String, String), Seq[PageContext]] =
    results
      .flatMap(result => result.page.tags.map(tag => (result.page.lang.code -> tag.key) -> result.page))
      .groupMap(_._1)(_._2)
      .view
      .mapValues(items => sortItems(items, "-publish_date"))
      .toMap

  def listingsByLanguage(
      contentByCategory: Map[(String, String), Seq[PageContext]],
      contentByTag: Map[(String, String), Seq[PageContext]],
      tagPagesEnabled: Boolean
  ): Map[String, SiteListings] = {
    val categories = categoryContextsByLanguage(contentByCategory)
    usedLanguages.map { language =>
      val languageTag = language.toLanguageTag
      val tagContent = contentByTag.collect { case ((`languageTag`, tag), pages) => tag -> pages }
      languageTag -> SiteListings(categories(languageTag), tagContexts(language, tagPagesEnabled, tagContent))
    }.toMap
  }

  def languageRoutes(file: os.Path): Seq[(Locale, String)] = {
    val currentRoute = route(file)
    usedLanguages.map { language =>
      val url = routesByLanguageAndLogicalPath
        .get(language.toLanguageTag -> currentRoute.logicalPath)
        .map(_.url)
        .getOrElse(languageHomeUrl(language))
      language -> url
    }
  }

  def categoryContexts(
      language: Locale,
      contentByCategory: Map[String, Seq[PageContext]] = Map.empty
  ): ListMap[String, CategoryContext] =
    siteConfig.categories.flatMap { case (key, config) =>
      Option.when(routesByLanguageAndLogicalPath.contains(language.toLanguageTag -> s"${key}/index")) {
        key -> CategoryContext(
          config.label,
          config.description,
          contentByCategory.getOrElse(key, Seq.empty),
          FeedRoutes.context(siteConfig, language, Some(key))
        )
      }
    }

  def contentByLanguageAndCategory(results: Seq[TemplateContext]): Map[(String, String), Seq[PageContext]] = {
    val empty = (for
      language <- usedLanguages.map(_.toLanguageTag)
      category <- siteConfig.categories.keys
    yield (language, category) -> Seq.empty[PageContext]).toMap

    results.foldLeft(empty) { (content, result) =>
      val segments = result.page.rootRelPath.segments
      val firstSegment = segments.head
      val key =
        if translationsLanguageCodes(firstSegment) then firstSegment -> segments(1)
        else siteConfig.lang.toLanguageTag -> firstSegment
      content.updatedWith(key)(_.map(_.appended(result.page)))
    }
  }

  def categoryContextsByLanguage(
      content: Map[(String, String), Seq[PageContext]]
  ): Map[String, ListMap[String, CategoryContext]] =
    usedLanguages.map { language =>
      val contentByCategory = siteConfig.categories.keys.map { category =>
        category -> content.getOrElse(language.toLanguageTag -> category, Seq.empty)
      }.toMap
      language.toLanguageTag -> categoryContexts(language, contentByCategory)
    }.toMap

  def itemsForIndex(file: os.Path, content: Map[(String, String), Seq[PageContext]]): Seq[PageContext] = {
    val fileRoute = route(file)
    val category = fileRoute.logicalPath.split('/').head
    val key = fileRoute.language.toLanguageTag -> category
    val items = content.getOrElse(
      key,
      content.iterator.collect { case ((language, _), pages) if language == key._1 => pages }.flatten.toSeq
    )
    sortItems(items, pageConfig(file).pagination.sort_by)
  }

  private def sortItems(items: Seq[PageContext], sortBy: String): Seq[PageContext] = {
    val missingDate = LocalDateTime.MIN.atZone(ZoneOffset.UTC)
    sortBy match {
      case "publish_date"  => items.sortBy(_.publishDate.getOrElse(missingDate))
      case "-publish_date" => items.sortBy(_.publishDate.getOrElse(missingDate))(using Ordering[ZonedDateTime].reverse)
      case "title"         => items.sortBy(_.title)
      case "-title"        => items.sortBy(_.title)(using Ordering[String].reverse)
    }
  }

  private def languageHomeUrl(language: Locale): String =
    if siteConfig.lang == language then "/" else s"/${language.toLanguageTag}"

  private def languagePathPrefix(language: Locale): String =
    if siteConfig.lang == language then "" else s"${language.toLanguageTag}/"
}

private[generation] object SitePlanner {
  private val logger = LoggerFactory.getLogger(getClass.getName)
  private val Iso2LanguageCodes = Set(Locale.getISOLanguages*)

  def plan(sources: SiteSources, siteConfig: SiteConfig, mode: GenerationMode, now: Instant): SitePlan = {
    val publicationStatuses = sources.files.map { file =>
      file -> PublicationStatus.of(sources.pageConfigs(file), siteConfig.timezone, now)
    }.toMap
    val (files, excludedFiles) = mode match {
      case GenerationMode.Build   => sources.files.partition(publicationStatuses(_).isPublished)
      case GenerationMode.Preview => (sources.files, Seq.empty)
    }
    val routes =
      files.map(file => contentRoute(sources.contentFolder, file, sources.pageConfigs(file), siteConfig.lang))
    val duplicateRoutes = routes
      .groupBy(route => route.language.toLanguageTag -> route.logicalPath)
      .values
      .filter(_.sizeIs > 1)
      .toSeq
    if duplicateRoutes.nonEmpty then
      throw FlatmarkException(
        s"Multiple content files define the same language and route: ${duplicateRoutes.flatten.map(_.file).mkString(", ")}"
      )

    val translationLanguages = files.iterator
      .map(_.relativeTo(sources.contentFolder).segments)
      .collect { case segments if segments.length > 1 && Iso2LanguageCodes(segments.head) => segments.head }
      .toSet
    val usedLanguages =
      (siteConfig.lang.toLanguageTag :: translationLanguages.toList).distinct.sorted.map(Locale.forLanguageTag)
    val (indexFiles, contentFiles) = files.partition(_.baseName == "index")
    for
      file <- files
      tag <- sources.pageConfigs(file).tags
      if !siteConfig.tags.contains(tag)
    do logger.debug(s"Tag '${tag}' used in '${file}' is not configured in _config.yaml; using the key as its label.")
    new SitePlan(
      contentFiles,
      indexFiles,
      sources.pageConfigs,
      publicationStatuses,
      excludedFiles,
      usedLanguages,
      siteConfig,
      translationLanguages,
      routes.map(route => route.file -> route).toMap,
      routes.map(route => (route.language.toLanguageTag -> route.logicalPath) -> route).toMap
    )
  }

  private def contentRoute(
      contentFolder: os.Path,
      file: os.Path,
      pageConfig: PageConfig,
      defaultLanguage: Locale
  ): ContentRoute = {
    val relativePath = file.relativeTo(contentFolder)
    val isTranslation = relativePath.segments.length > 1 && Iso2LanguageCodes(relativePath.segments.head)
    val language = if isTranslation then Locale.forLanguageTag(relativePath.segments.head) else defaultLanguage
    val logicalSegments =
      (if isTranslation then relativePath.segments.tail else relativePath.segments).init.appended(file.baseName)
    val extension = pageConfig.ext.getOrElse("html")
    val outputSegments = relativePath.segments.init.appended(s"${file.baseName}.${extension}")
    val url =
      if file.baseName == "index" && extension == "html" then {
        val folderUrl = outputSegments.init.mkString("/")
        if folderUrl.isEmpty then "/" else s"/${folderUrl}"
      } else s"/${outputSegments.mkString("/")}"
    ContentRoute(file, language, logicalSegments.mkString("/"), url)
  }
}
