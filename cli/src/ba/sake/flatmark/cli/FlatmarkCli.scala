package ba.sake.flatmark.cli

import scala.util.Try
import org.slf4j.LoggerFactory
import ba.sake.flatmark.SiteInitializer
import ba.sake.flatmark.check.SiteChecker
import ba.sake.flatmark.generation.{FlatmarkGenerator, GenerationMode}
import ba.sake.flatmark.ssr.{FlatmarkSsrServer, WebDriverHolder}
import ba.sake.sharaf.*
import ba.sake.sharaf.potateh.PotatehSharafServer
import ba.sake.swebserver.Swebserver

object FlatmarkCli {

  /** `serve` logs its URL again after this many regenerations. */
  private val LogUrlEvery = 10
}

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
    logger.info(s"Generating site in '${siteRootFolder}'")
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
    logger.info(s"Generating site in '${siteRootFolder}'")
    generatePreview(ssrServerUrl)
    logServingUrl()
    if openBrowser then BrowserOpener.open(BrowserOpener.serverUrl(host, port))

    var regenerationCount = 0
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
          generatePreview(ssrServerUrl)
          regenerationCount += 1
          // repeated now and then, because the regeneration logs push it out of sight
          if regenerationCount % FlatmarkCli.LogUrlEvery == 0 then logServingUrl()
        }
      }
    )
    Runtime.getRuntime.addShutdownHook(new Thread(() => {
      Try(flatmarkSsrServer.stop()) // just in case smh fails..
      Try(flatmarkServer.stop())
      ()
    }))
  }

  private def generatePreview(ssrServerUrl: String): Unit = {
    val webDriverHolder = WebDriverHolder()
    val generator = previewGenerator(ssrServerUrl, webDriverHolder)
    try generator.generate(siteRootFolder, useCache)
    finally webDriverHolder.quit()
  }

  private def logServingUrl(): Unit =
    logger.info(s"Serving at ${BrowserOpener.serverUrl(host, port)}")

  /** The preview is served by the local server, so its links point there, not to the configured `base_url`. */
  private def previewGenerator(ssrServerUrl: String, webDriverHolder: WebDriverHolder): FlatmarkGenerator =
    FlatmarkGenerator(
      ssrServerUrl,
      webDriverHolder,
      updateTheme,
      GenerationMode.Preview,
      baseUrlOverride = Some(BrowserOpener.serverUrl(host, port))
    )

  private def startFlatmarkServer(): Swebserver = {
    logger.debug("Flatmark server starting...")
    val generatedSiteFolder = siteRootFolder / GenerationMode.Preview.outputFolderName
    if !os.exists(generatedSiteFolder) then os.makeDir(generatedSiteFolder)
    val notFoundHandler: SharafHandler = context =>
      // TODO use 404.html from the preview folder if exists
      Response
        .withBody(s"404 Not Found: ${context.params.path.segments.mkString("/")}")
        .withStatus(sttp.model.StatusCode.NotFound)
        .settingHeader("content-type", "text/html")
    val server = Swebserver(generatedSiteFolder, host, port, notFoundHandler)
    server.start()
    logger.info(s"Flatmark server started at http://${host}:${port}")
    server
  }

  private def startFlatmarkSsrServer(): PotatehSharafServer = {
    logger.debug("Flatmark SSR server starting...")
    val server = FlatmarkSsrServer()
    server.start()
    logger.debug(s"Flatmark SSR server started at http://localhost:${server.port}")
    server
  }
}
