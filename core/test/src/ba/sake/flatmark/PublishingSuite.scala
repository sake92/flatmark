package ba.sake.flatmark

import ba.sake.flatmark.generation.{FlatmarkGenerator, GenerationMode}
import ba.sake.flatmark.ssr.WebDriverHolder

import java.time.{Clock, Instant, LocalDateTime, ZoneOffset}
import java.util.TimeZone

class PublishingSuite extends munit.FunSuite {

  // 2026-06-15 12:00 UTC == 14:00 in Europe/Sarajevo (CEST)
  private val now = Instant.parse("2026-06-15T12:00:00Z")
  private val sarajevo = TimeZone.getTimeZone("Europe/Sarajevo")

  test("publication status: draft, scheduled and published") {
    def status(config: PageConfig) = PublicationStatus.of(config, sarajevo, now)
    assertEquals(status(PageConfig()), PublicationStatus.Published)
    assertEquals(status(PageConfig(draft = true)), PublicationStatus.Draft)
    val past = LocalDateTime.of(2026, 6, 15, 13, 59)
    val future = LocalDateTime.of(2026, 6, 15, 14, 1)
    assertEquals(status(PageConfig(publish_date = Some(past))), PublicationStatus.Published)
    assertEquals(status(PageConfig(publish_date = Some(future))), PublicationStatus.Scheduled)
    // draft wins over a past publish date
    assertEquals(status(PageConfig(draft = true, publish_date = Some(past))), PublicationStatus.Draft)
    // publish_date is interpreted in the site time zone: 13:00 is future in UTC, past in Sarajevo
    assertEquals(
      PublicationStatus.of(
        PageConfig(publish_date = Some(LocalDateTime.of(2026, 6, 15, 13, 0))),
        TimeZone.getTimeZone("UTC"),
        now
      ),
      PublicationStatus.Scheduled
    )
    assertEquals(
      PublicationStatus.of(PageConfig(publish_date = Some(LocalDateTime.of(2026, 6, 15, 13, 0))), sarajevo, now),
      PublicationStatus.Published
    )
  }

