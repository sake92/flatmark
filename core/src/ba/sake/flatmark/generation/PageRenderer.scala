package ba.sake.flatmark.generation

import ba.sake.flatmark.*
import ba.sake.flatmark.markdown.FlatmarkMarkdownRenderer
import ba.sake.flatmark.templates.FlatmarkTemplateHandler
import org.jsoup.Jsoup
import org.slf4j.LoggerFactory
import org.virtuslab.yaml.Node

import java.util.Locale

private[generation] final class PageRenderer(
    siteConfig: SiteConfig,
    contentFolder: os.Path,
    outputFolder: os.Path,
    markdownRenderer: FlatmarkMarkdownRenderer,
    templateHandler: FlatmarkTemplateHandler,
    dataYamls: Map[String, Node],
    plan: SitePlan,
    tagPagesEnabled: Boolean
) {
  private val logger = LoggerFactory.getLogger(getClass.getName)
  private val UrlAttributes = Seq("href", "src", "cite", "action", "formaction", "data", "poster", "manifest")
  private val contextFactory = TemplateContextFactory(siteConfig, dataYamls, plan, tagPagesEnabled)

  def renderSearchPage(listings: SiteListings): Unit =
    renderGeneratedPage(
      os.RelPath("search/results.html"),
      "/search/results.html",
      siteConfig.lang,
      Seq(siteConfig.lang -> "/search/results.html"),
      PageConfig(layout = Some("search-results.html"), title = "Search"),
      items = None,
      listings
    )

  def renderTagPage(
      path: os.RelPath,
      language: Locale,
      languageRoutes: Seq[(Locale, String)],
      tag: TagContext,
      listings: SiteListings
  ): Unit =
    renderGeneratedPage(
      path,
      s"/${path}",
      language,
      languageRoutes,
      PageConfig(
        layout = Some("tag.html"),
        title = tag.label,
        description = tag.description,
        pagination = PaginationConfig(enabled = false)
      ),
      items = Some(tag.items),
      listings,
      currentTag = Some(tag)
    )

  def renderTagsIndexPage(
      path: os.RelPath,
      url: String,
      language: Locale,
      languageRoutes: Seq[(Locale, String)],
      listings: SiteListings
  ): Unit =
    renderGeneratedPage(
      path,
      url,
      language,
      languageRoutes,
      PageConfig(layout = Some("tags.html"), title = "Tags"),
      items = None,
      listings
    )

  /** Renders a page that has no source file in `content/`, directly through its layout. */
  private def renderGeneratedPage(
      path: os.RelPath,
      url: String,
      language: Locale,
      languageRoutes: Seq[(Locale, String)],
      pageConfig: PageConfig,
      items: Option[Seq[PageContext]],
      listings: SiteListings,
      currentTag: Option[TagContext] = None
  ): Unit = {
    val context = contextFactory.create(
      languageRoutes,
      language,
      pageConfig,
      PublicationStatus.Published, // generated pages are never drafts
      pageConfig.layout.getOrElse("page.html"),
      _ => path,
      _ => s"${siteConfig.base_url.getOrElse("")}${url}",
      items,
      1,
      items.map(_.size).getOrElse(0),
      listings,
      currentTag
    )
    os.write.over(outputFolder / path, renderLayout(context, language), createFolders = true)
  }

  def render(
      file: os.Path,
      pageConfig: PageConfig,
      publicationStatus: PublicationStatus,
      language: Locale,
      languageRoutes: Seq[(Locale, String)],
      paginateItems: Option[Seq[PageContext]],
      listings: SiteListings
  ): Seq[TemplateContext] = {
    logger.debug(s"Rendering templated file: ${file}")
    val relativePath = file.relativeTo(contentFolder)
    val extension = pageConfig.ext.getOrElse("html")

    paginateItems match {
      case Some(items) if pageConfig.pagination.enabled && items.nonEmpty =>
        items.grouped(pageConfig.pagination.per_page).toSeq.zipWithIndex.map { case (pageItems, index) =>
          renderPage(
            file,
            language,
            languageRoutes,
            pageConfig,
            publicationStatus,
            defaultLayout = "index.html",
            rootRelPath = page => paginatedPath(relativePath, file.baseName, extension, page),
            items = Some(pageItems),
            currentPage = index + 1,
            totalItems = items.size,
            listings
          )
        }
      case Some(items) =>
        Seq(
          renderPage(
            file,
            language,
            languageRoutes,
            pageConfig,
            publicationStatus,
            defaultLayout = "index.html",
            _ => outputPath(relativePath, file.baseName, extension),
            items = Some(items),
            currentPage = 1,
            totalItems = items.size,
            listings
          )
        )
      case None =>
        Seq(
          renderPage(
            file,
            language,
            languageRoutes,
            pageConfig,
            publicationStatus,
            defaultLayout = "page.html",
            _ => outputPath(relativePath, file.baseName, extension),
            items = None,
            currentPage = 1,
            totalItems = 0,
            listings
          )
        )
    }
  }

  private def renderPage(
      file: os.Path,
      language: Locale,
      languageRoutes: Seq[(Locale, String)],
      pageConfig: PageConfig,
      publicationStatus: PublicationStatus,
      defaultLayout: String,
      rootRelPath: Int => os.RelPath,
      items: Option[Seq[PageContext]],
      currentPage: Int,
      totalItems: Int,
      listings: SiteListings
  ): TemplateContext = {
    val baseUrl = siteConfig.base_url.getOrElse("")
    val context = contextFactory.create(
      languageRoutes,
      language,
      pageConfig,
      publicationStatus,
      defaultLayout,
      rootRelPath,
      page => s"${baseUrl}/${rootRelPath(page)}",
      items,
      currentPage,
      totalItems,
      listings
    )
    renderSingle(file, context, language)
  }

  private def renderSingle(file: os.Path, contentContext: TemplateContext, locale: Locale): TemplateContext = {
    val relativePath = file.relativeTo(contentFolder)
    val content = templateHandler.render(relativePath.toString, contentContext.toJavaContext, locale)
    val contentHtml = if file.ext == "md" then markdownRenderer.renderMarkdown(content) else content
    val contentDocument = Jsoup.parse(contentHtml)
    val toc = HeadingHierarchyExtractor.extract(contentDocument).map(toTocItem)
    val layoutContext = contentContext.copy(
      page = contentContext.page.copy(content = contentHtml, text = contentDocument.text(), toc = toc)
    )

    val html =
      try renderLayout(layoutContext, locale)
      catch {
        case e: FlatmarkException =>
          throw FlatmarkException(
            s"${e.getMessage}\n  (layout '${layoutContext.page.layout}' rendering content/${relativePath})",
            e
          )
      }
    os.write.over(outputFolder / layoutContext.page.rootRelPath, html, createFolders = true)
    logger.debug(s"Rendered templated file: ${file}")
    layoutContext
  }

  private def renderLayout(context: TemplateContext, locale: Locale): String = {
    val document = Jsoup.parse(templateHandler.render(context.page.layout, context.toJavaContext, locale))
    context.site.baseUrl.foreach { baseUrl =>
      UrlAttributes.foreach { attribute =>
        // root-relative only: "//host/x" is protocol-relative and already points at another host
        document.select(s"""[${attribute}^="/"]:not([${attribute}^="//"])""").forEach { element =>
          element.attr(attribute, baseUrl + element.attr(attribute))
        }
      }
    }
    document.select("h1,h2,h3,h4,h5,h6").forEach { element =>
      val id = element.attr("id").trim
      if id.nonEmpty then element.append(s"""<a href="#${id}" class="flatmark-anchor" aria-label="Anchor"> 🔗</a>""")
    }
    if !context.page.publicationStatus.isPublished && context.page.rootRelPath.ext == "html" then
      addUnpublishedBanner(document, context.page)
    document.toString
  }

  // Injected by Flatmark itself (not the theme), so unpublished pages are always recognizable in preview.
  private def addUnpublishedBanner(document: org.jsoup.nodes.Document, page: PageContext): Unit = {
    val message = page.publicationStatus match {
      case PublicationStatus.Draft =>
        "Draft: this page is marked as a draft and will not be included by flatmark build."
      case PublicationStatus.Scheduled =>
        val date = page.publishDate.map(_.toLocalDateTime.toString.replace('T', ' ')).getOrElse("")
        s"Scheduled: this page has a future publish date (${date}) and will not be included by flatmark build until then."
      case PublicationStatus.Published => ""
    }
    document
      .body()
      .prependElement("div")
      .addClass("flatmark-unpublished-banner")
      .attr("role", "status")
      .attr("data-reason", page.publicationStatus.unpublishedReason.getOrElse(""))
      .attr(
        "style",
        "position:sticky;top:0;z-index:2147483647;margin:0;padding:0.5em 1em;background:#ffe08a;color:#3d2c00;" +
          "border-bottom:2px solid #c99700;font:bold 14px/1.4 system-ui,sans-serif;text-align:center;"
      )
      .text(message)
  }

  private def outputPath(relativePath: os.RelPath, baseName: String, extension: String): os.RelPath =
    if relativePath.segments.length == 1 then os.RelPath(s"${baseName}.${extension}")
    else os.RelPath(s"${relativePath.segments.init.mkString("/")}/${baseName}.${extension}")

  private def paginatedPath(
      relativePath: os.RelPath,
      baseName: String,
      extension: String,
      page: Int
  ): os.RelPath = {
    val suffix = if page == 1 then "" else s"-${page}"
    if relativePath.segments.length == 1 then os.RelPath(s"${baseName}${suffix}.${extension}")
    else os.RelPath(s"${relativePath.segments.init.mkString("/")}/${baseName}${suffix}.${extension}")
  }

  private def toTocItem(heading: HeadingHierarchyExtractor.Heading): TocItemContext =
    TocItemContext(heading.level, heading.text, s"#${heading.id}", heading.children.map(toTocItem).toSeq)

}
