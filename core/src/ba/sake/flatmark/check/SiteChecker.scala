package ba.sake.flatmark.check

import ba.sake.flatmark.FlatmarkException
import ba.sake.flatmark.generation.SiteConfigLoader
import org.jsoup.Jsoup
import org.jsoup.nodes.{Document, Element}
import org.jsoup.parser.Parser

import java.net.{URI, URISyntaxException}
import scala.collection.mutable
import scala.jdk.CollectionConverters.*

enum CheckSeverity {
  case Error, Warning
}

enum CheckKind {
  case BrokenLink, MissingAnchor, MissingImage, InvalidUrl, HeadingLevelJump
}

/** One problem found in a generated page.
  *
  * @param file
  *   path of the generated file, relative to `_site`
  * @param line
  *   1-based line in the generated file, when known
  * @param element
  *   short description of the offending element, e.g. `<a href="/missing.html">`
  */
case class CheckIssue(
    severity: CheckSeverity,
    kind: CheckKind,
    file: os.RelPath,
    line: Option[Int],
    element: String,
    message: String
)

case class CheckReport(pagesChecked: Int, issues: Seq[CheckIssue]) {
  def errors: Seq[CheckIssue] = issues.filter(_.severity == CheckSeverity.Error)
  def warnings: Seq[CheckIssue] = issues.filter(_.severity == CheckSeverity.Warning)
  def hasErrors: Boolean = errors.nonEmpty
}

/** Validates a generated site (`_site`) without touching the network:
  *   - internal `<a href>` links must resolve to a generated file, and `#fragment`s must match an element id on the
  *     target page
  *   - internal `<img src>`/`srcset` (and `<picture><source srcset>`) must point to existing files
  *   - headings in the main content should not skip levels (warning only)
  */
object SiteChecker {

  private val HtmlExtensions = Set("html", "htm")

  /** Checks `siteRootFolder/_site`, using the `base_url` from the site configuration. */
  def check(siteRootFolder: os.Path): CheckReport = {
    val siteConfig = SiteConfigLoader.load(siteRootFolder)
    checkOutput(siteRootFolder / "_site", siteConfig.base_url)
  }

  /** Checks an already generated output folder. */
  def checkOutput(outputFolder: os.Path, baseUrl: Option[String]): CheckReport = {
    if !os.isDir(outputFolder) then
      throw FlatmarkException(s"Generated site folder does not exist: ${outputFolder}. Run 'flatmark build' first.")
    val base = BaseUrl.parse(baseUrl)
    val pages = os
      .walk(outputFolder)
      .filter(p => os.isFile(p) && HtmlExtensions.contains(p.ext.toLowerCase))
      .map(_.relativeTo(outputFolder))
      .sortBy(_.toString)
    val checker = PageChecker(outputFolder, base)
    val issues = pages.flatMap(checker.check)
    CheckReport(pages.size, issues)
  }

  /** Formats issues as readable, one-per-line output: `ERROR blog/a.html:12 <a href="..."> message`. */
  def format(report: CheckReport): String = {
    val lines = report.issues.map { issue =>
      val severity = issue.severity match {
        case CheckSeverity.Error   => "ERROR  "
        case CheckSeverity.Warning => "WARNING"
      }
      val location = issue.file.toString + issue.line.map(l => s":${l}").getOrElse("")
      s"${severity} ${location} ${issue.element}: ${issue.message}"
    }
    val summary =
      s"Checked ${report.pagesChecked} page(s): ${report.errors.size} error(s), ${report.warnings.size} warning(s)"
    (lines :+ summary).mkString("\n")
  }

  /* base_url can be absolute (https://example.com/docs) or just a path (/docs) */
  private case class BaseUrl(absolutePrefix: Option[String], path: String)

  private object BaseUrl {
    def parse(baseUrl: Option[String]): BaseUrl = baseUrl.map(_.trim.stripSuffix("/")).filter(_.nonEmpty) match {
      case None      => BaseUrl(None, "")
      case Some(url) =>
        val uri = scala.util.Try(URI(url)).toOption
        val path = uri.flatMap(u => Option(u.getRawPath)).getOrElse("").stripSuffix("/")
        val absolute = uri.exists(_.isAbsolute)
        BaseUrl(Option.when(absolute)(url), path)
    }
  }

