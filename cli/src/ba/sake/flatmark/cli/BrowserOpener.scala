package ba.sake.flatmark.cli

import java.net.URI
import scala.util.control.NonFatal
import org.slf4j.LoggerFactory

/** Opens a URL in the user's default browser. Never throws: failures are logged and ignored. */
object BrowserOpener {
  private val logger = LoggerFactory.getLogger(getClass.getName)

  /** Computes the URL that a browser should open for a server listening on `host:port`. Wildcard bind addresses are
    * replaced with `localhost`, and IPv6 literals are wrapped in brackets.
    */
  def serverUrl(host: String, port: Int): String = {
    val trimmed = host.trim
    val browsableHost = trimmed match {
      case "" | "0.0.0.0" | "::" | "[::]" | "0:0:0:0:0:0:0:0" => "localhost"
      case h if h.contains(":") && !h.startsWith("[")         => s"[$h]"
      case h                                                  => h
    }
    s"http://${browsableHost}:${port}"
  }

  /** Returns the OS command used to open a URL when java.awt.Desktop is not available. */
  def fallbackCommand(osName: String, url: String): Option[Seq[String]] = {
    val os = osName.toLowerCase
    if os.contains("mac") || os.contains("darwin") then Some(Seq("open", url))
    else if os.contains("win") then Some(Seq("rundll32", "url.dll,FileProtocolHandler", url))
    else if os.contains("nux") || os.contains("nix") || os.contains("bsd") then Some(Seq("xdg-open", url))
    else None
  }

  /** True when we are (most likely) running without a user-facing display, e.g. on CI. */
  def isLikelyHeadless(env: Map[String, String], osName: String): Boolean = {
    val ci = env.get("CI").exists(v => v.nonEmpty && v.toLowerCase != "false")
    val os = osName.toLowerCase
    val isLinuxLike = !os.contains("mac") && !os.contains("darwin") && !os.contains("win")
    val noDisplay = isLinuxLike && env.get("DISPLAY").forall(_.isEmpty) && env.get("WAYLAND_DISPLAY").forall(_.isEmpty)
    ci || noDisplay
  }

  def open(url: String): Unit = {
    val osName = System.getProperty("os.name", "")
    if isLikelyHeadless(sys.env, osName) then {
      logger.info(s"No display detected, not opening a browser. Open ${url} manually.")
      return
    }
    // Run in a daemon thread so a slow/blocking launcher can never stall serve.
    val thread = new Thread(() => doOpen(url, osName), "flatmark-browser-opener")
    thread.setDaemon(true)
    thread.start()
  }

  private def doOpen(url: String, osName: String): Unit = {
    val openedWithDesktop =
      try {
        if !java.awt.GraphicsEnvironment.isHeadless && java.awt.Desktop.isDesktopSupported then {
          val desktop = java.awt.Desktop.getDesktop
          if desktop.isSupported(java.awt.Desktop.Action.BROWSE) then {
            desktop.browse(URI.create(url))
            true
          } else false
        } else false
      } catch {
        // LinkageError covers missing AWT libs (e.g. some native images / minimal JREs)
        case e @ (NonFatal(_) | _: LinkageError) =>
          logger.debug(s"java.awt.Desktop could not open browser: ${e}")
          false
      }
    if openedWithDesktop then logger.info(s"Opened ${url} in your browser")
    else
      fallbackCommand(osName, url) match {
        case Some(cmd) =>
          try {
            new ProcessBuilder(cmd*)
              .redirectOutput(ProcessBuilder.Redirect.DISCARD)
              .redirectError(ProcessBuilder.Redirect.DISCARD)
              .start()
            logger.info(s"Opened ${url} in your browser")
          } catch {
            case NonFatal(e) =>
              logger.info(s"Could not open a browser (${e.getMessage}). Open ${url} manually.")
          }
        case None =>
          logger.info(s"Could not open a browser on '${osName}'. Open ${url} manually.")
      }
  }
}
