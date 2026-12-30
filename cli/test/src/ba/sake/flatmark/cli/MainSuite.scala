package ba.sake.flatmark.cli

class MainSuite extends munit.FunSuite {
  test("help lists the commands and options") {
    val help = Main.helpText
    Seq("flatmark", "serve", "--port", "--open-browser").foreach(s => assert(help.contains(s), help))
  }
}
