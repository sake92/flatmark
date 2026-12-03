package ba.sake.swebserver

import mainargs.{ParserForMethods, arg, main}

object Main {

  @main
  def run(
      @arg(short = 'd', doc = "Path to folder to serve, default is current folder")
      directory: String = ".",
      @arg(short = 'h', doc = "Server host, default is localhost")
      host: String = "localhost",
      @arg(short = 'p', doc = "Server port, default is 5555")
      port: Int = 5555
  ): Unit = {
    val baseFolder = os.Path(directory, os.pwd)
    Swebserver(baseFolder, host, port).start()
    println(s"HTTP server started on http://${host}:${port} ; Watching files in: ${baseFolder}")
  }

  def main(args: Array[String]): Unit = ParserForMethods(this).runOrExit(args.toIndexedSeq)
}
