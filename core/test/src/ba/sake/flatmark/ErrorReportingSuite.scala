package ba.sake.flatmark

import ba.sake.flatmark.generation.{FlatmarkGenerator, GenerationMode}
import ba.sake.flatmark.ssr.WebDriverHolder

class ErrorReportingSuite extends munit.FunSuite {

  test("a template error in content names the file and the line, counting front matter") {
    val siteRoot = site()
    os.write(
      siteRoot / "content/blog/bad.md",
      "---\ntitle: Bad\n---\n\nLine one\n{% if page.title %}\nunclosed\n",
      createFolders = true
    )

    val message = generationError(siteRoot)
    assert(message.startsWith("content/blog/bad.md:6: "), message)
    assert(message.contains("Missing end tag: endif"), message)
  }

  test("a layout error names the layout file and the page being rendered") {
    val siteRoot = site()
    os.write(siteRoot / "_layouts/broken.html", "<html>\n{% for x in %}\n</html>")
    os.write(siteRoot / "content/page.md", "---\nlayout: broken.html\n---\nx")

    val message = generationError(siteRoot)
    assert(message.startsWith("_layouts/broken.html:2: "), message)
    assert(message.contains("(layout 'broken.html' rendering content/page.md)"), message)
  }

  test("an error inside an include names the include file and its own line") {
    val siteRoot = site()
    os.write(siteRoot / "_layouts/inc.html", """<html>{% include "nav.html" %}</html>""")
    os.write(siteRoot / "_includes/nav.html", "ok\n{{ x | }}\n", createFolders = true)
    os.write(siteRoot / "content/page.md", "---\nlayout: inc.html\n---\nx")

    val message = generationError(siteRoot)
    assert(message.startsWith("_includes/nav.html:2: "), message)
  }

  test("invalid front matter names the file relative to the site root") {
    val siteRoot = site()
    os.write(siteRoot / "content/blog/bad.md", "---\ntitle: [oops\n---\nx", createFolders = true)

    val message = generationError(siteRoot)
    assert(message.startsWith("content/blog/bad.md: invalid YAML front matter: "), message)
  }

  private def site(): os.Path = {
    val root = os.temp.dir(prefix = "flatmark-errors-")
    os.write(root / "_config.yaml", "theme:\n  enabled: false\nsearch:\n  enabled: false\n")
    os.write(root / "_layouts/page.html", "<html><body>{{ page.content }}</body></html>", createFolders = true)
    os.write(root / "_layouts/index.html", "<html><body>{{ page.content }}</body></html>")
    os.write(root / "content/index.md", "# Home", createFolders = true)
    root
  }

  private def generationError(siteRoot: os.Path): String = {
    val webDriverHolder = WebDriverHolder()
    try
      intercept[FlatmarkException] {
        FlatmarkGenerator("", webDriverHolder, updateTheme = false, GenerationMode.Build)
          .generateOrThrow(siteRoot, useCache = false)
      }.getMessage
    finally webDriverHolder.quit()
  }
}
