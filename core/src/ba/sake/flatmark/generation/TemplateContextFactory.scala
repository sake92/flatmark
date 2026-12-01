package ba.sake.flatmark.generation

import ba.sake.flatmark.*
import org.virtuslab.yaml.{Node, Tag}

import java.util.Locale
import scala.jdk.CollectionConverters.*

private[generation] final class TemplateContextFactory(
    siteConfig: SiteConfig,
    dataYamls: Map[String, Node],
    plan: SitePlan,
    tagPagesEnabled: Boolean
) {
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
    TemplateContext(
      SiteContext(
        siteConfig.name,
        siteConfig.description,
        siteConfig.base_url,
        languageContexts,
        SearchContext(siteConfig.search.enabled),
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
        pageConfig.publish_date.map(_.atZone(siteConfig.timezone.toZoneId)),
        rootRelPath(currentPage),
        getUrl(currentPage),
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
