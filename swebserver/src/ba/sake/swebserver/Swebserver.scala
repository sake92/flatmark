package ba.sake.swebserver

import ba.sake.sharaf.SharafHandler
import ba.sake.sharaf.potateh.PotatehSharafServer

/** Static files server for `baseFolder`, with live reload: open pages reload when a file in `baseFolder` changes. */
final class Swebserver(
    baseFolder: os.Path,
    host: String,
    port: Int
) {
  private val liveReload = LiveReload()
  private val server = PotatehSharafServer(
    SharafHandler.exceptions(SwebserverHandler(baseFolder, liveReload)),
    host,
    port
  )
  private var watcher: Option[AutoCloseable] = None

  def start(): Unit = synchronized {
    server.start()
    watcher = Some(os.watch.watch(Seq(baseFolder), _ => liveReload.changed()))
  }

  /** Shows an error over all open pages, and pages opened later, until [[clearError]]. */
  def showError(message: String): Unit = liveReload.showError(message)

  def clearError(): Unit = liveReload.clearError()

  def stop(): Unit = synchronized {
    watcher.foreach(_.close())
    liveReload.close()
    server.stop()
  }
}
