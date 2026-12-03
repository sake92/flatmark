package ba.sake.flatmark

import ba.sake.flatmark.generation.{FlatmarkGenerator, GenerationMode}
import ba.sake.flatmark.ssr.WebDriverHolder
import org.jsoup.Jsoup

import java.util.Locale

class GenerationSuite extends munit.FunSuite {

  test("a failed build leaves the previously generated site intact") {
    val siteRoot = site()
    os.write(siteRoot / "content/index.md", "# Home", createFolders = true)
    os.write(siteRoot / "_site/keep.txt", "previous site", createFolders = true)

    assert(!generate(siteRoot))
    assertEquals(os.read(siteRoot / "_site/keep.txt"), "previous site")
  }

  test("a successful build replaces the previous site and removes stale files") {
    val siteRoot = site()
    writeLayouts(siteRoot)
    os.write(siteRoot / "content/index.md", "# Home", createFolders = true)
    os.write(siteRoot / "_site/stale.txt", "stale", createFolders = true)

    assert(generate(siteRoot))
    assert(os.exists(siteRoot / "_site/index.html"))
    assert(!os.exists(siteRoot / "_site/stale.txt"))
  }

  test("an interrupted publication restores its backup before the next build") {
    val siteRoot = site()
    os.write(siteRoot / "content/index.md", "# Home", createFolders = true)
    os.write(
      siteRoot / ".flatmark-cache/builds/previous-site/keep.txt",
      "previous site",
      createFolders = true
    )

    assert(!generate(siteRoot))
    assertEquals(os.read(siteRoot / "_site/keep.txt"), "previous site")
  }

  test("disabled pagination renders all category items on one index page") {
    val siteRoot = site(
      """theme:
        |  enabled: false
        |search:
        |  enabled: false
        |categories:
        |  blog:
        |    label: Blog
        |""".stripMargin
    )
    writeLayouts(
      siteRoot,
      index = """<!doctype html><html><body>
          |{% for item in paginator.items %}<span class="item">{{ item.title }}</span>{% endfor %}
          |</body></html>
          |""".stripMargin
    )
    os.write(
      siteRoot / "content/blog/index.md",
      """---
        |pagination:
        |  enabled: false
        |  per_page: 1
        |---
        |# Blog
        |""".stripMargin,
      createFolders = true
    )
    os.write(siteRoot / "content/blog/first.md", "---\ntitle: First\n---\n# First")
    os.write(siteRoot / "content/blog/second.md", "---\ntitle: Second\n---\n# Second")

    assert(generate(siteRoot))
    val index = os.read(siteRoot / "_site/blog/index.html")
    assert(index.contains(">First</span>"))
    assert(index.contains(">Second</span>"))
    assert(!os.exists(siteRoot / "_site/blog/index-2.html"))
  }

  test("rendering another language does not change the JVM display locale") {
    val originalLocale = Locale.getDefault(Locale.Category.DISPLAY)
    val siteRoot = site("lang: bs\ntheme:\n  enabled: false\nsearch:\n  enabled: false\n")
    writeLayouts(siteRoot)
    os.write(siteRoot / "content/index.md", "# Početna", createFolders = true)

    assert(generate(siteRoot))
    assertEquals(Locale.getDefault(Locale.Category.DISPLAY), originalLocale)
  }

  test("a blank data file is loaded as an empty map") {
    val siteRoot = site()
    writeLayouts(siteRoot)
    os.write(siteRoot / "_data/empty.yaml", "", createFolders = true)
    os.write(siteRoot / "content/index.md", "# Home", createFolders = true)

    assert(generate(siteRoot))
  }

  test("search creates a results page from its layout and respects a site page override") {
    val siteRoot = site("theme:\n  enabled: false\nsearch:\n  enabled: true\n")
    writeLayouts(siteRoot)
    os.write(siteRoot / "_layouts/search-results.html", "<html><body>Default {{ page.title }}</body></html>")
    os.write(siteRoot / "content/index.md", "# Home", createFolders = true)

    assert(generate(siteRoot))
    assert(os.read(siteRoot / "_site/search/results.html").contains("Default Search"))
    assert(os.exists(siteRoot / "_site/search/entries.json"))

    os.write(
      siteRoot / "content/search/results.md",
      "---\ntitle: Custom search\nlayout: search-results.html\n---\n# Search",
      createFolders = true
    )
    assert(generate(siteRoot))
    assert(os.read(siteRoot / "_site/search/results.html").contains("Default Custom search"))
  }