  test("build excludes drafts and scheduled pages from output, listings, pagination and search") {
    val siteRoot = blogSite()

    assert(generate(siteRoot, GenerationMode.Build))
    assert(os.exists(siteRoot / "_site/blog/published.html"))
    assert(!os.exists(siteRoot / "_site/blog/draft.html"))
    assert(!os.exists(siteRoot / "_site/blog/scheduled.html"))

    val index = os.read(siteRoot / "_site/blog/index.html")
    assert(index.contains(">Published</span>"))
    assert(!index.contains("Draft post"))
    assert(!index.contains("Scheduled post"))
    assert(index.contains("""data-total="1""""))
    assert(!os.exists(siteRoot / "_site/blog/index-2.html"))

    val home = os.read(siteRoot / "_site/index.html")
    assert(home.contains(">Published</li>"))
    assert(!home.contains("Draft post"))
    assert(!home.contains("Scheduled post"))

    val entries = os.read(siteRoot / "_site/search/entries.json")
    assert(entries.contains("Published"))
    assert(!entries.contains("Draft post"))
    assert(!entries.contains("Scheduled post"))
    assert(!os.read(siteRoot / "_site/blog/published.html").contains("flatmark-unpublished-banner"))
  }

  test("preview includes unpublished pages, marks them in the context and injects a banner") {
    val siteRoot = blogSite()

    assert(generate(siteRoot, GenerationMode.Preview))

    val draft = os.read(siteRoot / "_preview/blog/draft.html")
    assert(draft.contains("flatmark-unpublished-banner"))
    assert(draft.contains("""data-reason="draft""""))
    assert(draft.contains("status=draft:true:draft"))

    val scheduled = os.read(siteRoot / "_preview/blog/scheduled.html")
    assert(scheduled.contains("flatmark-unpublished-banner"))
    assert(scheduled.contains("""data-reason="scheduled""""))
    assert(scheduled.contains("2030-01-01 10:00"))
    assert(scheduled.contains("status=scheduled:false:scheduled"))

    val published = os.read(siteRoot / "_preview/blog/published.html")
    assert(!published.contains("flatmark-unpublished-banner"))
    assert(published.contains("status=published:false:"))

    val index = os.read(siteRoot / "_preview/blog/index.html")
    assert(index.contains("""data-total="3""""))
    val allIndexPages =
      Seq("index.html", "index-2.html", "index-3.html").map(p => os.read(siteRoot / "_preview/blog" / p))
    assert(allIndexPages.exists(_.contains("Draft post [draft]")))
    assert(allIndexPages.exists(_.contains("Scheduled post [scheduled]")))

    val entries = os.read(siteRoot / "_preview/search/entries.json")
    assert(entries.contains("Draft post"))
  }

  test("preview writes to _preview/ and never touches the deployable _site/") {
    val siteRoot = blogSite()
    assert(generate(siteRoot, GenerationMode.Build))
    assert(generate(siteRoot, GenerationMode.Preview))

    assert(os.exists(siteRoot / "_preview/blog/draft.html"))
    assert(!os.exists(siteRoot / "_site/blog/draft.html"))
    assert(os.exists(siteRoot / "_site/blog/published.html"))
  }

  test("a draft index page removes its category in build") {
    val siteRoot = blogSite(blogIndexFrontMatter = "draft: true\n")

    assert(generate(siteRoot, GenerationMode.Build))
    assert(!os.exists(siteRoot / "_site/blog/index.html"))
    assert(os.exists(siteRoot / "_site/blog/published.html"))
    assert(!os.read(siteRoot / "_site/index.html").contains("Blog:"))
  }

  test("the banner is not injected into non-HTML output") {
    val siteRoot = blogSite()
    os.write(siteRoot / "content/feed.md", "---\ndraft: true\next: xml\nlayout: feed.html\n---\nfeed")
    os.write(siteRoot / "_layouts/feed.html", "<feed>{{ page.title }}</feed>")

    assert(generate(siteRoot, GenerationMode.Preview))
    assert(!os.read(siteRoot / "_preview/feed.xml").contains("flatmark-unpublished-banner"))
  }

  private def blogSite(blogIndexFrontMatter: String = ""): os.Path = {
    val root = os.temp.dir(prefix = "flatmark-publishing-")
    os.write(
      root / "_config.yaml",
      """timezone: Europe/Sarajevo
        |theme:
        |  enabled: false
        |search:
        |  enabled: true
        |categories:
        |  blog:
        |    label: Blog
        |""".stripMargin
    )
    os.write(
      root / "_layouts/page.html",
      """<!doctype html><html><body>
        |<p>status={{ page.unpublished_reason or "published" }}:{{ page.draft }}:{{ page.unpublished_reason or "" }}</p>
        |{{ page.content }}
        |</body></html>
        |""".stripMargin,
      createFolders = true
    )
    os.write(
      root / "_layouts/index.html",
      """<!doctype html><html><body>
        |<div data-total="{{ paginator.total_items }}"></div>
        |{% for item in paginator.items %}<span class="item">{{ item.title }}{% if item.unpublished %} [{{ item.unpublished_reason }}]{% endif %}</span>{% endfor %}
        |<ul>{% for key, cat in site.categories.items() %}{{ cat.label }}:{% for item in cat.items %}<li>{{ item.title }}</li>{% endfor %}{% endfor %}</ul>
        |</body></html>
        |""".stripMargin
    )
    os.write(root / "content/index.md", "# Home", createFolders = true)
    os.write(
      root / "content/blog/index.md",
      s"---\n${blogIndexFrontMatter}pagination:\n  per_page: 1\n---\n# Blog",
      createFolders = true
    )
    os.write(root / "content/blog/published.md", "---\ntitle: Published\npublish_date: 2020-01-01 10:00\n---\nhello")
    os.write(root / "content/blog/draft.md", "---\ntitle: Draft post\ndraft: true\n---\nwip")
    os.write(
      root / "content/blog/scheduled.md",
      "---\ntitle: Scheduled post\npublish_date: 2030-01-01 10:00\n---\nlater"
    )
    root
  }

  private def generate(siteRoot: os.Path, mode: GenerationMode): Boolean = {
    val webDriverHolder = WebDriverHolder()
    val clock = Clock.fixed(now, ZoneOffset.UTC)
    try FlatmarkGenerator("", webDriverHolder, updateTheme = false, mode, clock).generate(siteRoot, useCache = false)
    finally webDriverHolder.quit()
  }
}
