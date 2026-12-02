package ba.sake.flatmark

import ba.sake.flatmark.generation.{FlatmarkGenerator, GenerationMode}
import ba.sake.flatmark.ssr.WebDriverHolder
import org.w3c.dom.{Document, Element}

import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import javax.xml.parsers.DocumentBuilderFactory

class FeedSuite extends munit.FunSuite {

  private val AtomNs = "http://www.w3.org/2005/Atom"
  private val ContentNs = "http://purl.org/rss/1.0/modules/content/"

  private val blogConfig =
    """name: Tom & Jerry's <Blog>
      |description: Cats "and" mice
      |base_url: https://example.com/site/
      |timezone: Europe/Sarajevo
      |theme:
      |  enabled: false
      |search:
      |  enabled: false
      |categories:
      |  blog:
      |    label: Blog
      |  docs:
      |    label: Docs
      |feed:
      |  enabled: true
      |""".stripMargin

  test("site-wide Atom and RSS feeds are valid XML with newest items first") {
    val siteRoot = site(blogConfig)
    writeBlog(siteRoot)

    assert(generate(siteRoot))

    val atom = parse(siteRoot / "_site/feed.xml")
    val feed = atom.getDocumentElement
    assertEquals(feed.getNamespaceURI, AtomNs)
    assertEquals(feed.getLocalName, "feed")
    assertEquals(feed.getAttribute("xml:lang"), "en")
    assertEquals(childText(feed, AtomNs, "title"), "Tom & Jerry's <Blog>")
    assertEquals(childText(feed, AtomNs, "subtitle"), "Cats \"and\" mice")
    assertEquals(childText(feed, AtomNs, "updated"), "2025-07-01T10:00:00+02:00")
    val links = children(feed, AtomNs, "link").map(l => l.getAttribute("rel") -> l.getAttribute("href")).toMap
    assertEquals(links("self"), "https://example.com/site/feed.xml")
    assertEquals(links("alternate"), "https://example.com/site/")

    val entries = children(feed, AtomNs, "entry")
    // undated pages and non-category pages are excluded
    assertEquals(entries.map(childText(_, AtomNs, "title")), Seq("Summer <post> & more", "Docs page", "Winter post"))
    val first = entries.head
    assertEquals(childText(first, AtomNs, "id"), "https://example.com/site/blog/summer.html")
    assertEquals(childText(first, AtomNs, "published"), "2025-07-01T10:00:00+02:00")
    assertEquals(childText(first, AtomNs, "summary"), "Hot & sunny")
    assertEquals(childText(entries.last, AtomNs, "published"), "2025-01-15T08:30:00+01:00")
    assert(childText(entries.last, AtomNs, "summary").startsWith("Snow"))
    assert(children(first, AtomNs, "content").isEmpty)

    val rss = parse(siteRoot / "_site/rss.xml").getDocumentElement
    assertEquals(rss.getTagName, "rss")
    assertEquals(rss.getAttribute("version"), "2.0")
    val channel = children(rss, null, "channel").head
    assertEquals(childText(channel, null, "title"), "Tom & Jerry's <Blog>")
    assertEquals(childText(channel, null, "link"), "https://example.com/site/")
    assertEquals(childText(channel, null, "language"), "en")
    assertEquals(children(channel, AtomNs, "link").head.getAttribute("href"), "https://example.com/site/rss.xml")
    val items = children(channel, null, "item")
    assertEquals(items.map(childText(_, null, "title")), Seq("Summer <post> & more", "Docs page", "Winter post"))
    assertEquals(childText(items.head, null, "link"), "https://example.com/site/blog/summer.html")
    assertEquals(childText(items.head, null, "guid"), "https://example.com/site/blog/summer.html")
    assertEquals(childText(items.head, null, "pubDate"), "Tue, 1 Jul 2025 10:00:00 +0200")
  }

  test("category feeds contain only that category and respect the limit") {
    val siteRoot = site(blogConfig + "  limit: 1\n")
    writeBlog(siteRoot)

    assert(generate(siteRoot))

    val blogFeed = parse(siteRoot / "_site/blog/feed.xml").getDocumentElement
    assertEquals(childText(blogFeed, AtomNs, "title"), "Tom & Jerry's <Blog> - Blog")
    assertEquals(children(blogFeed, AtomNs, "entry").map(childText(_, AtomNs, "title")), Seq("Summer <post> & more"))
    val blogRss = children(parse(siteRoot / "_site/blog/rss.xml").getDocumentElement, null, "channel").head
    assertEquals(childText(blogRss, null, "link"), "https://example.com/site/blog")
    assertEquals(children(blogRss, null, "item").size, 1)

    val docsFeed = parse(siteRoot / "_site/docs/feed.xml").getDocumentElement
    assertEquals(children(docsFeed, AtomNs, "entry").map(childText(_, AtomNs, "title")), Seq("Docs page"))

    assertEquals(children(parse(siteRoot / "_site/feed.xml").getDocumentElement, AtomNs, "entry").size, 1)
  }