  test("a site under hidden or underscore folders still finds content, but skips them inside content/") {
    val parent = os.temp.dir(prefix = "flatmark-generation-")
    val siteRoot = parent / ".hidden" / "_work" / "site"
    os.write(siteRoot / "_config.yaml", "theme:\n  enabled: false\nsearch:\n  enabled: false\n", createFolders = true)
    writeLayouts(siteRoot)
    os.write(siteRoot / "content/index.md", "# Home", createFolders = true)
    os.write(siteRoot / "content/_drafts/draft.md", "# Draft", createFolders = true)
    os.write(siteRoot / "content/.notes/note.md", "# Note", createFolders = true)

    assert(generate(siteRoot))
    assert(os.exists(siteRoot / "_site/index.html"))
    assert(!os.exists(siteRoot / "_site/_drafts/draft.html"))
    assert(!os.exists(siteRoot / "_site/.notes/note.html"))
  }

  test("page images are exposed as absolute URLs and rendered into meta_tags") {
    val siteRoot = site(
      """base_url: https://example.com/docs/
        |name: Example
        |description: Site description
        |image: img/default.png
        |image_alt: Default alt
        |theme:
        |  enabled: false
        |search:
        |  enabled: false
        |""".stripMargin
    )
    writeLayouts(siteRoot, page = socialLayout)
    os.write(
      siteRoot / "content/blog/relative.md",
      "---\ntitle: Relative\nimage: cover.png\nimage_alt: A cover\npublish_date: 2025-01-01 10:00\n---\n# R",
      createFolders = true
    )
    os.write(siteRoot / "content/blog/root.md", "---\ntitle: Root\nimage: /img/root.png\n---\n# R")
    os.write(siteRoot / "content/blog/abs.md", "---\ntitle: Abs\nimage: https://cdn.example.org/a.png\n---\n# A")
    os.write(siteRoot / "content/blog/default.md", "---\ntitle: Default & <more>\n---\n# D")

    assert(generate(siteRoot))

    val relative = Jsoup.parse(os.read(siteRoot / "_site/blog/relative.html"))
    assertEquals(relative.select("#image").text, "https://example.com/docs/blog/cover.png")
    assertEquals(relative.select("#image-alt").text, "A cover")
    assertEquals(meta(relative, "og:image"), "https://example.com/docs/blog/cover.png")
    assertEquals(meta(relative, "og:image:alt"), "A cover")
    assertEquals(meta(relative, "og:type"), "article")
    assertEquals(meta(relative, "og:url"), "https://example.com/docs/blog/relative.html")
    assertEquals(meta(relative, "og:description"), "Site description")
    assertEquals(relative.select("link[rel=canonical]").attr("href"), "https://example.com/docs/blog/relative.html")
    assertEquals(relative.select("meta[name=twitter:card]").attr("content"), "summary_large_image")
    assertEquals(relative.select("meta[name=twitter:image]").attr("content"), "https://example.com/docs/blog/cover.png")

    val root = Jsoup.parse(os.read(siteRoot / "_site/blog/root.html"))
    assertEquals(root.select("#image").text, "https://example.com/docs/img/root.png")
    assertEquals(root.select("#image-alt").text, "")
    assertEquals(meta(root, "og:type"), "website")

    val abs = Jsoup.parse(os.read(siteRoot / "_site/blog/abs.html"))
    assertEquals(abs.select("#image").text, "https://cdn.example.org/a.png")

    val default = Jsoup.parse(os.read(siteRoot / "_site/blog/default.html"))
    assertEquals(default.select("#image").text, "https://example.com/docs/img/default.png")
    assertEquals(default.select("#image-alt").text, "Default alt")
    assertEquals(meta(default, "og:title"), "Default & <more>")
  }

  test("without base_url page images stay root-relative and URL-dependent tags are omitted") {
    val siteRoot = site()
    writeLayouts(siteRoot, page = socialLayout)
    os.write(siteRoot / "content/blog/post.md", "---\ntitle: Post\nimage: cover.png\n---\n# P", createFolders = true)
    os.write(siteRoot / "content/blog/plain.md", "---\ntitle: Plain\n---\n# P")

    assert(generate(siteRoot))

    val post = Jsoup.parse(os.read(siteRoot / "_site/blog/post.html"))
    assertEquals(post.select("#image").text, "/blog/cover.png")
    assertEquals(meta(post, "og:image"), "/blog/cover.png")
    assert(post.select("link[rel=canonical]").isEmpty)
    assert(post.select("meta[property=og:url]").isEmpty)

    val plain = Jsoup.parse(os.read(siteRoot / "_site/blog/plain.html"))
    assertEquals(plain.select("#image").text, "")
    assert(plain.select("meta[property=og:image]").isEmpty)
    assertEquals(plain.select("meta[name=twitter:card]").attr("content"), "summary")
  }

  private val socialLayout =
    """<!doctype html><html><head>{{ page.meta_tags }}</head><body>
      |<span id="image">{{ page.image }}</span><span id="image-alt">{{ page.image_alt }}</span>
      |{{ page.content }}</body></html>
      |""".stripMargin

