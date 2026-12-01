package ba.sake.flatmark

import ba.sake.flatmark.generation.{FlatmarkGenerator, GenerationMode}
import ba.sake.flatmark.ssr.WebDriverHolder

class SiteInitializerSuite extends munit.FunSuite {

  test("init creates a new folder with the minimal site files") {
    val siteRoot = os.temp.dir(prefix = "flatmark-init-") / "my-site"

    val files = SiteInitializer.init(siteRoot).fold(fail(_), identity)

    assertEquals(
      files.map(_.relativeTo(siteRoot).toString).toSet,
      Set("_config.yaml", "content/index.md", ".gitignore")
    )
    assert(os.read(siteRoot / "_config.yaml").contains("name: \"my-site\""))
  }

  test("init accepts a folder that only contains .git") {
    val siteRoot = os.temp.dir(prefix = "flatmark-init-")
    os.makeDir(siteRoot / ".git")

    assert(SiteInitializer.init(siteRoot).isRight)
  }

  test("init refuses a non-empty folder and leaves it untouched") {
    val siteRoot = os.temp.dir(prefix = "flatmark-init-")
    os.write(siteRoot / "notes.txt", "keep me")

    assert(SiteInitializer.init(siteRoot).isLeft)
    assertEquals(os.list(siteRoot).map(_.last), Seq("notes.txt"))
  }

  test("init refuses a file path") {
    val file = os.temp(prefix = "flatmark-init-")

    assert(SiteInitializer.init(file).isLeft)
  }

  test("the scaffolded site builds") {
    val siteRoot = os.temp.dir(prefix = "flatmark-init-") / "my-site"
    SiteInitializer.init(siteRoot).fold(fail(_), identity)
    // avoid downloading the default theme in tests
    os.write.append(siteRoot / "_config.yaml", "theme:\n  enabled: false\nsearch:\n  enabled: false\n")
    os.write(siteRoot / "_layouts/page.html", "<html><body>{{ page.content }}</body></html>", createFolders = true)
    os.write(siteRoot / "_layouts/index.html", "<html><body>{{ page.content }}</body></html>")

    val webDriverHolder = WebDriverHolder()
    val success =
      try
        FlatmarkGenerator("", webDriverHolder, updateTheme = false, GenerationMode.Build)
          .generate(siteRoot, useCache = false)
      finally webDriverHolder.quit()

    assert(success)
    assert(os.read(siteRoot / "_site/index.html").contains("Hello, Flatmark!"))
  }
}
