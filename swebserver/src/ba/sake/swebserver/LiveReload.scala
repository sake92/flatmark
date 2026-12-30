package ba.sake.swebserver

import java.io.{IOException, OutputStream}
import java.nio.charset.StandardCharsets
import java.time.{Duration, Instant}
import java.util.concurrent.atomic.{AtomicBoolean, AtomicReference}
import ba.sake.sharaf.*

/** Tells connected browsers to reload, over Server-Sent Events.
  *
  * Each browser keeps one streaming GET open on [[LiveReload.Path]]. After a change, once the files have been quiet for
  * [[LiveReload.QuietPeriod]] (so a whole regeneration triggers a single reload), every stream gets a `reload` event.
  * An error to show in the page is sent as a `build-error` event, and `build-ok` when it is gone.
  */
final class LiveReload {

  private val lastChangeAt = new AtomicReference(Instant.now())
  private val currentError = new AtomicReference(Option.empty[String])
  private val closed = new AtomicBoolean(false)

  /** Records that the served files changed. */
  def changed(): Unit = lastChangeAt.set(Instant.now())

  def showError(message: String): Unit = currentError.set(Some(message))

  def clearError(): Unit = currentError.set(None)

  /** Ends all open event streams, so the server can stop without waiting for them. */
  def close(): Unit = closed.set(true)

  def response: Response[LiveReload.Events] =
    Response.withBody(LiveReload.Events(this))

  /** Writes events until closed, or until the browser disconnects, which surfaces as an [[IOException]] on write. */
  private def stream(output: OutputStream): Unit =
    try {
      var announced = lastChangeAt.get()
      var shownError = Option.empty[String]
      var lastWriteAt = Instant.now()
      send(output, s"retry: ${LiveReload.ReconnectDelay.toMillis}\n\n")
      while !closed.get() do {
        Thread.sleep(LiveReload.PollInterval.toMillis)
        val now = Instant.now()
        val error = currentError.get()
        if error != shownError then {
          shownError = error
          lastWriteAt = now
          send(output, error.fold("event: build-ok\ndata: ok\n\n")(LiveReload.errorEvent))
        }
        val changedAt = lastChangeAt.get()
        if changedAt.isAfter(announced) && changedAt.plus(LiveReload.QuietPeriod).isBefore(now) then {
          announced = changedAt
          lastWriteAt = now
          send(output, "data: reload\n\n")
        } else if lastWriteAt.plus(LiveReload.HeartbeatInterval).isBefore(now) then {
          // a comment line, ignored by EventSource; it makes a closed connection show up as a failed write
          lastWriteAt = now
          send(output, ": ping\n\n")
        }
      }
    } catch {
      case _: IOException => ()
    }

  private def send(output: OutputStream, event: String): Unit = {
    output.write(event.getBytes(StandardCharsets.UTF_8))
    output.flush()
  }
}

object LiveReload {

  /** URL path of the event stream. */
  val Path: String = "/__swebserver/livereload"

  private val PollInterval = Duration.ofMillis(100)
  private val QuietPeriod = Duration.ofMillis(300)
  private val HeartbeatInterval = Duration.ofSeconds(15)
  private val ReconnectDelay = Duration.ofSeconds(1)

  /** The browser joins the `data` lines back with newlines. */
  private[swebserver] def errorEvent(message: String): String =
    message.split("\r\n|\r|\n", -1).map(line => s"data: ${line}\n").mkString("event: build-error\n", "", "\n")

  final class Events(private[LiveReload] val liveReload: LiveReload)

  given ResponseWritable[Events] with {
    override def write(value: Events, outputStream: OutputStream): Unit =
      value.liveReload.stream(outputStream)
    override def headers(value: Events): Seq[(HttpString, Seq[String])] = Seq(
      HttpString("Content-Type") -> Seq("text/event-stream; charset=utf-8"),
      HttpString("Cache-Control") -> Seq("no-cache")
    )
  }
}
