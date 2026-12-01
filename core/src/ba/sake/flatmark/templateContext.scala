package ba.sake.flatmark

import java.util as ju
import scala.collection.immutable.ListMap
import scala.jdk.CollectionConverters.*

case class TemplateContext(
    site: SiteContext,
    page: PageContext,
    paginator: Option[PaginatorContext] = None
) {
  def toJavaContext: ju.Map[String, Object] =
    Map(
      "site" -> site.toJavaContext,
      "page" -> page.toJavaContext,
      "paginator" -> paginator.map(_.toJavaContext).getOrElse(ju.Collections.emptyMap())
    ).asJava
}

case class SiteContext(
    name: String,
    description: String,
    baseUrl: Option[String],
    langs: Seq[LanguageContext],
    search: SearchContext,
    feed: FeedContext,
    categories: ListMap[String, CategoryContext],
    tags: ListMap[String, TagContext],
    codeHighlight: CodeHighlightContext,
    mathHighlight: MathHighlightContext,
    data: ju.Map[String, Object]
) {
  def toJavaContext: ju.Map[String, Object] =
    Map(
      "name" -> name,
      "description" -> description,
      "base_url" -> baseUrl.orNull, // Use null if baseUrl is None
      "langs" -> langs.map(_.toJavaContext).asJava,
      "search" -> search.toJavaContext,
      "feed" -> feed.toJavaContext,
      "categories" -> categories.map { case (key, value) => key -> value.toJavaContext }.asJava,
      "tags" -> tags.map { case (key, value) => key -> value.toJavaContext }.asJava,
      "code_highlight" -> codeHighlight.toJavaContext,
      "math_highlight" -> mathHighlight.toJavaContext,
      "data" -> data
    ).asJava
}

case class LanguageContext(
    code: String,
    label: String,
    url: String
) {
  def toJavaContext: ju.Map[String, Object] =
    Map(
      "code" -> code,
      "label" -> label,
      "url" -> url
    ).asJava
}

case class SearchContext(
    enabled: Boolean
) {
  def toJavaContext: ju.Map[String, Object] =
    Map("enabled" -> Boolean.box(enabled)).asJava
}

/** Feed URLs. Both URLs are absolute and present only when `enabled` is true. */
case class FeedContext(
    enabled: Boolean,
    atomUrl: Option[String],
    rssUrl: Option[String]
) {
  def toJavaContext: ju.Map[String, Object] =
    Map(
      "enabled" -> Boolean.box(enabled),
      "atom_url" -> atomUrl.orNull,
      "rss_url" -> rssUrl.orNull
    ).asJava
}

object FeedContext {
  val Disabled: FeedContext = FeedContext(enabled = false, None, None)
}

case class CodeHighlightContext(
    enabled: Boolean
) {
  def toJavaContext: ju.Map[String, Object] =
    Map("enabled" -> Boolean.box(enabled)).asJava
}

case class MathHighlightContext(
    enabled: Boolean = true
) {
  def toJavaContext: ju.Map[String, Object] =
    Map("enabled" -> Boolean.box(enabled)).asJava
}

case class CategoryContext(
    label: String,
    description: String,
    items: Seq[PageContext],
    feed: FeedContext = FeedContext.Disabled
) {
  def toJavaContext: ju.Map[String, Object] =
    Map(
      "label" -> label,
      "description" -> description,
      "items" -> items.map(_.toJavaContext).asJava,
      "feed" -> feed.toJavaContext
    ).asJava
}

case class TagContext(
    key: String,
    label: String,
    description: String,
    url: Option[String],
    count: Int, // number of tagged pages; unlike `items`, available on every page
    items: Seq[PageContext]
) {
  def toJavaContext: ju.Map[String, Object] =
    Map(
      "key" -> key,
      "label" -> label,
      "description" -> description,
      "url" -> url.orNull,
      "count" -> Int.box(count),
      "items" -> items.map(_.toJavaContext).asJava
    ).asJava
}

