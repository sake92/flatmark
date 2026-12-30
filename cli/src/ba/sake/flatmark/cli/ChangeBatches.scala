package ba.sake.flatmark.cli

import java.time.{Duration, Instant}
import java.util.concurrent.{LinkedBlockingQueue, TimeUnit}
import ba.sake.flatmark.generation.GenerationMode

/** Groups bursts of file changes, so one save triggers one regeneration.
  *
  * @param quietPeriod
  *   a batch ends after this long without new changes
  * @param maxWait
  *   a batch ends after this long in any case
  */
final class ChangeBatches(quietPeriod: Duration, maxWait: Duration) {
  private val queue = new LinkedBlockingQueue[Set[os.Path]]()

  def add(files: Set[os.Path]): Unit = queue.put(files)

  /** Waits for a change, and returns it together with the ones that follow closely. */
  def next(): Set[os.Path] = {
    var batch = queue.take()
    val deadline = Instant.now().plus(maxWait)
    var more = pollUntil(deadline)
    while more.isDefined do {
      batch ++= more.get
      more = pollUntil(deadline)
    }
    batch
  }

  private def pollUntil(deadline: Instant): Option[Set[os.Path]] = {
    val waitMillis = quietPeriod.toMillis.min(Duration.between(Instant.now(), deadline).toMillis)
    if waitMillis <= 0 then None
    else Option(queue.poll(waitMillis, TimeUnit.MILLISECONDS))
  }
}

object ChangeBatches {
  private val IgnoredFolders =
    Set(".git", ".flatmark-cache", GenerationMode.Build.outputFolderName, GenerationMode.Preview.outputFolderName)

  /** Whether a change of `file` can change the site: not generated files, git's own, or os-lib's temporary ones. */
  def isRelevant(siteRootFolder: os.Path, file: os.Path): Boolean =
    !IgnoredFolders.exists(name => file.startsWith(siteRootFolder / name)) &&
      !file.last.startsWith(".os-lib-watch-sentinel-")

  /** Short description for the log, e.g. `content/a.md and 2 more`. */
  def describe(siteRootFolder: os.Path, files: Set[os.Path]): String = {
    // a changed file is often reported together with its folder, which says nothing new
    val specific = files.filterNot(file => files.exists(other => other != file && other.startsWith(file)))
    val names = specific.toSeq.map(_.relativeTo(siteRootFolder).toString).sorted
    names match {
      case Seq()     => ""
      case Seq(name) => name
      case _         => s"${names.head} and ${names.size - 1} more"
    }
  }
}
