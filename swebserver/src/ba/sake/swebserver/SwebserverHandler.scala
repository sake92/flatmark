package ba.sake.swebserver

import java.nio.file.Files
import ba.sake.sharaf.*

/** Serves static files from `baseFolder`, injecting the dev-only snippets (live reload + "development server" label)
  * into HTML pages. A folder is served from its `index.html`. Missing files get the site's `404.html`, if it has one.
  * Also serves the live reload event stream.
  */
class SwebserverHandler(baseFolder: os.Path, liveReload: LiveReload) extends SharafHandler {

  private val realBaseFolder = baseFolder.toNIO.toRealPath()
  private val notFoundHandler: SharafHandler = context => notFoundResponse(context)
  private val filesHandler = SharafHandler.files(baseFolder.toNIO, notFoundHandler)

  override def handle(context: RequestContext): Response[?] = {
    val method = context.params.method
    val segments = context.params.path.segments
    val isRead = method == HttpMethod.GET || method == HttpMethod.HEAD
    if method == HttpMethod.GET && segments.mkString("/", "/", "") == LiveReload.Path then liveReload.response
    else if !isRead || segments.exists(s => s == ".." || s.contains('\\')) then
      // let the files handler reject it
      filesHandler.handle(context)
    else {
      val target = baseFolder.toNIO.resolve(segments.mkString("/")).normalize()
      val page = if Files.isDirectory(target) then target.resolve("index.html") else target
      if page.getFileName.toString.endsWith(".html") && Files.isRegularFile(page) &&
        page.toRealPath().startsWith(realBaseFolder)
      then htmlResponse(Files.readString(page))
      else if Files.isDirectory(target) then notFoundHandler.handle(context)
      else filesHandler.handle(context)
    }
  }

  private def notFoundResponse(context: RequestContext): Response[?] = {
    val page = baseFolder.toNIO.resolve("404.html")
    val html =
      if Files.isRegularFile(page) then Files.readString(page)
      else SwebserverHandler.defaultNotFoundHtml(context.params.path.segments.mkString("/", "/", ""))
    htmlResponse(html).withStatus(sttp.model.StatusCode.NotFound)
  }

  private def htmlResponse(html: String): Response[String] =
    Response
      .withBody(SwebserverHandler.transformHtml(html))
      .settingHeader("Content-Type", "text/html; charset=utf-8")
      .settingHeader("Cache-Control", "no-cache")
}

object SwebserverHandler {

  /** DOM id of the injected "development server" label; also the prefix of its sessionStorage key. */
  val DevServerLabelId = "swebserver-dev-label"

  /** DOM id of the overlay that shows a generation error. */
  val ErrorOverlayId = "swebserver-error"

  private[swebserver] def defaultNotFoundHtml(path: String): String = {
    val escapedPath = path.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    s"<!DOCTYPE html><html><head><title>404 Not Found</title></head><body>404 Not Found: ${escapedPath}</body></html>"
  }

  /** Live-reload client: reloads the page when the server announces a change, or when the server comes back after being
    * unreachable (e.g. restarted). EventSource reconnects by itself. Also shows generation errors over the page.
    */
  private[swebserver] val LiveReloadScript: String =
    s"""
      |<script>
      |if (typeof swebserverEvents === 'undefined') {
      |    var swebserverEvents = new EventSource("${LiveReload.Path}");
      |    var swebserverDisconnected = false;
      |
      |    swebserverEvents.onopen = () => {
      |        console.log("[swebserver] Live reload connected.");
      |        if (swebserverDisconnected) location.reload();
      |    };
      |
      |    swebserverEvents.onmessage = (event) => {
      |        if (event.data === "reload") {
      |            console.log("[swebserver] Reloading page...");
      |            location.reload();
      |        }
      |    };
      |
      |    swebserverEvents.onerror = () => {
      |        console.warn("[swebserver] Live reload disconnected, reconnecting...");
      |        swebserverDisconnected = true;
      |    };
      |
      |    var swebserverHideError = () => {
      |        var el = document.getElementById("${ErrorOverlayId}");
      |        if (el) el.remove();
      |    };
      |    swebserverEvents.addEventListener("build-ok", swebserverHideError);
      |    swebserverEvents.addEventListener("build-error", (event) => {
      |        swebserverHideError();
      |        var el = document.createElement("div");
      |        el.id = "${ErrorOverlayId}";
      |        var root = el.attachShadow({ mode: "open" });
      |        root.innerHTML =
      |            '<style>' +
      |            ':host{all:initial}' +
      |            'div{position:fixed;inset:0;z-index:2147483647;overflow:auto;padding:32px;box-sizing:border-box;' +
      |            'font:14px/1.5 system-ui,-apple-system,"Segoe UI",sans-serif;color:#f0f6fc;background:rgba(13,17,23,.94)}' +
      |            'h1{margin:0 0 16px;font-size:20px;color:#ff7b72}' +
      |            'pre{white-space:pre-wrap;overflow-wrap:anywhere;font:13px/1.5 ui-monospace,Menlo,Consolas,monospace}' +
      |            'button{font:inherit;padding:4px 12px;cursor:pointer}' +
      |            '@media print{div{display:none}}' +
      |            '</style>' +
      |            '<div role="alert"><h1>Site generation failed</h1><pre></pre>' +
      |            '<p>This page shows the last successful version. It updates when the error is fixed.</p>' +
      |            '<button type="button">Hide</button></div>';
      |        root.querySelector("pre").textContent = event.data;
      |        root.querySelector("button").addEventListener("click", swebserverHideError);
      |        document.body.appendChild(el);
      |    });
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
  def transformHtml(htmlStr: String): String = {
    val injected = LiveReloadScript + DevServerLabelScript
    htmlStr.lastIndexOf("</body>") match {
      case -1    => htmlStr + injected
      case index =>
        val (before, after) = htmlStr.splitAt(index)
        before + injected + after
    }
  }
}
