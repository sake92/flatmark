package ba.sake.flatmark.cli

class BrowserOpenerSuite extends munit.FunSuite {

  test("serverUrl keeps regular hosts") {
    assertEquals(BrowserOpener.serverUrl("localhost", 5555), "http://localhost:5555")
    assertEquals(BrowserOpener.serverUrl("127.0.0.1", 8080), "http://127.0.0.1:8080")
    assertEquals(BrowserOpener.serverUrl("example.local", 80), "http://example.local:80")
  }

  test("serverUrl maps wildcard addresses to localhost") {
    assertEquals(BrowserOpener.serverUrl("0.0.0.0", 5555), "http://localhost:5555")
    assertEquals(BrowserOpener.serverUrl("::", 5555), "http://localhost:5555")
    assertEquals(BrowserOpener.serverUrl("", 5555), "http://localhost:5555")
  }

  test("serverUrl brackets IPv6 literals") {
    assertEquals(BrowserOpener.serverUrl("::1", 5555), "http://[::1]:5555")
    assertEquals(BrowserOpener.serverUrl("[::1]", 5555), "http://[::1]:5555")
  }

  test("fallbackCommand per OS") {
    val url = "http://localhost:5555"
    assertEquals(BrowserOpener.fallbackCommand("Mac OS X", url), Some(Seq("open", url)))
    assertEquals(BrowserOpener.fallbackCommand("Linux", url), Some(Seq("xdg-open", url)))
    assertEquals(
      BrowserOpener.fallbackCommand("Windows 11", url),
      Some(Seq("rundll32", "url.dll,FileProtocolHandler", url))
    )
    assertEquals(BrowserOpener.fallbackCommand("SomethingElse", url), None)
  }

  test("isLikelyHeadless") {
    assert(BrowserOpener.isLikelyHeadless(Map("CI" -> "true"), "Mac OS X"))
    assert(!BrowserOpener.isLikelyHeadless(Map("CI" -> "false"), "Mac OS X"))
    assert(!BrowserOpener.isLikelyHeadless(Map.empty, "Mac OS X"))
    assert(!BrowserOpener.isLikelyHeadless(Map.empty, "Windows 11"))
    assert(BrowserOpener.isLikelyHeadless(Map.empty, "Linux"))
    assert(!BrowserOpener.isLikelyHeadless(Map("DISPLAY" -> ":0"), "Linux"))
    assert(!BrowserOpener.isLikelyHeadless(Map("WAYLAND_DISPLAY" -> "wayland-0"), "Linux"))
  }
}
