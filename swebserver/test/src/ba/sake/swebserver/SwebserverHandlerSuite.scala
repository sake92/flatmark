package ba.sake.swebserver

class SwebserverHandlerSuite extends munit.FunSuite {

  test("injects live reload and dev server label before </body>") {
    val html = "<html><body><p>Hi</p></body></html>"
    val result = SwebserverHandler.transformHtml(html)
    assert(result.startsWith("<html><body><p>Hi</p>"))
    assert(result.endsWith("</body></html>"))
    val bodyContent = result.substring(0, result.lastIndexOf("</body>"))
    assert(bodyContent.contains(s"new EventSource(\"${LiveReload.Path}\")"))
    assert(bodyContent.contains(SwebserverHandler.DevServerLabelId))
    assert(bodyContent.contains("development server"))
  }

  test("dev server label is accessible, dismissible and self-contained") {
    val label = SwebserverHandler.DevServerLabelScript
    assert(label.contains("aria-label="))
    assert(label.contains("sessionStorage"))
    assert(label.contains("position:fixed"))
    assert(label.contains("prefers-color-scheme: dark"))
    assert(!label.contains("http://") && !label.contains("https://"), "label must not load external resources")
    assert(!label.contains("src="), "label must not load external resources")
  }

  test("appends snippets when there is no </body>") {
    val html = "<p>fragment</p>"
    val result = SwebserverHandler.transformHtml(html)
    assert(result.startsWith(html))
    assert(result.contains(SwebserverHandler.DevServerLabelId))
  }

  test("injects before the last </body> only") {
    val html = "<body><pre>&lt;/body&gt; </body></pre></body>"
    val result = SwebserverHandler.transformHtml(html)
    assert(result.endsWith("</body>"))
    assert(result.indexOf(SwebserverHandler.DevServerLabelId) > html.indexOf("</pre>"))
  }

  test("default 404 page escapes the path") {
    val html = SwebserverHandler.defaultNotFoundHtml("/<script>alert(1)</script>")
    assert(!html.contains("<script>"), html)
    assert(html.contains("/&lt;script&gt;"), html)
  }

  test("error event keeps all lines of the message") {
    assertEquals(
      LiveReload.errorEvent("first\n\r\nthird"),
      "event: build-error\ndata: first\ndata: \ndata: third\n\n"
    )
  }
}