/** A tag reference on a page (`page.tags` entries), without the list of tagged pages. */
case class PageTagContext(
    key: String,
    label: String,
    description: String,
    url: Option[String]
) {
  def toJavaContext: ju.Map[String, Object] =
    Map(
      "key" -> key,
      "label" -> label,
      "description" -> description,
      "url" -> url.orNull
    ).asJava
}

case class PageContext(
    layout: String,
    title: String,
    description: String,
    content: String,
    text: String, // Raw text content, useful for search indexing
    lang: LanguageContext,
    publishDate: Option[java.time.ZonedDateTime],
    rootRelPath: os.RelPath,
    url: String,
    image: Option[String], // Absolute URL when base_url is configured
    imageAlt: String,
    metaTags: String, // Ready-made SEO / social preview tags for <head>
    themeProps: Map[String, Any],
    toc: Seq[TocItemContext],
    publicationStatus: PublicationStatus = PublicationStatus.Published,
    tags: Seq[PageTagContext] = Seq.empty,
    tag: Option[TagContext] = None // Set only on generated tag pages
    // TODO summary: String = "", // Optional summary field
) {
  def toJavaContext: ju.Map[String, Object] =
    Map(
      "layout" -> layout,
      "title" -> title,
      "description" -> description,
      "content" -> content,
      "lang" -> lang.toJavaContext,
      "publish_date" -> publishDate.orNull,
      "rootRelPath" -> rootRelPath.toString,
      "url" -> url,
      "image" -> image.orNull,
      "image_alt" -> imageAlt,
      "meta_tags" -> metaTags,
      "theme_props" -> themeProps.asJava,
      "toc" -> toc.map(_.toJavaContext).asJava,
      "draft" -> Boolean.box(publicationStatus == PublicationStatus.Draft),
      "unpublished" -> Boolean.box(!publicationStatus.isPublished),
      "unpublished_reason" -> publicationStatus.unpublishedReason.orNull,
      "tags" -> tags.map(_.toJavaContext).asJava,
      "tag" -> tag.map(_.toJavaContext).orNull
    ).asJava

  override def toString: String =
    s"PageContext(layout=$layout, title=$title, description=$description, content=${content.take(20)}..., url=$url)"
}

case class PaginatorContext(
    enabled: Boolean,
    currentPage: Int,
    items: Seq[PageContext],
    totalItems: Int,
    pageSize: Int,
    getUrl: Int => String
) {
  private val totalPages =
    if !enabled || pageSize == 0 then 1
    else (totalItems - 1) / pageSize + 1 // Calculate total pages based on total items and page size
  private val hasNext: Boolean = currentPage < totalPages
  private val hasPrev: Boolean = currentPage > 1

  def toJavaContext: ju.Map[String, Object] =
    Map(
      "enabled" -> Boolean.box(enabled),
      "items" -> items.map(_.toJavaContext).asJava,
      "per_page" -> Integer.valueOf(pageSize),
      "total_items" -> Integer.valueOf(totalItems),
      "total_pages" -> Integer.valueOf(totalPages),
      "current" -> Integer.valueOf(currentPage),
      "prev" -> Integer.valueOf(currentPage - 1),
      "next" -> Integer.valueOf(currentPage + 1),
      "has_prev" -> Boolean.box(hasPrev),
      "has_next" -> Boolean.box(hasNext),
      "prev_url" -> getUrl(currentPage - 1),
      "next_url" -> getUrl(currentPage + 1)
    ).asJava
}

case class TocItemContext(
    level: Int,
    title: String,
    url: String,
    children: Seq[TocItemContext]
) {
  def toJavaContext: ju.Map[String, Object] =
    Map(
      "level" -> Integer.valueOf(level),
      "title" -> title,
      "url" -> url,
      "children" -> children.map(_.toJavaContext).asJava
    ).asJava

  override def toString: String =
    ("  " * level) + s"<h${level}>${title}\n" + children.mkString
}
