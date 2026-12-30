package ba.sake.flatmark.cli

import java.time.Duration

class ChangeBatchesSuite extends munit.FunSuite {
  private val root = os.root / "site"

  test("groups changes that come together") {
    val batches = ChangeBatches(Duration.ofMillis(50), Duration.ofSeconds(10))
    batches.add(Set(root / "a.md"))
    batches.add(Set(root / "b.md"))
    batches.add(Set(root / "a.md"))
    assertEquals(batches.next(), Set(root / "a.md", root / "b.md"))
  }

  test("starts a new batch after a quiet period") {
    val batches = ChangeBatches(Duration.ofMillis(50), Duration.ofSeconds(10))
    batches.add(Set(root / "a.md"))
    assertEquals(batches.next(), Set(root / "a.md"))
    batches.add(Set(root / "b.md"))
    assertEquals(batches.next(), Set(root / "b.md"))
  }

  test("ends a batch after the maximum wait, even if changes keep coming") {
    val batches = ChangeBatches(Duration.ofSeconds(30), Duration.ofMillis(100))
    batches.add(Set(root / "a.md"))
    assertEquals(batches.next(), Set(root / "a.md"))
  }

  test("ignores generated files, git and watcher files") {
    val ignored = Seq("_site/index.html", "_preview/index.html", ".flatmark-cache/x", ".git/index")
    ignored.foreach(f => assert(!ChangeBatches.isRelevant(root, root / os.RelPath(f)), f))
    assert(!ChangeBatches.isRelevant(root, root / ".os-lib-watch-sentinel-123"))
    assert(ChangeBatches.isRelevant(root, root / "content" / "index.md"))
    assert(ChangeBatches.isRelevant(root, root / ".gitignore"))
  }

  test("describes changed files briefly") {
    val a = root / "content" / "a.md"
    val b = root / "content" / "b.md"
    val c = root / "_config.yaml"
    assertEquals(ChangeBatches.describe(root, Set(a)), "content/a.md")
    assertEquals(ChangeBatches.describe(root, Set(a, root / "content")), "content/a.md")
    assertEquals(ChangeBatches.describe(root, Set(a, b, c)), "_config.yaml and 2 more")
  }
}