  /* where an URL points to, relative to the output folder */
  private enum Target {
    case External
    case SamePage(fragment: String)
    case Internal(sitePath: String, fragment: Option[String]) // sitePath is decoded, starts with "/"
    case Invalid(reason: String)
  }

  private final class PageChecker(outputFolder: os.Path, base: BaseUrl) {
    private val idsCache = mutable.Map.empty[os.RelPath, Set[String]]

    def check(page: os.RelPath): Seq[CheckIssue] = {
      val document = parse(page)
      idsCache.getOrElseUpdate(page, collectIds(document))
      checkLinks(page, document) ++ checkImages(page, document) ++ checkHeadings(page, document)
    }

    private def checkLinks(page: os.RelPath, document: Document): Seq[CheckIssue] =
      document.select("a[href]").asScala.toSeq.flatMap { element =>
        val href = element.attr("href")
        def issue(kind: CheckKind, message: String) =
          CheckIssue(CheckSeverity.Error, kind, page, lineOf(element), s"""<a href="${href}">""", message)
        resolve(page, href) match {
          case Target.External         => None
          case Target.Invalid(reason)  => Some(issue(CheckKind.InvalidUrl, reason))
          case Target.SamePage(anchor) =>
            Option.when(!anchorExists(page, anchor))(issue(CheckKind.MissingAnchor, s"anchor '#${anchor}' not found"))
          case Target.Internal(sitePath, fragment) =>
            findPage(sitePath) match {
              case None =>
                Some(issue(CheckKind.BrokenLink, s"target '${sitePath}' does not exist in the generated site"))
              case Some(target) =>
                fragment.filter(f => isHtml(target) && !anchorExists(target, f)).map { f =>
                  issue(CheckKind.MissingAnchor, s"anchor '#${f}' not found in '${target}'")
                }
            }
        }
      }

    private def checkImages(page: os.RelPath, document: Document): Seq[CheckIssue] = {
      val srcs = document.select("img[src]").asScala.toSeq.map(e => (e, "img", "src", e.attr("src")))
      val srcsets = document.select("img[srcset], picture > source[srcset]").asScala.toSeq.flatMap { e =>
        srcsetUrls(e.attr("srcset")).map(url => (e, e.tagName, "srcset", url))
      }
      (srcs ++ srcsets).flatMap { case (element, tag, attribute, url) =>
        def issue(kind: CheckKind, message: String) =
          CheckIssue(CheckSeverity.Error, kind, page, lineOf(element), s"""<${tag} ${attribute}="${url}">""", message)
        resolve(page, url) match {
          case Target.External | Target.SamePage(_) => None
          case Target.Invalid(reason)               => Some(issue(CheckKind.InvalidUrl, reason))
          case Target.Internal(sitePath, _)         =>
            val file = sitePath.stripPrefix("/")
            Option.when(file.isEmpty || !os.isFile(outputFolder / os.RelPath(file)))(
              issue(CheckKind.MissingImage, s"image '${sitePath}' does not exist in the generated site")
            )
        }
      }
    }

    private def checkHeadings(page: os.RelPath, document: Document): Seq[CheckIssue] = {
      val scope = Option(document.selectFirst("main"))
        .orElse(Option(document.selectFirst("article")))
        .getOrElse(document.body())
      val headings = scope.select("h1, h2, h3, h4, h5, h6").asScala.toSeq
      headings.zip(headings.drop(1)).flatMap { case (previous, current) =>
        val previousLevel = previous.tagName.substring(1).toInt
        val currentLevel = current.tagName.substring(1).toInt
        Option.when(currentLevel > previousLevel + 1)(
          CheckIssue(
            CheckSeverity.Warning,
            CheckKind.HeadingLevelJump,
            page,
            lineOf(current),
            s"<${current.tagName}>${current.ownText.trim}</${current.tagName}>",
            s"heading level jumps from h${previousLevel} to h${currentLevel}"
          )
        )
      }
    }

