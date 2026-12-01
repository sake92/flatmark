package ba.sake.flatmark.generation

import ba.sake.flatmark.*
import ba.sake.flatmark.feed.Xml
import org.jsoup.Jsoup
import org.slf4j.LoggerFactory

import java.time.format.DateTimeFormatter
import java.time.{Instant, ZonedDateTime}
import java.util.Locale
import scala.collection.immutable.ListMap

/** Writes Atom 1.0 (`feed.xml`) and RSS 2.0 (`rss.xml`) feeds for every language and category. */
private[generation] final class FeedGenerator(siteConfig: SiteConfig, outputFolder: os.Path) {
  private val logger = LoggerFactory.getLogger(getClass.getName)
  private val AtomDate = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.ROOT)
  private val RssDate = DateTimeFormatter.RFC_1123_DATE_TIME
  private val SummaryLength = 300
  private val LinkAttributes = Seq("href", "src", "poster", "cite")

  private case class Feed(
      title: String,
      description: String,
      language: Locale,
      folder: os.SubPath,
      homeUrl: String,
      items: Seq[PageContext]
  )

  def generate(
      languages: Seq[Locale],
      contentByLanguageAndCategory: Map[(String, String), Seq[PageContext]],
      listingsByLanguage: Map[String, SiteListings]
  ): Unit =
    if siteConfig.feed.enabled then
      FeedRoutes.absoluteBaseUrl(siteConfig) match {
        case None =>
          logger.warn(
            "Skipping feed generation: feeds need absolute URLs, set an absolute http(s) 'base_url' in _config.yaml " +
              "or the FLATMARK_BASE_URL environment variable (or set 'feed.enabled: false')."
          )
        case Some(baseUrl) =>
          languages.foreach { language =>
            val languageTag = language.toLanguageTag
            val languageItems = contentByLanguageAndCategory.toSeq.collect {
              case ((itemLanguage, _), pages) if itemLanguage == languageTag => pages
            }.flatten
            write(
              baseUrl,
              Feed(
                title = siteConfig.name,
                description = siteConfig.description,
                language = language,
                folder = FeedRoutes.folder(siteConfig, language, None),
                homeUrl = baseUrl + FeedRoutes.homePath(siteConfig, language, None),
                items = languageItems
              )
            )
            if siteConfig.feed.categories then
              listingsByLanguage.get(languageTag).map(_.categories).getOrElse(ListMap.empty).foreach {
                case (key, category) =>
                  write(
                    baseUrl,
                    Feed(
                      title = s"${siteConfig.name} - ${category.label}",
                      description = category.description,
                      language = language,
                      folder = FeedRoutes.folder(siteConfig, language, Some(key)),
                      homeUrl = baseUrl + FeedRoutes.homePath(siteConfig, language, Some(key)),
                      items = category.items
                    )
                  )
              }
          }
      }

  private def write(baseUrl: String, feed: Feed): Unit = {
    val items = feed.items
      .filter(_.publishDate.isDefined)
      .sortBy(_.publishDate.get.toInstant)(using Ordering[Instant].reverse)
      .take(siteConfig.feed.limit)
    val updated = items.headOption.flatMap(_.publishDate).getOrElse(ZonedDateTime.now(siteConfig.timezone.toZoneId))
    val atomUrl = s"${baseUrl}/${feed.folder / FeedRoutes.AtomFileName}"
    val rssUrl = s"${baseUrl}/${feed.folder / FeedRoutes.RssFileName}"
    writeIfAbsent(feed.folder / FeedRoutes.AtomFileName, Xml.render(atom(feed, items, updated, atomUrl, baseUrl)))
    writeIfAbsent(feed.folder / FeedRoutes.RssFileName, Xml.render(rss(feed, items, updated, rssUrl, baseUrl)))
  }

  private def writeIfAbsent(path: os.SubPath, content: String): Unit = {
    val target = outputFolder / path
    if os.exists(target) then logger.warn(s"Not generating feed '/${path}': the site already provides that file.")
    else os.write(target, content, createFolders = true)
  }

  private def atom(
      feed: Feed,
      items: Seq[PageContext],
      updated: ZonedDateTime,
      selfUrl: String,
      baseUrl: String
  ): Xml = {
    val entries = items.map { item =>
      val date = AtomDate.format(item.publishDate.get)
      Xml.elem("entry")(
        Seq(
          Xml.text("title", item.title),
          Xml.elem("link", "rel" -> "alternate", "type" -> "text/html", "href" -> item.url)(),
          Xml.text("id", item.url),
          Xml.text("published", date),
          Xml.text("updated", date),
          Xml.text("summary", summary(item), "type" -> "text")
        ) ++ Option
          .when(siteConfig.feed.full_content)(
            Xml.text("content", absoluteContent(item, baseUrl), "type" -> "html")
          )
          .toSeq*
      )
    }
    Xml.elem("feed", "xmlns" -> "http://www.w3.org/2005/Atom", "xml:lang" -> feed.language.toLanguageTag)(
      Seq(Xml.text("title", feed.title)) ++
        Option.when(feed.description.nonEmpty)(Xml.text("subtitle", feed.description)).toSeq ++
        Seq(
          Xml.elem("link", "rel" -> "self", "type" -> "application/atom+xml", "href" -> selfUrl)(),
          Xml.elem("link", "rel" -> "alternate", "type" -> "text/html", "href" -> feed.homeUrl)(),
          Xml.text("id", selfUrl),
          Xml.text("updated", AtomDate.format(updated)),
          Xml.elem("author")(Xml.text("name", siteConfig.name)),
          Xml.text("generator", "Flatmark", "uri" -> "https://github.com/sake92/flatmark")
        ) ++ entries*
    )
  }

  private def rss(
      feed: Feed,
      items: Seq[PageContext],
      updated: ZonedDateTime,
      selfUrl: String,
      baseUrl: String
  ): Xml = {
    val rssItems = items.map { item =>
      Xml.elem("item")(
        Seq(
          Xml.text("title", item.title),
          Xml.text("link", item.url),
          Xml.text("guid", item.url, "isPermaLink" -> "true"),
          Xml.text("pubDate", RssDate.format(item.publishDate.get)),
          Xml.text("description", summary(item))
        ) ++ Option
          .when(siteConfig.feed.full_content)(Xml.text("content:encoded", absoluteContent(item, baseUrl)))
          .toSeq*
      )
    }
    Xml.elem(
      "rss",
      "version" -> "2.0",
      "xmlns:atom" -> "http://www.w3.org/2005/Atom",
      "xmlns:content" -> "http://purl.org/rss/1.0/modules/content/"
    )(
      Xml.elem("channel")(
        Seq(
          Xml.text("title", feed.title),
          Xml.text("link", feed.homeUrl),
          Xml.text("description", if feed.description.nonEmpty then feed.description else feed.title),
          Xml.text("language", feed.language.toLanguageTag),
          Xml.text("lastBuildDate", RssDate.format(updated)),
          Xml.text("generator", "Flatmark"),
          Xml.elem("atom:link", "href" -> selfUrl, "rel" -> "self", "type" -> "application/rss+xml")()
        ) ++ rssItems*
      )
    )
  }

  /** Page description, or the start of its plain text when no description is set. */
  private def summary(item: PageContext): String =
    if item.description.trim.nonEmpty then item.description.trim
    else {
      val text = item.text.trim.replaceAll("\\s+", " ")
      if text.length <= SummaryLength then text
      else {
        val cut = text.take(SummaryLength)
        val wordEnd = cut.lastIndexOf(' ')
        (if wordEnd > SummaryLength / 2 then cut.take(wordEnd) else cut) + "…"
      }
    }

  /** Rendered page HTML with root-relative and relative links turned into absolute URLs. */
  private def absoluteContent(item: PageContext, baseUrl: String): String = {
    val document = Jsoup.parseBodyFragment(item.content, item.url)
    LinkAttributes.foreach { attribute =>
      document.select(s"[${attribute}]").forEach { element =>
        val value = element.attr(attribute)
        if value.startsWith("/") && !value.startsWith("//") then element.attr(attribute, baseUrl + value)
        else {
          val absolute = element.absUrl(attribute)
          if absolute.nonEmpty then element.attr(attribute, absolute)
        }
      }
    }
    document.body.html
  }
}