  private def meta(document: org.jsoup.nodes.Document, property: String): String =
    document.select(s"""meta[property="${property}"]""").attr("content")

  test("base_url is added to root-relative URLs but not to protocol-relative ones") {
    val siteRoot = site("base_url: https://example.com/docs\ntheme:\n  enabled: false\nsearch:\n  enabled: false\n")
    writeLayouts(
      siteRoot,
      page = """<!doctype html><html><head><script src="//cdn.example.org/lib.js"></script>
        |<link rel="stylesheet" href="/styles/main.css"></head><body>{{ page.content }}</body></html>""".stripMargin
    )
    os.write(siteRoot / "content/index.md", "# Home", createFolders = true)
    os.write(siteRoot / "content/page.md", "[about](/about.html) [cdn](//cdn.example.org/x.png)")

    assert(generate(siteRoot))
    val html = os.read(siteRoot / "_site/page.html")
    assert(html.contains("""src="//cdn.example.org/lib.js""""), html)
    assert(html.contains("""href="//cdn.example.org/x.png""""), html)
    assert(html.contains("""href="https://example.com/docs/styles/main.css""""), html)
    assert(html.contains("""href="https://example.com/docs/about.html""""), html)
  }

  test("includes win over same-named layouts, and explicit _includes/ and _layouts/ paths work") {
    val siteRoot = site()
    os.write(
      siteRoot / "_layouts/base.html",
      "<!doctype html><html><body>{% block content %}{% endblock %}</body></html>",
      createFolders = true
    )
    os.write(siteRoot / "_layouts/tags.html", "LAYOUT")
    os.write(siteRoot / "_includes/tags.html", "<span id=include>INCLUDE</span>", createFolders = true)
    os.write(
      siteRoot / "_layouts/page.html",
      """{% extends "base.html" %}{% block content %}{{ page.content }}{% include "tags.html" %}<span id=explicit>{% include "_layouts/tags.html" %}</span>{% endblock %}"""
    )
    os.write(
      siteRoot / "_layouts/index.html",
      """{% extends "_layouts/base.html" %}{% block content %}{{ page.content }}{% endblock %}"""
    )
    os.write(siteRoot / "content/index.md", "# Home", createFolders = true)
    os.write(siteRoot / "content/page.md", "# Page")

    assert(generate(siteRoot))
    val page = Jsoup.parse(os.read(siteRoot / "_site/page.html"))
    assertEquals(page.select("#include").text, "INCLUDE")
    assertEquals(page.select("#explicit").text, "LAYOUT")
    assert(os.read(siteRoot / "_site/index.html").contains("Home"))
  }

  test("baseUrlOverride replaces the configured base_url in links") {
    val siteRoot = site("theme:\n  enabled: false\nsearch:\n  enabled: false\nbase_url: https://example.com\n")
    writeLayouts(
      siteRoot,
      index = """<!doctype html><html><head><link rel="stylesheet" href="/styles/site.css"></head>""" +
        """<body>{{ page.content }}</body></html>"""
    )
    os.write(siteRoot / "content/index.md", "# Home", createFolders = true)

    val webDriverHolder = WebDriverHolder()
    val generated =
      try
        FlatmarkGenerator(
          "",
          webDriverHolder,
          updateTheme = false,
          GenerationMode.Preview,
          baseUrlOverride = Some("http://localhost:5555")
        ).generate(siteRoot, useCache = false)
      finally webDriverHolder.quit()

    assert(generated)
    val html = Jsoup.parse(os.read(siteRoot / "_preview/index.html"))
    assertEquals(html.select("link[rel=stylesheet]").attr("href"), "http://localhost:5555/styles/site.css")
  }

  private def site(config: String = "theme:\n  enabled: false\nsearch:\n  enabled: false\n"): os.Path = {
    val root = os.temp.dir(prefix = "flatmark-generation-")
    os.write(root / "_config.yaml", config)
    root
  }

  private def writeLayouts(
      siteRoot: os.Path,
      page: String = "<!doctype html><html><body>{{ page.content }}</body></html>",
      index: String = "<!doctype html><html><body>{{ page.content }}</body></html>"
  ): Unit = {
    os.write(siteRoot / "_layouts/page.html", page, createFolders = true)
    os.write(siteRoot / "_layouts/index.html", index)
  }

  private def generate(siteRoot: os.Path): Boolean = {
    val webDriverHolder = WebDriverHolder()
    try
      FlatmarkGenerator("", webDriverHolder, updateTheme = false, GenerationMode.Build)
        .generate(siteRoot, useCache = false)
    finally webDriverHolder.quit()
  }
}
