package ba.sake.swebserver

import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.nio.file.{Files, Path}
import scala.util.boundary
import io.undertow.server.{HttpHandler, HttpServerExchange}
import io.undertow.server.handlers.resource.{PathResourceManager, ResourceChangeListener}
import io.undertow.util.Headers

class SwebserverFileHandler(baseFolder: os.Path, host: String, port: Int, next: HttpHandler) extends HttpHandler {

  private val resourceManager = new PathResourceManager(baseFolder.wrapped)

  override def handleRequest(exchange: HttpServerExchange): Unit = boundary {
    val requestPath = exchange.getRelativePath
    var resource = resourceManager.getResource(requestPath)
    if resource == null then next.handleRequest(exchange)
    else {
      if resource.isDirectory then {
        val basePath = if requestPath.endsWith("/") then requestPath else requestPath + "/"
        resource = resourceManager.getResource(basePath + "/index.html")
      }
      if resource != null && resource.getName.endsWith(".html") then
        transformHtmlContent(exchange, resource.getFilePath)
      else
        // if not HTML, delegate to the next handler
        next.handleRequest(exchange)
    }
  }

  private def transformHtmlContent(exchange: HttpServerExchange, filePath: Path): Unit = {
    try {
      val originalContent = Files.readAllBytes(filePath)
      val transformedContent =
        SwebserverFileHandler.transformHtml(new String(originalContent, StandardCharsets.UTF_8), host, port)
      exchange.getResponseHeaders.put(Headers.CONTENT_TYPE, "text/html")
      exchange.getResponseSender.send(ByteBuffer.wrap(transformedContent.getBytes))
    } catch {
      case e: IOException =>
        e.printStackTrace()
        exchange.setStatusCode(500)
        exchange.getResponseSender.send("Error transforming file.")
    }
  }
}

object SwebserverFileHandler {

  /** DOM id of the injected "development server" label; also the prefix of its sessionStorage key. */
  val DevServerLabelId = "swebserver-dev-label"

  /** Live-reload client: reloads the page when the server announces a change. */
  private[swebserver] def liveReloadScript(host: String, port: Int): String =
    s"""
      |<script>
      |if (typeof swebserverWS === 'undefined') {
      |    var swebserverWS = new WebSocket("ws://${host}:${port}/ws");
      |
      |    swebserverWS.onopen = (event) => {
      |        console.log("[swebserver] WebSocket connection established.", event);
      |    };
      |
      |    swebserverWS.onmessage = (event) => {
      |        console.log("[swebserver] Message from server:", event.data);
      |        if (event.data === "reload") {
      |            console.log("[swebserver] Reloading page...");
      |            location.reload();
      |        }
      |    };
      |
      |    swebserverWS.onclose = (event) => {
      |        console.warn("[swebserver] WebSocket connection closed:", event);
      |        setTimeout(() => {
      |            console.log("[swebserver] Attempting to reconnect...");
      |            window.location.reload();
      |        }, 1000);
      |    };
      |
      |    swebserverWS.onerror = (error) => {
      |        console.error("[swebserver] WebSocket error:", error);
      |    };
      |}
      |</script>
      |""".stripMargin

  /** Small, dismissible "development server" badge in the bottom-left corner.
    *
    * Rendered inside a shadow root so the site's CSS can't restyle it and it can't leak styles into the site. Once
    * clicked it stays hidden for the rest of the browser tab session (sessionStorage). Self-contained, no external
    * resources.
    */
  private[swebserver] val DevServerLabelScript: String =
    s"""
      |<script>
      |(function () {
      |    var id = "${DevServerLabelId}";
      |    var key = id + ":dismissed";
      |    try { if (sessionStorage.getItem(key) === "1") return; } catch (e) {}
      |    if (document.getElementById(id)) return;
      |    var mount = function () {
      |        var el = document.createElement("div");
      |        el.id = id;
      |        var root = el.attachShadow ? el.attachShadow({ mode: "open" }) : el;
      |        root.innerHTML =
      |            '<style>' +
      |            ':host{all:initial}' +
      |            'button{position:fixed;left:8px;bottom:8px;z-index:2147483647;margin:0;padding:2px 8px;' +
      |            'font:600 11px/1.6 system-ui,-apple-system,"Segoe UI",sans-serif;letter-spacing:.02em;' +
      |            'color:#1f2328;background:#fff8c5;border:1px solid #d4a72c;border-radius:4px;' +
      |            'box-shadow:0 1px 3px rgba(0,0,0,.2);opacity:.85;cursor:pointer}' +
      |            'button:hover,button:focus-visible{opacity:1}' +
      |            'button:focus-visible{outline:2px solid #0969da;outline-offset:2px}' +
      |            '@media (prefers-color-scheme: dark){button{color:#f0f6fc;background:#3b2e00;' +
      |            'border-color:#9e6a03;box-shadow:0 1px 3px rgba(0,0,0,.6)}}' +
      |            '@media print{button{display:none}}' +
      |            '</style>' +
      |            '<button type="button"' +
      |            ' aria-label="Development server preview, not the production site. Click to hide."' +
      |            ' title="Local preview served by flatmark serve. Click to hide for this session.">' +
      |            'development server</button>';
      |        root.querySelector("button").addEventListener("click", function () {
      |            try { sessionStorage.setItem(key, "1"); } catch (e) {}
      |            el.remove();
      |        });
      |        document.body.appendChild(el);
      |    };
      |    if (document.body) mount();
      |    else document.addEventListener("DOMContentLoaded", mount);
      |})();
      |</script>
      |""".stripMargin

  /** Injects the dev-only snippets (live reload + "development server" label) just before the last `</body>`, or
    * appends them when there is none. Applied to the HTTP response only; files on disk are never modified.
    */
  def transformHtml(htmlStr: String, host: String, port: Int): String = {
    val injected = liveReloadScript(host, port) + DevServerLabelScript
    htmlStr.lastIndexOf("</body>") match {
      case -1    => htmlStr + injected
      case index =>
        val (before, after) = htmlStr.splitAt(index)
        before + injected + after
    }
  }
}
