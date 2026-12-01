package ba.sake.flatmark

import ba.sake.flatmark.check.{CheckKind, CheckReport, CheckSeverity, SiteChecker}
import ba.sake.flatmark.generation.{FlatmarkGenerator, GenerationMode}
import ba.sake.flatmark.ssr.WebDriverHolder

class SiteCheckerSuite extends munit.FunSuite {

  test("a site with valid links, anchors and images has no issues") {
    val siteRoot = site()
    os.write(siteRoot / "static/images/logo.png", "png", createFolders = true)
    os.write(
      siteRoot / "content/index.md",
      """# Home
        |
        |## Section
        |
        |- [Docs](/docs/)
        |- [Docs index](docs/index.html)
        |- [Guide](/docs/guide.html#install)
        |- [Guide relative](docs/guide.html)
        |- [Self anchor](#section)
        |- [External](https://example.com/nope.html)
        |- [Mail](mailto:someone@example.com)
        |
        |![Logo](/images/logo.png)
        |""".stripMargin,
      createFolders = true
    )
    os.write(
      siteRoot / "content/docs/index.md",
      "# Docs\n\n[Back](../index.html) [Guide](guide.html)",
      createFolders = true
    )
    os.write(siteRoot / "content/docs/guide.md", "# Guide\n\n## Install\n\n![Logo](../images/logo.png)")

    val report = generateAndCheck(siteRoot)
    assertEquals(report.issues, Seq.empty)
    assert(report.pagesChecked >= 3)
  }

  test("broken links, missing anchors and missing images are errors") {
    val siteRoot = site()
    os.write(
      siteRoot / "content/index.md",
      """# Home
        |
        |[Missing](/missing.html)
        |[Missing relative](docs/nope.html)
        |[Bad anchor](/other.html#nope)
        |[Bad self anchor](#nope)
        |[Good](/other.html#details)
        |
        |![Missing image](/images/missing.png)
        |""".stripMargin,
      createFolders = true
    )
    os.write(siteRoot / "content/other.md", "# Other\n\n## Details")

    val report = generateAndCheck(siteRoot)
    assert(report.hasErrors)
    val byKind = report.errors.groupBy(_.kind).view.mapValues(_.map(_.element)).toMap
    assertEquals(
      byKind(CheckKind.BrokenLink).toSet,
      Set("""<a href="/missing.html">""", """<a href="docs/nope.html">""")
    )
    assertEquals(
      byKind(CheckKind.MissingAnchor).toSet,
      Set("""<a href="/other.html#nope">""", """<a href="#nope">""")
    )
    assertEquals(byKind(CheckKind.MissingImage), Seq("""<img src="/images/missing.png">"""))
    assert(report.errors.forall(_.file == os.RelPath("index.html")))
    assert(report.errors.forall(_.line.exists(_ > 0)))
  }

  test("heading level jumps in main content are warnings") {
    val siteRoot = site()
    writeLayouts(
      siteRoot,
      page = "<!doctype html><html><body><h4>Nav</h4><main>{{ page.content }}</main></body></html>"
    )
    os.write(siteRoot / "content/index.md", "# Home\n\n## Section\n\n#### Too deep\n\n## Next", createFolders = true)

    val report = generateAndCheck(siteRoot, layouts = false)
    assert(!report.hasErrors)
    assertEquals(report.warnings.map(_.kind), Seq(CheckKind.HeadingLevelJump))
    assertEquals(report.warnings.head.message, "heading level jumps from h2 to h4")
    assert(report.warnings.head.element.contains("Too deep"))
  }

  test("links respect an absolute base_url") {
    val siteRoot = site("base_url: https://example.com/docs\ntheme:\n  enabled: false\nsearch:\n  enabled: false\n")
    os.write(
      siteRoot / "content/index.md",
      """# Home
        |
        |[Ok](/other.html)
        |[Ok absolute](https://example.com/docs/other.html)
        |[Broken](/missing.html)
        |""".stripMargin,
      createFolders = true
    )
    os.write(siteRoot / "content/other.md", "# Other")

    val report = generateAndCheck(siteRoot)
    assertEquals(report.errors.map(_.element), Seq("""<a href="https://example.com/docs/missing.html">"""))
  }

  test("root-relative links outside a base_url path are reported") {
    val output = os.temp.dir(prefix = "flatmark-check-")
    os.write(
      output / "index.html",
      """<html><body><a href="/docs/index.html">a</a><a href="/x.html">b</a></body></html>"""
    )

    val report = SiteChecker.checkOutput(output, Some("/docs"))
    assertEquals(report.errors.map(_.element), Seq("""<a href="/x.html">"""))
    assertEquals(report.errors.head.kind, CheckKind.InvalidUrl)
  }

  test("srcset candidates are checked") {
    val output = os.temp.dir(prefix = "flatmark-check-")
    os.write(output / "a.png", "png")
    os.write(
      output / "index.html",
      """<html><body><img src="a.png" srcset="a.png 1x, b.png 2x"></body></html>"""
    )

    val report = SiteChecker.checkOutput(output, None)
    assertEquals(report.errors.map(_.element), Seq("""<img srcset="b.png">"""))
    assert(SiteChecker.format(report).contains("ERROR"))
  }

  private def site(config: String = "theme:\n  enabled: false\nsearch:\n  enabled: false\n"): os.Path = {
    val root = os.temp.dir(prefix = "flatmark-check-")
    os.write(root / "_config.yaml", config)
    root
  }

  private def writeLayouts(
      siteRoot: os.Path,
      page: String = "<!doctype html><html><body>{{ page.content }}</body></html>"
  ): Unit = {
    os.write(siteRoot / "_layouts/page.html", page, createFolders = true)
    os.write(siteRoot / "_layouts/index.html", page)
  }

  private def generateAndCheck(siteRoot: os.Path, layouts: Boolean = true): CheckReport = {
    if layouts then writeLayouts(siteRoot)
    val webDriverHolder = WebDriverHolder()
    val generated =
      try
        FlatmarkGenerator("", webDriverHolder, updateTheme = false, GenerationMode.Build)
          .generate(siteRoot, useCache = false)
      finally webDriverHolder.quit()
    assert(generated, "site generation failed")
    SiteChecker.check(siteRoot)
  }
}
