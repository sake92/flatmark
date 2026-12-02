package ba.sake.flatmark

import java.time.{Instant, LocalDateTime}
import java.util.{Locale, TimeZone}
import scala.collection.immutable.ListMap
import org.virtuslab.yaml.*
import YamlInstances.given

/* * Flatmark configuration classes.
 * These classes are used to parse the YAML front matter in Markdown files and the site configuration.
 */

// use all snake case props!
case class SiteConfig(
    name: String = "My Site",
    description: String = "",
    base_url: Option[String] = None,
    image: Option[String] = None, // Default social preview image, relative to the site root
    image_alt: Option[String] = None,
    lang: Locale = Locale.ENGLISH, // Default language
    timezone: TimeZone = TimeZone.getDefault,
    theme: ThemeConfig = ThemeConfig(),
    search: SearchConfig = SearchConfig(),
    feed: FeedConfig = FeedConfig(),
    categories: ListMap[String, CategoryConfig] = ListMap.empty,
    tags: ListMap[String, TagConfig] = ListMap.empty,
    code_highlight: CodeHighlightConfig = CodeHighlightConfig(),
    math_highlight: MathHighlightConfig = MathHighlightConfig()
) derives YamlCodec

case class ThemeConfig(
    source: String = "https://github.com/sake92/flatmark-themes?branch=main&folder=default",
    enabled: Boolean = true
) derives YamlCodec

case class SearchConfig(
    enabled: Boolean = true
) derives YamlCodec

case class FeedConfig(
    enabled: Boolean = false,
    limit: Int = 20,
    full_content: Boolean = false,
    categories: Boolean = true
) derives YamlCodec

case class CategoryConfig(
    label: String,
    description: String = ""
) derives YamlCodec

case class TagConfig(
    label: String,
    description: String = ""
) derives YamlCodec

case class CodeHighlightConfig(
    enabled: Boolean = true
) derives YamlCodec

case class MathHighlightConfig(
    enabled: Boolean = true
) derives YamlCodec

case class PageConfig(
    layout: Option[String] = None,
    title: String = "Untitled",
    description: String = "",
    publish_date: Option[LocalDateTime] = None,
    draft: Boolean = false,
    image: Option[String] = None, // Social preview image, relative to the page or root-relative
    image_alt: Option[String] = None,
    ext: Option[String] = None,
    tags: List[String] = List.empty,
    pagination: PaginationConfig = PaginationConfig(),
    theme_props: Map[String, String] = Map.empty
) derives YamlCodec

/** Whether a page is published, and if not, why.
  *
  * A page is unpublished when its front matter has `draft: true` (reason "draft"), or when its `publish_date`,
  * interpreted in the site time zone, is later than the generation time (reason "scheduled"). Draft takes precedence.
  */
enum PublicationStatus(val unpublishedReason: Option[String]) {
  case Published extends PublicationStatus(None)
  case Draft extends PublicationStatus(Some("draft"))
  case Scheduled extends PublicationStatus(Some("scheduled"))

  def isPublished: Boolean = this == Published
}

object PublicationStatus {
  def of(pageConfig: PageConfig, timezone: TimeZone, now: Instant): PublicationStatus =
    if pageConfig.draft then Draft
    else if pageConfig.publish_date.exists(_.atZone(timezone.toZoneId).toInstant.isAfter(now)) then Scheduled
    else Published
}

case class PaginationConfig(
    enabled: Boolean = true,
    per_page: Int = 10,
    sort_by: String = "-publish_date"
) derives YamlCodec

// TODO pass in just YAML
private[flatmark] def parseConfig(file: os.Path, mdTemplateRaw: String): PageConfig = {
  val (rawYaml, _) = FrontMatterUtils.extract(mdTemplateRaw)
  if rawYaml.trim.isEmpty then PageConfig()
  else
    rawYaml
      .as[PageConfig]
      .left
      .map { error =>
        throw FlatmarkException(s"Failed to parse YAML front matter in file '$file': ${error.getMessage}")
      }
      .getOrElse(PageConfig())
}
