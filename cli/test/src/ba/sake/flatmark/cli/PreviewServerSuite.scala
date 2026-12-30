package ba.sake.flatmark.cli

import java.net.{InetAddress, ServerSocket}

class PreviewServerSuite extends munit.FunSuite {

  test("uses the next free port when none was requested") {
    withBusyPort { busyPort =>
      val started = start(requestedPort = None, defaultPort = busyPort).fold(fail(_), identity)
      try assert(started.port > busyPort, started.port)
      finally started.server.stop()
    }
  }

  test("reports a requested port that is in use") {
    withBusyPort { busyPort =>
      start(requestedPort = Some(busyPort), defaultPort = busyPort) match {
        case Left(error)    => assert(error.contains(s"Port ${busyPort} is already in use"), error)
        case Right(started) =>
          started.server.stop()
          fail("should not start on a busy port")
      }
    }
  }

  private def start(requestedPort: Option[Int], defaultPort: Int) =
    PreviewServer.start(os.temp.dir(), "localhost", requestedPort, defaultPort)

  private def withBusyPort(test: Int => Unit): Unit = {
    val socket = ServerSocket(0, 50, InetAddress.getByName("localhost"))
    try test(socket.getLocalPort)
    finally socket.close()
  }
}
