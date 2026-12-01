package ba.sake.flatmark.generation

import ba.sake.flatmark.FlatmarkException

import java.net.URI
import scala.util.Try

/** Social preview (Open Graph / Twitter card) helpers. */
private[flatmark] object SocialPreview {

  private val SchemePattern = "^[a-zA-Z][a-zA-Z0-9+.-]*:.*".r

  /** Resolves a page image to a URL suitable for `og:image`.
    *
    *   - absolute (`https://...`) and protocol-relative (`//cdn...`) URLs are kept as they are
    *   - root-relative (`/img/a.png`) URLs are prefixed with `base_url`
    *   - relative (`a.png`) URLs are resolved against `pageUrl`
    *
    * The result is absolute only when `base_url` is configured (or the image already is absolute).
    */
  def resolveImageUrl(image: String, pageUrl: String, baseUrl: Option[String]): String = {
    val trimmed = image.trim
    if SchemePattern.matches(trimmed) || trimmed.startsWith("//") then trimmed
    else if trimmed.startsWith("/") then s"${baseUrl.getOrElse("")}${trimmed}"
    else
      Try(URI.create(pageUrl.replace(" ", "%20")).resolve(trimmed.replace(" ", "%20")).toString)
        .getOrElse(throw FlatmarkException(s"Invalid image URL '${image}' on page '${pageUrl}'"))
  }

  /** Whether the resolved URL can be used as-is by social networks. */
  def isAbsolute(url: String): Boolean = SchemePattern.matches(url) || url.startsWith("//")

  /** Builds `<head>` tags for SEO and social previews. Tags that need an absolute URL (`canonical`, `og:url`) are
    * emitted only when `pageUrl` is absolute, i.e. when `base_url` is configured.
    */
  def metaTags(
      siteName: String,
      title: String,
      description: String,
      pageUrl: String,
      image: Option[String],
      imageAlt: String,
      isArticle: Boolean,
      locale: String
  ): String = {
    val absoluteUrl = Option.when(isAbsolute(pageUrl))(pageUrl)
    val tags = Seq.newBuilder[String]
    absoluteUrl.foreach(url => tags += link("canonical", url))
    tags += property("og:type", if isArticle then "article" else "website")
    tags += property("og:title", title)
    if description.nonEmpty then tags += property("og:description", description)
    absoluteUrl.foreach(url => tags += property("og:url", url))
    if siteName.nonEmpty then tags += property("og:site_name", siteName)
    tags += property("og:locale", locale.replace('-', '_'))
    image.foreach { img =>
      tags += property("og:image", img)
      if imageAlt.nonEmpty then tags += property("og:image:alt", imageAlt)
    }
    tags += name("twitter:card", if image.isDefined then "summary_large_image" else "summary")
    tags += name("twitter:title", title)
    if description.nonEmpty then tags += name("twitter:description", description)
    image.foreach { img =>
      tags += name("twitter:image", img)
      if imageAlt.nonEmpty then tags += name("twitter:image:alt", imageAlt)
    }
    tags.result().mkString("\n")
  }

  private def link(rel: String, href: String) = s"""<link rel="${rel}" href="${escape(href)}">"""
  private def property(key: String, value: String) = s"""<meta property="${key}" content="${escape(value)}">"""
  private def name(key: String, value: String) = s"""<meta name="${key}" content="${escape(value)}">"""

  private def escape(value: String): String =
    value
      .replace("&", "&amp;")
      .replace("\"", "&quot;")
      .replace("<", "&lt;")
      .replace(">", "&gt;")
}
