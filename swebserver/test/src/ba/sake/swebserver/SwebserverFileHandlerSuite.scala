package ba.sake.swebserver

class SwebserverFileHandlerSuite extends munit.FunSuite {

  private val host = "localhost"
  private val port = 5555

  test("injects live reload and dev server label before </body>") {
    val html = "<html><body><p>Hi</p></body></html>"
    val result = SwebserverFileHandler.transformHtml(html, host, port)
    assert(result.startsWith("<html><body><p>Hi</p>"))
    assert(result.endsWith("</body></html>"))
    val bodyContent = result.substring(0, result.lastIndexOf("</body>"))
    assert(bodyContent.contains(s"ws://$host:$port/ws"))
    assert(bodyContent.contains(SwebserverFileHandler.DevServerLabelId))
    assert(bodyContent.contains("development server"))
  }

  test("dev server label is accessible, dismissible and self-contained") {
    val label = SwebserverFileHandler.DevServerLabelScript
    assert(label.contains("aria-label="))
    assert(label.contains("sessionStorage"))
    assert(label.contains("position:fixed"))
    assert(label.contains("prefers-color-scheme: dark"))
    assert(!label.contains("http://") && !label.contains("https://"), "label must not load external resources")
    assert(!label.contains("src="), "label must not load external resources")
  }

  test("appends snippets when there is no </body>") {
    val html = "<p>fragment</p>"
    val result = SwebserverFileHandler.transformHtml(html, host, port)
    assert(result.startsWith(html))
    assert(result.contains(SwebserverFileHandler.DevServerLabelId))
  }

  test("injects before the last </body> only") {
    val html = "<body><pre>&lt;/body&gt; </body></pre></body>"
    val result = SwebserverFileHandler.transformHtml(html, host, port)
    assert(result.endsWith("</body>"))
    assert(result.indexOf(SwebserverFileHandler.DevServerLabelId) > html.indexOf("</pre>"))
  }
}
