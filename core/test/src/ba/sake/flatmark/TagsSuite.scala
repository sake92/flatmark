package ba.sake.flatmark

import ba.sake.flatmark.generation.{FlatmarkGenerator, GenerationMode}
import ba.sake.flatmark.ssr.WebDriverHolder

class TagsSuite extends munit.FunSuite {

  private val baseConfig =
    """theme:
      |  enabled: false
      |search:
      |  enabled: false
      |categories:
      |  blog:
      |    label: Blog
      |tags:
      |  scala:
      |    label: Scala
      |    description: Scala articles
      |  unused:
      |    label: Unused
      |""".stripMargin

  private val pageLayout =
    """<!doctype html><html><body>
      |{% for tag in page.tags %}<a class="page-tag" data-key="{{ tag.key }}" href="{{ tag.url }}">{{ tag.label }}</a>{% endfor %}
      |{{ page.content }}
      |</body></html>
      |""".stripMargin

  private val indexLayout =
    """<!doctype html><html><body>
      |{% for item in paginator.items %}<span class="item">{{ item.title }}{% for tag in item.tags %} #{{ tag.label }}{% endfor %}</span>{% endfor %}
      |{% for key, tag in site.tags.items() %}<span class="site-tag">{{ key }}={{ tag.label }}:{{ tag.items | length }}</span>{% endfor %}
      |</body></html>
      |""".stripMargin

  private val tagLayout =
    """<!doctype html><html><body>
      |<h1>{{ page.title }}</h1><p class="desc">{{ page.description }}</p><p class="key">{{ page.tag.key }}</p>
      |{% for item in paginator.items %}<span class="item">{{ item.title }}</span>{% endfor %}
      |{% for lang in site.langs %}<a class="language" href="{{ lang.url }}">{{ lang.code }}</a>{% endfor %}
      |</body></html>
      |""".stripMargin

  private val tagsLayout =
    """<!doctype html><html><body>
      |{% for key, tag in site.tags.items() %}{% if tag.items %}<a class="tag" href="{{ tag.url }}">{{ tag.label }} ({{ tag.items | length }})</a>{% endif %}{% endfor %}
      |</body></html>
      |""".stripMargin

