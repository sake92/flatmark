package ba.sake.flatmark

import ba.sake.flatmark.generation.SocialPreview

class SocialPreviewSuite extends munit.FunSuite {

  private val baseUrl = Some("https://example.com/docs")
  private val pageUrl = "https://example.com/docs/blog/post.html"

  test("absolute and protocol-relative images are kept as they are") {
    assertEquals(SocialPreview.resolveImageUrl("https://cdn.org/a.png", pageUrl, baseUrl), "https://cdn.org/a.png")
    assertEquals(SocialPreview.resolveImageUrl("//cdn.org/a.png", pageUrl, baseUrl), "//cdn.org/a.png")
  }

  test("root-relative images are resolved against base_url") {
    assertEquals(SocialPreview.resolveImageUrl("/img/a.png", pageUrl, baseUrl), "https://example.com/docs/img/a.png")
    assertEquals(SocialPreview.resolveImageUrl("/img/a.png", "/blog/post.html", None), "/img/a.png")
  }

  test("relative images are resolved against the page URL") {
    assertEquals(SocialPreview.resolveImageUrl("a.png", pageUrl, baseUrl), "https://example.com/docs/blog/a.png")
    assertEquals(
      SocialPreview.resolveImageUrl("../img/a b.png", pageUrl, baseUrl),
      "https://example.com/docs/img/a%20b.png"
    )
    assertEquals(SocialPreview.resolveImageUrl("a.png", "/blog/post.html", None), "/blog/a.png")
  }

  test("meta tags escape values and omit URL tags for relative page URLs") {
    val tags = SocialPreview.metaTags("Site", "A \"quoted\" <title>", "", "/post.html", None, "", false, "en-US")
    assert(tags.contains("""<meta property="og:title" content="A &quot;quoted&quot; &lt;title&gt;">"""))
    assert(tags.contains("""<meta property="og:locale" content="en_US">"""))
    assert(!tags.contains("canonical"))
    assert(!tags.contains("og:url"))
    assert(!tags.contains("og:description"))
    assert(tags.contains("""<meta name="twitter:card" content="summary">"""))
  }
}
