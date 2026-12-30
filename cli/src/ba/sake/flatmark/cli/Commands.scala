package ba.sake.flatmark.cli

private[cli] object Commands {
  private val All = Seq("init", "build", "serve", "check", "version")

  /** More typos than this make a suggestion a wild guess. */
  private val MaxTypos = 2

  def unknownMessage(command: String): String = {
    val hint = closest(command).fold("")(suggestion => s" Did you mean '${suggestion}'?")
    s"Unknown command: ${command}.${hint} Available commands: ${All.mkString(", ")}."
  }

  private def closest(command: String): Option[String] = {
    val (suggestion, typos) = All.map(c => c -> editDistance(command.toLowerCase, c)).minBy(_._2)
    Option.when(typos <= MaxTypos)(suggestion)
  }

  /** Levenshtein distance: the number of letters to add, remove or replace to get from `a` to `b`. */
  private def editDistance(a: String, b: String): Int =
    a.foldLeft((0 to b.length).toVector) { (previous, ch) =>
      b.indices.foldLeft(Vector(previous.head + 1)) { (row, i) =>
        val replaced = previous(i) + (if ch == b(i) then 0 else 1)
        row :+ replaced.min(previous(i + 1) + 1).min(row.last + 1)
      }
    }.last
}
