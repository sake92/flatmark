package ba.sake.flatmark.generation

import ba.sake.flatmark.{FeedContext, SiteConfig}

import java.net.URI
import java.util.Locale
import scala.util.Try

/** Feed output locations.
  *
  * A feed lives in the folder of the section it describes, mirroring the content layout:
  *   - default language: `/feed.xml` (Atom) and `/rss.xml` (RSS)
  *   - other languages: `/<lang>/feed.xml` and `/<lang>/rss.xml`
  *   - categories: `/<category>/feed.xml` and `/<lang>/<category>/feed.xml` (plus `rss.xml`)
  */
private[generation] object FeedRoutes {
  val AtomFileName = "feed.xml"
  val RssFileName = "rss.xml"

  /** The base URL when it is an absolute http(s) URL, which feeds require. */
  def absoluteBaseUrl(siteConfig: SiteConfig): Option[String] =
    siteConfig.base_url.filter { baseUrl =>
      Try(URI(baseUrl)).toOption.exists { uri =>
        uri.isAbsolute && Option(uri.getScheme).exists(s => s == "http" || s == "https") && uri.getHost != null
      }
    }

  def isActive(siteConfig: SiteConfig): Boolean =
    siteConfig.feed.enabled && absoluteBaseUrl(siteConfig).isDefined

  /** Folder of the feed, relative to `_site/`. */
  def folder(siteConfig: SiteConfig, language: Locale, category: Option[String]): os.SubPath = {
    val languageSegment = Option.when(language != siteConfig.lang)(language.toLanguageTag)
    (languageSegment.toSeq ++ category.toSeq).foldLeft(os.sub)(_ / _)
  }

  /** Root-relative URL of the HTML page the feed describes (language home or category index). */
  def homePath(siteConfig: SiteConfig, language: Locale, category: Option[String]): String = {
    val path = folder(siteConfig, language, category).toString
    if path.isEmpty then "/" else s"/${path}"
  }

  def context(siteConfig: SiteConfig, language: Locale, category: Option[String]): FeedContext =
    absoluteBaseUrl(siteConfig) match {
      case Some(baseUrl) if siteConfig.feed.enabled && (category.isEmpty || siteConfig.feed.categories) =>
        val folderPath = folder(siteConfig, language, category)
        FeedContext(
          enabled = true,
          atomUrl = Some(s"${baseUrl}/${folderPath / AtomFileName}"),
          rssUrl = Some(s"${baseUrl}/${folderPath / RssFileName}")
        )
      case _ => FeedContext.Disabled
    }
}
