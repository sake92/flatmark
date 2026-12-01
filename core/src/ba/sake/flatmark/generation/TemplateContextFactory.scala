package ba.sake.flatmark.generation

import ba.sake.flatmark.*
import org.slf4j.LoggerFactory
import org.virtuslab.yaml.{Node, Tag}

import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import scala.jdk.CollectionConverters.*

private[generation] final class TemplateContextFactory(
    siteConfig: SiteConfig,
    dataYamls: Map[String, Node],
    plan: SitePlan,
    tagPagesEnabled: Boolean
) {
  private val logger = LoggerFactory.getLogger(getClass.getName)
  private val warnedMissingBaseUrl = AtomicBoolean(false)

  private def tagUrl(language: Locale, key: String): Option[String] =
    plan.tagUrl(language, key, tagPagesEnabled)

  def create(
      languageRoutes: Seq[(Locale, String)],
      language: Locale,
      pageConfig: PageConfig,
      publicationStatus: PublicationStatus,
      defaultLayout: String,
      rootRelPath: Int => os.RelPath,
      getUrl: Int => String,
      items: Option[Seq[PageContext]],
      currentPage: Int,
      totalItems: Int,
      listings: SiteListings,
      currentTag: Option[TagContext] = None
  ): TemplateContext = {
    val languageContexts = languageRoutes.map { case (locale, url) =>
      LanguageContext(locale.toLanguageTag, locale.getDisplayLanguage(locale), url)
    }
    val currentLanguage = LanguageContext(
      language.toLanguageTag,
      language.getDisplayLanguage(language),
      if siteConfig.lang == language then "/" else s"/${language.toLanguageTag}"
    )
    val data = dataYamls.map { case (key, value) => key -> nodeToJavaContext(value) }.asJava
    val pageUrl = getUrl(currentPage)
    val publishDate = pageConfig.publish_date.map(_.atZone(siteConfig.timezone.toZoneId))
    val (image, imageAlt) = resolveImage(pageConfig, pageUrl)
    val metaTags = SocialPreview.metaTags(
      siteName = siteConfig.name,
      title = pageConfig.title,
      description = if pageConfig.description.nonEmpty then pageConfig.description else siteConfig.description,
      pageUrl = pageUrl,
      image = image,
      imageAlt = imageAlt,
      isArticle = publishDate.isDefined,
      locale = language.toLanguageTag
    )
    TemplateContext(
      SiteContext(
        siteConfig.name,
        siteConfig.description,
        siteConfig.base_url,
        languageContexts,
        SearchContext(siteConfig.search.enabled),
        FeedRoutes.context(siteConfig, language, category = None),
        listings.categories,
        listings.tags,
        CodeHighlightContext(siteConfig.code_highlight.enabled),
        MathHighlightContext(siteConfig.math_highlight.enabled),
        data
      ),
      PageContext(
        pageConfig.layout.getOrElse(defaultLayout),
        pageConfig.title,
        pageConfig.description,
        content = "",
        text = "",
        currentLanguage,
        publishDate,
        rootRelPath(currentPage),
        pageUrl,
        image,
        imageAlt,
        metaTags,
        pageConfig.theme_props,
        toc = Seq.empty,
        publicationStatus,
        tags = pageConfig.tags.map { key =>
          val config = siteConfig.tags.get(key)
          PageTagContext(
            key,
            config.map(_.label).getOrElse(key),
            config.map(_.description).getOrElse(""),
            tagUrl(language, key)
          )
        },
        tag = currentTag
      ),
      items.map(pageItems =>
        PaginatorContext(
          pageConfig.pagination.enabled,
          currentPage,
          pageItems,
          totalItems,
          pageConfig.pagination.per_page,
          getUrl
        )
      )
    )
  }

  /** Page image wins over the site default. The site default is resolved relative to the site root. */
  private def resolveImage(pageConfig: PageConfig, pageUrl: String): (Option[String], String) = {
    val pageImage = pageConfig.image.filterNot(_.isBlank)
    val resolved = pageImage
      .map(img => SocialPreview.resolveImageUrl(img, pageUrl, siteConfig.base_url))
      .orElse(
        siteConfig.image
          .filterNot(_.isBlank)
          .map { img =>
            val rootRelative = if SocialPreview.isAbsolute(img) || img.startsWith("/") then img else s"/${img}"
            SocialPreview.resolveImageUrl(rootRelative, pageUrl, siteConfig.base_url)
          }
      )
    resolved.foreach { url =>
      if !SocialPreview.isAbsolute(url) && warnedMissingBaseUrl.compareAndSet(false, true) then
        logger.warn(
          s"Page image '${url}' is not an absolute URL because base_url is not set. " +
            "Social networks require absolute og:image URLs; set base_url in _config.yaml or FLATMARK_BASE_URL."
        )
    }
    val alt = if pageImage.isDefined then pageConfig.image_alt else siteConfig.image_alt
    (resolved, alt.getOrElse(""))
  }

  private def nodeToJavaContext(node: Node): Object = node match {
    case scalar: Node.ScalarNode =>
      if scalar.tag == Tag.nullTag then null
      else if scalar.tag == Tag.int then Integer.valueOf(scalar.value.toInt)
      else if scalar.tag == Tag.float then Double.box(scalar.value.toDouble)
      else if scalar.tag == Tag.boolean then Boolean.box(scalar.value.toBoolean)
      else scalar.value
    case mapping: Node.MappingNode =>
      mapping.mappings.map { case (key, value) => nodeToJavaContext(key) -> nodeToJavaContext(value) }.asJava
    case sequence: Node.SequenceNode => sequence.nodes.map(nodeToJavaContext).asJava
  }
}
