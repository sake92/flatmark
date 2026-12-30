package ba.sake.flatmark

import ba.sake.flatmark.generation.FlatmarkGenerator

class SiteFolderSuite extends munit.FunSuite {
  test("rejects folders that are not a site") {
    val folder = os.temp.dir()
    assert(FlatmarkGenerator.siteFolderProblem(folder / "typo").exists(_.contains("does not exist")))
    assert(FlatmarkGenerator.siteFolderProblem(folder).exists(_.contains("flatmark init")))
    os.makeDir(folder / "content")
    assertEquals(FlatmarkGenerator.siteFolderProblem(folder), None)
  }
}
