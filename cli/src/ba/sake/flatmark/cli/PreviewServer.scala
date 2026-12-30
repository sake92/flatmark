package ba.sake.flatmark.cli

import java.net.BindException
import scala.annotation.tailrec
import ba.sake.swebserver.Swebserver

/** A started server, and the port it really uses. */
private[cli] final case class PreviewServer(server: Swebserver, port: Int)

private[cli] object PreviewServer {
  val DefaultPort = 5555
  private val MaxAttempts = 20

  /** Starts the server on `requestedPort`, or else on the first free port from `defaultPort` on.
    * @return
    *   an error message if it can't listen
    */
  def start(
      folder: os.Path,
      host: String,
      requestedPort: Option[Int],
      defaultPort: Int = DefaultPort
  ): Either[String, PreviewServer] = {
    val lastPort = defaultPort + MaxAttempts - 1

    @tailrec
    def startFrom(port: Int): Either[String, PreviewServer] =
      tryStart(folder, host, port) match {
        case Right(server)              => Right(PreviewServer(server, port))
        case Left(e) if !isPortInUse(e) => Left(s"Can't listen on ${host}:${port}: ${e.getMessage}")
        case Left(_) if requestedPort.isEmpty && port < lastPort => startFrom(port + 1)
        case Left(_) if requestedPort.isEmpty                    =>
          Left(s"Ports ${defaultPort} to ${lastPort} are all in use. Choose another one with --port.")
        case Left(_) => Left(s"Port ${port} is already in use. Choose another one with --port, or leave it out.")
      }

    startFrom(requestedPort.getOrElse(defaultPort))
  }

  private def tryStart(folder: os.Path, host: String, port: Int): Either[BindException, Swebserver] = {
    val server = Swebserver(folder, host, port)
    try {
      server.start()
      Right(server)
    } catch { case e: BindException => Left(e) }
  }

  /** A bind can also fail because of the host or missing permissions, and then other ports won't help. */
  private def isPortInUse(e: BindException): Boolean =
    Option(e.getMessage).exists(_.toLowerCase.contains("in use"))
}
