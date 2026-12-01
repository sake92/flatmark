package ba.sake.flatmark.cli

import scala.util.Try
import org.slf4j.LoggerFactory
import io.undertow.Undertow
import io.undertow.server.handlers.resource.{PathResourceManager, ResourceHandler}
import io.undertow.Handlers
import ba.sake.flatmark.SiteInitializer
import ba.sake.flatmark.check.SiteChecker
import ba.sake.flatmark.generation.{FlatmarkGenerator, GenerationMode}
import ba.sake.flatmark.ssr.WebDriverHolder
import ba.sake.sharaf.*
import ba.sake.sharaf.undertow.*
import ba.sake.swebserver.SwebserverFileHandler
import ba.sake.swebserver.SwebserverWebSocketConnectionCallback

import java.time.Instant
import java.util.concurrent.atomic.AtomicReference
import io.undertow.server.handlers.BlockingHandler

class FlatmarkCli(
    siteRootFolder: os.Path,
    host: String,
    port: Int,
    useCache: Boolean,
    updateTheme: Boolean,
    openBrowser: Boolean = false
) {
  private val logger = LoggerFactory.getLogger(getClass.getName)

  def init(): Unit =
    SiteInitializer.init(siteRootFolder) match {
      case Left(error) =>
        logger.error(error)
        System.exit(1)
      case Right(files) =>
        println(s"Created a Flatmark site in ${siteRootFolder}:")
        files.foreach(f => println(s"  ${f.relativeTo(siteRootFolder)}"))
        val cdHint =
          if siteRootFolder == os.pwd then ""
          else if siteRootFolder.startsWith(os.pwd) then s"cd ${siteRootFolder.relativeTo(os.pwd)} && "
          else s"cd ${siteRootFolder} && "
        println(s"\nNext: ${cdHint}flatmark serve")
    }

  def build(): Unit =
    if !generate() then System.exit(1)

  def check(): Unit = {
    if !generate() then System.exit(1)
    logger.info("Checking generated site")
    val report = SiteChecker.check(siteRootFolder)
    println(SiteChecker.format(report))
    if report.hasErrors then System.exit(1)
  }

  private def generate(): Boolean = {
    logger.info("Flatmark build started")
    val startAtMillis = System.currentTimeMillis()
    val webDriverHolder = WebDriverHolder()
    val flatmarkSsrServer = startFlatmarkSsrServer()
    val ssrServerUrl = s"http://localhost:${flatmarkSsrServer.port}"
    val generator = FlatmarkGenerator(ssrServerUrl, webDriverHolder, updateTheme, GenerationMode.Build)
    val success =
      try generator.generate(siteRootFolder, useCache)
      finally
        flatmarkSsrServer.stop()
        webDriverHolder.quit()
    val finishAtMillis = System.currentTimeMillis()
    val totalSeconds = (finishAtMillis - startAtMillis).toDouble / 1000
    if success then logger.info(s"Flatmark build finished successfully in ${totalSeconds} s")
    else logger.error(s"Flatmark build failed after ${totalSeconds} s")
    success
  }

  def serve(): Unit = {
    logger.info("Flatmark serve started")
    // we reuse the servers, but NOT the webdriver, because it can accidentally keep the browser open
    val flatmarkServer = startFlatmarkServer()
    val flatmarkSsrServer = startFlatmarkSsrServer()
    val ssrServerUrl = s"http://localhost:${flatmarkSsrServer.port}"

    // initial generation
    locally {
      val webDriverHolder = WebDriverHolder()
      val generator = FlatmarkGenerator(ssrServerUrl, webDriverHolder, updateTheme, GenerationMode.Preview)
      try generator.generate(siteRootFolder, useCache)
      finally webDriverHolder.quit()
    }
    if openBrowser then BrowserOpener.open(BrowserOpener.serverUrl(host, port))

    os.watch.watch(
      Seq(siteRootFolder),
      changed => {
        val relevantFiles = changed.filterNot(p =>
          p.startsWith(siteRootFolder / ".flatmark-cache") ||
            p.startsWith(siteRootFolder / GenerationMode.Build.outputFolderName) ||
            p.startsWith(siteRootFolder / GenerationMode.Preview.outputFolderName)
        )
        if relevantFiles.nonEmpty then {
          logger.info(s"Detected changes, regenerating...")
          val webDriverHolder = WebDriverHolder()
          val generator = FlatmarkGenerator(ssrServerUrl, webDriverHolder, updateTheme, GenerationMode.Preview)
          try generator.generate(siteRootFolder, useCache)
          finally webDriverHolder.quit()
        }
      }
    )
    Runtime.getRuntime.addShutdownHook(new Thread(() => {
      Try(flatmarkSsrServer.stop()) // just in case smh fails..
      Try(flatmarkServer.stop())
      ()
    }))
  }

  private def startFlatmarkServer(): Undertow = {
    logger.debug("Flatmark server starting...")
    val generatedSiteFolder = siteRootFolder / GenerationMode.Preview.outputFolderName
    if !os.exists(generatedSiteFolder) then os.makeDir(generatedSiteFolder)
    val notFoundHandler = SharafUndertowHandler(SharafHandler.routes(Routes { case GET -> notFoundPath =>
      // TODO use 404.html from the preview folder if exists
      Response
        .withBody(s"404 Not Found: ${notFoundPath.segments.mkString("/")}")
        .withStatus(sttp.model.StatusCode.NotFound)
        .settingHeader("content-type", "text/html")
    }))
    val resourceManager = PathResourceManager(generatedSiteFolder.wrapped)
    val fallbackResourceHandler =
      ResourceHandler(resourceManager, new BlockingHandler(notFoundHandler))
        .setDirectoryListingEnabled(true)
    val fileHandler = SwebserverFileHandler(generatedSiteFolder, host, port, fallbackResourceHandler)
    val lastChangeAt = new AtomicReference(Instant.now())
    val websocketHandler = Handlers.websocket(SwebserverWebSocketConnectionCallback(lastChangeAt))
    val server = Undertow
      .builder()
      .addHttpListener(port, host)
      .setHandler(
        Handlers
          .path()
          .addPrefixPath("/ws", websocketHandler)
          .addPrefixPath("/", fileHandler)
      )
      .build()
    server.start()
    os.watch.watch(
      Seq(generatedSiteFolder),
      _ => lastChangeAt.set(Instant.now())
    )
    logger.info(s"Flatmark server started at http://${host}:${port}")
    server
  }

  private def startFlatmarkSsrServer(): UndertowSharafServer = {
    logger.debug("Flatmark SSR server starting...")
    val server = UndertowSharafServer(ba.sake.flatmark.ssr.routes, "localhost")
    server.start()
    logger.debug(s"Flatmark SSR server started at http://localhost:${server.port}")
    server
  }
}
