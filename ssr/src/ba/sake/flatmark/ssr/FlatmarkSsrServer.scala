package ba.sake.flatmark.ssr

import ba.sake.sharaf.*
import ba.sake.sharaf.potateh.PotatehSharafServer

object FlatmarkSsrServer {

  /** Serves the SSR routes, plus the JS bundles from the `public` classpath folder. Binds to a random free port. */
  def apply(): PotatehSharafServer = {
    val handler = SharafHandler.exceptions(
      SharafHandler.routes(routes, SharafHandler.classpathResources("public"))
    )
    PotatehSharafServer(handler, "localhost", 0)
  }
}
