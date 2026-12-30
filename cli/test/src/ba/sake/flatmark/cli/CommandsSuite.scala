package ba.sake.flatmark.cli

class CommandsSuite extends munit.FunSuite {
  test("suggests the closest command for a typo") {
    Seq("sevre" -> "serve", "biuld" -> "build", "int" -> "init", "Chek" -> "check").foreach { (typo, command) =>
      val message = Commands.unknownMessage(typo)
      assert(message.contains(s"Did you mean '${command}'?"), message)
    }
  }

  test("does not guess when nothing is close") {
    val message = Commands.unknownMessage("deploy")
    assert(!message.contains("Did you mean"), message)
    assert(message.contains("init, build, serve"), message)
  }
}