    /* returns the existing generated file a site path points to */
    private def findPage(sitePath: String): Option[os.RelPath] = {
      val relative = sitePath.stripPrefix("/")
      val candidates =
        if relative.isEmpty || relative.endsWith("/") then Seq(relative + "index.html")
        else Seq(relative, s"${relative}/index.html", s"${relative}.html")
      candidates.map(os.RelPath(_)).find(c => os.isFile(outputFolder / c))
    }

    private def resolve(page: os.RelPath, rawUrl: String): Target = {
      val url = rawUrl.trim
      if url.isEmpty then Target.External // empty href points to the page itself
      else if url.startsWith("//") then Target.External // protocol-relative
      else
        parseUri(url) match {
          case None                        => Target.Invalid(s"malformed URL '${url}'")
          case Some(uri) if uri.isOpaque   => Target.External // mailto:, tel:, javascript: ...
          case Some(uri) if uri.isAbsolute =>
            base.absolutePrefix match {
              case Some(prefix) if isUnder(url, prefix) =>
                fromRootRelative(url.substring(prefix.length), skipBasePath = true)
              case _ => Target.External
            }
          case Some(_) if url.startsWith("/") => fromRootRelative(url, skipBasePath = false)
          case Some(uri) if Option(uri.getRawPath).forall(_.isEmpty) && uri.getRawFragment != null =>
            Target.SamePage(uri.getFragment)
          case Some(uri) =>
            // relative to the current page
            val pageUri = URI(null, null, "/" + page.toString, null)
            val resolved = pageUri.resolve(uri)
            internal(resolved)
        }
    }

    private def fromRootRelative(url: String, skipBasePath: Boolean): Target = {
      val pathUrl = if url.isEmpty || url.startsWith("?") || url.startsWith("#") then "/" + url else url
      if skipBasePath || base.path.isEmpty then parseUri(pathUrl).map(internal).getOrElse(invalid(url))
      else if isUnder(pathUrl, base.path) then
        val stripped = pathUrl.substring(base.path.length)
        val withSlash = if stripped.isEmpty || !stripped.startsWith("/") then "/" + stripped else stripped
        parseUri(withSlash).map(internal).getOrElse(invalid(url))
      else Target.Invalid(s"link points outside base_url path '${base.path}'")
    }

    private def internal(uri: URI): Target = {
      val path = Option(uri.getPath).filter(_.nonEmpty).getOrElse("/")
      val normalized = URI(null, null, path, null).normalize().getPath
      if normalized.startsWith("/..") then Target.Invalid(s"path '${path}' points outside the generated site")
      else Target.Internal(normalized, Option(uri.getFragment).filter(_.nonEmpty))
    }

    private def invalid(url: String) = Target.Invalid(s"malformed URL '${url}'")

    private def isUnder(url: String, prefix: String): Boolean =
      url == prefix || Seq("/", "?", "#").exists(sep => url.startsWith(prefix + sep))

    private def anchorExists(page: os.RelPath, anchor: String): Boolean =
      anchor.isEmpty || anchor.equalsIgnoreCase("top") || idsCache
        .getOrElseUpdate(page, collectIds(parse(page)))
        .contains(anchor)

    private def collectIds(document: Document): Set[String] =
      (document.select("[id]").asScala.map(_.id) ++ document.select("a[name]").asScala.map(_.attr("name"))).toSet

    private def parse(page: os.RelPath): Document =
      Jsoup.parse(os.read(outputFolder / page), "", Parser.htmlParser().setTrackPosition(true))
  }

  private def srcsetUrls(srcset: String): Seq[String] =
    if srcset.trim.startsWith("data:") then Seq.empty // data URIs contain commas, skip them
    else srcset.split(",").toSeq.map(_.trim).filter(_.nonEmpty).map(_.split("\\s+").head)

  private def parseUri(url: String): Option[URI] =
    try Some(URI(url.replace(" ", "%20")))
    catch case _: URISyntaxException => None

  private def isHtml(file: os.RelPath): Boolean = HtmlExtensions.contains(file.ext.toLowerCase)

  private def lineOf(element: Element): Option[Int] =
    Option(element.sourceRange()).filter(_.isTracked).map(_.start().lineNumber())
}