  test("full content is included with absolute links") {
    val siteRoot = site(blogConfig + "  full_content: true\n  categories: false\n")
    writeBlog(siteRoot)

    assert(generate(siteRoot))
    assert(!os.exists(siteRoot / "_site/blog/feed.xml"))

    val entry = children(parse(siteRoot / "_site/feed.xml").getDocumentElement, AtomNs, "entry").head
    val content = children(entry, AtomNs, "content").head
    assertEquals(content.getAttribute("type"), "html")
    assert(
      content.getTextContent.contains("""href="https://example.com/site/docs/page.html""""),
      content.getTextContent
    )
    assert(
      content.getTextContent.contains("""href="https://example.com/site/blog/winter.html""""),
      content.getTextContent
    )

    val item =
      children(children(parse(siteRoot / "_site/rss.xml").getDocumentElement, null, "channel").head, null, "item").head
    assert(children(item, ContentNs, "encoded").head.getTextContent.contains("<strong>sunny</strong>"))
  }

  test("multilingual sites get a feed per language") {
    val siteRoot = site(
      """lang: bs
        |base_url: https://example.com
        |feed:
        |  enabled: true
        |theme:
        |  enabled: false
        |search:
        |  enabled: false
        |categories:
        |  blog:
        |    label: Blog
        |""".stripMargin
    )
    writeLayouts(siteRoot)
    os.write(siteRoot / "content/index.md", "# Početna", createFolders = true)
    os.write(siteRoot / "content/blog/index.md", "# Blog", createFolders = true)
    os.write(siteRoot / "content/blog/clanak.md", "---\ntitle: Članak\npublish_date: 2025-03-01 12:00\n---\n# Članak")
    os.write(siteRoot / "content/en/index.md", "# Home", createFolders = true)
    os.write(siteRoot / "content/en/blog/index.md", "# Blog", createFolders = true)
    os.write(siteRoot / "content/en/blog/article.md", "---\ntitle: Article\npublish_date: 2025-03-02 12:00\n---\n# A")

    assert(generate(siteRoot))

    val bs = parse(siteRoot / "_site/feed.xml").getDocumentElement
    assertEquals(bs.getAttribute("xml:lang"), "bs")
    assertEquals(children(bs, AtomNs, "entry").map(childText(_, AtomNs, "title")), Seq("Članak"))

    val en = parse(siteRoot / "_site/en/feed.xml").getDocumentElement
    assertEquals(en.getAttribute("xml:lang"), "en")
    assertEquals(children(en, AtomNs, "entry").map(childText(_, AtomNs, "title")), Seq("Article"))
    val enLinks = children(en, AtomNs, "link").map(l => l.getAttribute("rel") -> l.getAttribute("href")).toMap
    assertEquals(enLinks("alternate"), "https://example.com/en")

    assert(os.exists(siteRoot / "_site/en/blog/rss.xml"))
    assertEquals(
      children(parse(siteRoot / "_site/en/blog/feed.xml").getDocumentElement, AtomNs, "entry").size,
      1
    )
  }

  test("feed URLs are exposed to templates") {
    val siteRoot = site(blogConfig)
    writeLayouts(
      siteRoot,
      index = """<html><head>
          |{% if site.feed.enabled %}<link rel="alternate" type="application/atom+xml" href="{{ site.feed.atom_url }}">
          |<link rel="alternate" type="application/rss+xml" href="{{ site.feed.rss_url }}">{% endif %}
          |</head><body>
          |{% for key, cat in site.categories.items() %}<a class="cat" href="{{ cat.feed.atom_url }}">{{ key }}</a>{% endfor %}
          |</body></html>""".stripMargin
    )
    os.write(siteRoot / "content/index.md", "# Home", createFolders = true)
    os.write(siteRoot / "content/blog/index.md", "# Blog", createFolders = true)

    assert(generate(siteRoot))
    val home = os.read(siteRoot / "_site/index.html")
    assert(home.contains("""href="https://example.com/site/feed.xml""""), home)
    assert(home.contains("""href="https://example.com/site/rss.xml""""), home)
    assert(home.contains("""href="https://example.com/site/blog/feed.xml""""), home)
  }

  test("feeds are off by default, and skipped when disabled or without an absolute base URL") {
    val noBaseUrl = site(blogConfig.replace("base_url: https://example.com/site/\n", ""))
    writeBlog(noBaseUrl)
    writeLayouts(noBaseUrl, index = "<html><body>feed={{ site.feed.enabled }}</body></html>")
    assert(generate(noBaseUrl))
    assert(!os.exists(noBaseUrl / "_site/feed.xml"))
    assert(!os.exists(noBaseUrl / "_site/rss.xml"))
    assert(os.read(noBaseUrl / "_site/index.html").contains("feed=false"))

    val disabled = site(blogConfig.replace("feed:\n  enabled: true\n", "feed:\n  enabled: false\n"))
    writeBlog(disabled)
    assert(generate(disabled))
    assert(!os.exists(disabled / "_site/feed.xml"))
    assert(!os.exists(disabled / "_site/blog/rss.xml"))

    val byDefault = site(blogConfig.replace("feed:\n  enabled: true\n", ""))
    writeBlog(byDefault)
    assert(generate(byDefault))
    assert(!os.exists(byDefault / "_site/feed.xml"))
    assert(!os.exists(byDefault / "_site/blog/rss.xml"))
  }

  test("a static file at a feed path takes precedence and an invalid limit fails the build") {
    val siteRoot = site(blogConfig)
    writeBlog(siteRoot)
    os.write(siteRoot / "static/feed.xml", "custom", createFolders = true)
    assert(generate(siteRoot))
    assertEquals(os.read(siteRoot / "_site/feed.xml"), "custom")
    assert(os.exists(siteRoot / "_site/rss.xml"))

    val invalid = site(blogConfig + "  limit: 0\n")
    writeBlog(invalid)
    assert(!generate(invalid))
  }

  test("drafts and scheduled posts are left out of feeds in build") {
    val siteRoot = site(blogConfig)
    writeBlog(siteRoot)
    os.write(
      siteRoot / "content/blog/secret.md",
      "---\ntitle: Secret draft\ndraft: true\npublish_date: 2025-08-01 10:00\n---\nShh."
    )
    os.write(
      siteRoot / "content/blog/future.md",
      "---\ntitle: Future post\npublish_date: 2999-01-01 10:00\n---\nLater."
    )

    assert(generate(siteRoot, GenerationMode.Build))
    for feed <- Seq("_site/feed.xml", "_site/rss.xml", "_site/blog/feed.xml", "_site/blog/rss.xml") do {
      val xml = os.read(siteRoot / os.RelPath(feed))
      assert(!xml.contains("Secret draft"), feed)
      assert(!xml.contains("Future post"), feed)
      assert(xml.contains("Winter post"), feed)
    }
  }

  private def writeBlog(siteRoot: os.Path): Unit = {
    if !os.exists(siteRoot / "_layouts") then writeLayouts(siteRoot)
    os.write(siteRoot / "content/index.md", "# Home", createFolders = true)
    os.write(siteRoot / "content/about.md", "---\ntitle: About\npublish_date: 2026-01-01 00:00\n---\n# About")
    os.write(siteRoot / "content/blog/index.md", "# Blog", createFolders = true)
    os.write(
      siteRoot / "content/blog/summer.md",
      """---
        |title: Summer <post> & more
        |description: Hot & sunny
        |publish_date: 2025-07-01 10:00
        |---
        |It is **sunny**. See [docs](/docs/page.html) and [winter](winter.html).
        |""".stripMargin
    )
    os.write(
      siteRoot / "content/blog/winter.md",
      "---\ntitle: Winter post\npublish_date: 2025-01-15 08:30\n---\nSnow \u0001everywhere."
    )
    os.write(siteRoot / "content/blog/draft.md", "---\ntitle: Undated\n---\nNo date.")
    os.write(siteRoot / "content/docs/index.md", "# Docs", createFolders = true)
    os.write(siteRoot / "content/docs/page.md", "---\ntitle: Docs page\npublish_date: 2025-03-10 09:00\n---\nDocs.")
  }

  private def parse(file: os.Path): Document = {
    val factory = DocumentBuilderFactory.newInstance()
    factory.setNamespaceAware(true)
    factory.newDocumentBuilder().parse(ByteArrayInputStream(os.read(file).getBytes(StandardCharsets.UTF_8)))
  }

  private def children(parent: Element, namespace: String | Null, name: String): Seq[Element] = {
    val nodes = parent.getChildNodes
    (0 until nodes.getLength).map(nodes.item).collect {
      case e: Element if e.getLocalName == name && e.getNamespaceURI == namespace => e
    }
  }

  private def childText(parent: Element, namespace: String | Null, name: String): String =
    children(parent, namespace, name).head.getTextContent

  private def site(config: String): os.Path = {
    val root = os.temp.dir(prefix = "flatmark-feed-")
    os.write(root / "_config.yaml", config)
    root
  }

  private def writeLayouts(
      siteRoot: os.Path,
      page: String = "<!doctype html><html><body>{{ page.content }}</body></html>",
      index: String = "<!doctype html><html><body>{{ page.content }}</body></html>"
  ): Unit = {
    os.write.over(siteRoot / "_layouts/page.html", page, createFolders = true)
    os.write.over(siteRoot / "_layouts/index.html", index)
  }

  private def generate(siteRoot: os.Path, mode: GenerationMode = GenerationMode.Build): Boolean = {
    val webDriverHolder = WebDriverHolder()
    try FlatmarkGenerator("", webDriverHolder, updateTheme = false, mode).generate(siteRoot, useCache = false)
    finally webDriverHolder.quit()
  }
}