  test("page tags are exposed with configured labels and fall back to the raw key") {
    val siteRoot = blogSite()

    assert(generate(siteRoot))
    val first = os.read(siteRoot / "_site/blog/first.html")
    assert(first.contains("""data-key="scala""""), first)
    assert(first.contains(">Scala</a>"), first)
    assert(first.contains(">misc</a>"), first)
    // no tag layout, so no tag page URL
    assert(!os.exists(siteRoot / "_site/tags"))
  }

  test("site.tags lists configured and used tags with their tagged pages; category items carry their tags") {
    val siteRoot = blogSite()

    assert(generate(siteRoot))
    val index = os.read(siteRoot / "_site/blog/index.html")
    assert(index.contains("First #Scala #misc</span>"), index)
    assert(index.contains("Second #Scala</span>"), index)
    assert(index.contains(">scala=Scala:2</span>"), index)
    assert(index.contains(">unused=Unused:0</span>"), index)
    assert(index.contains(">misc=misc:1</span>"), index)
  }

  test("tag pages and the tags index are generated from their layouts, newest first") {
    val siteRoot = blogSite()
    os.write(siteRoot / "_layouts/tag.html", tagLayout)
    os.write(siteRoot / "_layouts/tags.html", tagsLayout)

    assert(generate(siteRoot))
    val scala = os.read(siteRoot / "_site/tags/scala.html")
    assert(scala.contains("<h1>Scala</h1>"), scala)
    assert(scala.contains("""<p class="desc">Scala articles</p>"""), scala)
    assert(scala.contains("""<p class="key">scala</p>"""), scala)
    assert(scala.indexOf(">Second</span>") < scala.indexOf(">First</span>"), scala)
    assert(os.read(siteRoot / "_site/tags/misc.html").contains(">First</span>"))
    assert(!os.exists(siteRoot / "_site/tags/unused.html"))

    val tags = os.read(siteRoot / "_site/tags/index.html")
    assert(tags.contains("""href="/tags/scala.html">Scala (2)</a>"""), tags)
    assert(tags.contains("""href="/tags/misc.html">misc (1)</a>"""), tags)
    assert(!tags.contains("Unused"), tags)

    assert(os.read(siteRoot / "_site/blog/first.html").contains("""href="/tags/scala.html""""))
  }

  test("a content page at a tag page path takes precedence over the generated page") {
    val siteRoot = blogSite()
    os.write(siteRoot / "_layouts/tag.html", tagLayout)
    os.write(siteRoot / "content/tags/scala.md", "---\ntitle: Custom\n---\n# Custom Scala page", createFolders = true)

    assert(generate(siteRoot))
    assert(os.read(siteRoot / "_site/tags/scala.html").contains("Custom Scala page"))
    assert(os.exists(siteRoot / "_site/tags/misc.html"))
  }

  test("tags are listed per language in multilingual sites") {
    val siteRoot = blogSite()
    os.write(siteRoot / "_layouts/tag.html", tagLayout)
    os.write(
      siteRoot / "content/bs/blog/index.md",
      "---\ntitle: Blog\n---\n# Blog",
      createFolders = true
    )
    os.write(
      siteRoot / "content/bs/blog/prvi.md",
      "---\ntitle: Prvi\ntags: [scala]\npublish_date: 2025-01-01 10:00\n---\n# Prvi"
    )

    assert(generate(siteRoot))
    val bsScala = os.read(siteRoot / "_site/bs/tags/scala.html")
    assert(bsScala.contains(">Prvi</span>"), bsScala)
    assert(!bsScala.contains(">First</span>"), bsScala)
    assert(bsScala.contains("""href="/tags/scala.html">en</a>"""), bsScala)
    assert(!os.exists(siteRoot / "_site/bs/tags/misc.html"))

    val enScala = os.read(siteRoot / "_site/tags/scala.html")
    assert(!enScala.contains(">Prvi</span>"), enScala)
    assert(enScala.contains("""href="/bs/tags/scala.html">bs</a>"""), enScala)

    val bsIndex = os.read(siteRoot / "_site/bs/blog/index.html")
    assert(bsIndex.contains(">scala=Scala:1</span>"), bsIndex)
    assert(!bsIndex.contains(">misc="), bsIndex)
  }

  test("an invalid tag key fails the build") {
    val siteRoot = blogSite()
    os.write(siteRoot / "content/blog/bad.md", "---\ntitle: Bad\ntags: [\"a/b\"]\n---\n# Bad")

    assert(!generate(siteRoot))
  }

  test("a tagged draft is left out of tag pages in build but listed in preview") {
    val siteRoot = blogSite()
    os.write(siteRoot / "_layouts/tag.html", tagLayout)
    os.write(siteRoot / "_layouts/tags.html", tagsLayout)
    os.write(siteRoot / "content/blog/wip.md", "---\ntitle: Wip\ndraft: true\ntags: [scala, secret]\n---\n# Wip")

    assert(generate(siteRoot, GenerationMode.Build))
    assert(!os.read(siteRoot / "_site/tags/scala.html").contains(">Wip</span>"))
    assert(!os.exists(siteRoot / "_site/tags/secret.html"))
    assert(!os.read(siteRoot / "_site/tags/index.html").contains("secret"))

    assert(generate(siteRoot, GenerationMode.Preview))
    assert(os.read(siteRoot / "_preview/tags/scala.html").contains(">Wip</span>"))
    assert(os.exists(siteRoot / "_preview/tags/secret.html"))
  }

  test("tag.count is available on every page, unlike tag.items") {
    val siteRoot = blogSite()
    os.write.over(
      siteRoot / "_layouts/page.html",
      """<html><body>{% for key, tag in site.tags.items() %}<span class="count">{{ key }}={{ tag.count }}/{{ tag.items | length }}</span>{% endfor %}</body></html>"""
    )

    assert(generate(siteRoot))
    val post = os.read(siteRoot / "_site/blog/first.html")
    assert(post.contains("scala=2/0"), post)
    assert(post.contains("misc=1/0"), post)
    assert(post.contains("unused=0/0"), post)
  }

  private def blogSite(): os.Path = {
    val root = os.temp.dir(prefix = "flatmark-tags-")
    os.write(root / "_config.yaml", baseConfig)
    os.write(root / "_layouts/page.html", pageLayout, createFolders = true)
    os.write(root / "_layouts/index.html", indexLayout)
    os.write(root / "content/index.md", "# Home", createFolders = true)
    os.write(root / "content/blog/index.md", "---\ntitle: Blog\n---\n# Blog", createFolders = true)
    os.write(
      root / "content/blog/first.md",
      "---\ntitle: First\ntags: [scala, misc]\npublish_date: 2025-01-01 10:00\n---\n# First"
    )
    os.write(
      root / "content/blog/second.md",
      "---\ntitle: Second\ntags: [scala]\npublish_date: 2025-02-01 10:00\n---\n# Second"
    )
    root
  }

  private def generate(siteRoot: os.Path, mode: GenerationMode = GenerationMode.Build): Boolean = {
    val webDriverHolder = WebDriverHolder()
    try FlatmarkGenerator("", webDriverHolder, updateTheme = false, mode).generate(siteRoot, useCache = false)
    finally webDriverHolder.quit()
  }
}
