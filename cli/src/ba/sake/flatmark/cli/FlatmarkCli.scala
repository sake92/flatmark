package ba.sake.flatmark.cli

import java.time.Duration
import scala.util.Try
import scala.util.control.NonFatal
import org.slf4j.LoggerFactory
import ba.sake.flatmark.SiteInitializer
import ba.sake.flatmark.check.SiteChecker
import ba.sake.flatmark.generation.{FlatmarkGenerator, GenerationMode}
import ba.sake.flatmark.ssr.{FlatmarkSsrServer, WebDriverHolder}
import ba.sake.sharaf.potateh.PotatehSharafServer
import ba.sake.swebserver.Swebserver

object FlatmarkCli {

  /** `serve` logs its URL again after this many regenerations. */
  private val LogUrlEvery = 10

  /** One save often comes as several change events, so `serve` waits for this long without changes. */
  private val ChangesQuietPeriod = Duration.ofMillis(200)

  /** ... but not longer than this, so files that change all the time can't block it. */
  private val ChangesMaxWait = Duration.ofSeconds(2)
}

class FlatmarkCli(
    siteRootFolder: os.Path,
    host: String,
    requestedPort: Option[Int],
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
    FlatmarkGenerator.siteFolderProblem(siteRootFolder).foreach(exitWithError)
    // we reuse the servers, but NOT the webdriver, because it can accidentally keep the browser open
    val PreviewServer(flatmarkServer, port) = startFlatmarkServer()
    val siteUrl = BrowserOpener.serverUrl(host, port)
    val flatmarkSsrServer = startFlatmarkSsrServer()
    val ssrServerUrl = s"http://localhost:${flatmarkSsrServer.port}"

    // watch before the initial generation, so files saved during it are not missed
    val changes = ChangeBatches(FlatmarkCli.ChangesQuietPeriod, FlatmarkCli.ChangesMaxWait)
    val watcher = os.watch.watch(
      Seq(siteRootFolder),
      changed => {
        val relevantFiles = changed.filter(ChangeBatches.isRelevant(siteRootFolder, _))
        if relevantFiles.nonEmpty then changes.add(relevantFiles)
      }
    )
    Runtime.getRuntime.addShutdownHook(new Thread(() => {
      Try(watcher.close()) // just in case smh fails..
      Try(flatmarkSsrServer.stop())
      Try(flatmarkServer.stop())
      ()
    }))

    // initial generation
    logger.info(s"Generating site in '${siteRootFolder}'")
    generatePreview(flatmarkServer, ssrServerUrl, siteUrl)
      .foreach(seconds => logger.info(s"Site generated in ${seconds} s"))
    logger.info(s"Serving at ${siteUrl}")
    if openBrowser then BrowserOpener.open(siteUrl)

    // runs until the process is stopped
    var regenerationCount = 0
    while true do {
      val changedFiles = changes.next()
      try
        generatePreview(flatmarkServer, ssrServerUrl, siteUrl).foreach { seconds =>
          logger.info(s"Regenerated in ${seconds} s (${ChangeBatches.describe(siteRootFolder, changedFiles)})")
        }
      catch { case NonFatal(e) => logger.error("Error during regeneration", e) }
      regenerationCount += 1
      // repeated now and then, because the regeneration logs push it out of sight
      if regenerationCount % FlatmarkCli.LogUrlEvery == 0 then logger.info(s"Serving at ${siteUrl}")
    }
  }

  /** Generates the preview, and shows the error in open pages if it fails.
    * @return
    *   duration in seconds, or None if it failed
    */
  private def generatePreview(server: Swebserver, ssrServerUrl: String, siteUrl: String): Option[Double] = {
    val startAtMillis = System.currentTimeMillis()
    val webDriverHolder = WebDriverHolder()
    val generator = previewGenerator(ssrServerUrl, webDriverHolder, siteUrl)
    val result =
      try generator.tryGenerate(siteRootFolder, useCache)
      finally webDriverHolder.quit()
    result match {
      case Left(error) =>
        server.showError(error)
        None
      case Right(_) =>
        server.clearError()
        Some((System.currentTimeMillis() - startAtMillis).toDouble / 1000)
    }
  }

  private def exitWithError(message: String): Nothing = {
    logger.error(message)
    sys.exit(1)
  }

  /** The preview is served by the local server, so its links point there, not to the configured `base_url`. */
  private def previewGenerator(
      ssrServerUrl: String,
      webDriverHolder: WebDriverHolder,
      siteUrl: String
  ): FlatmarkGenerator =
    FlatmarkGenerator(
      ssrServerUrl,
      webDriverHolder,
      updateTheme,
      GenerationMode.Preview,
      baseUrlOverride = Some(siteUrl)
    )

  private def startFlatmarkServer(): PreviewServer = {
    logger.debug("Flatmark server starting...")
    val generatedSiteFolder = siteRootFolder / GenerationMode.Preview.outputFolderName
    if !os.exists(generatedSiteFolder) then os.makeDir(generatedSiteFolder)
    val started = PreviewServer.start(generatedSiteFolder, host, requestedPort).fold(exitWithError, identity)
    if requestedPort.isEmpty && started.port != PreviewServer.DefaultPort then
      logger.info(s"Port ${PreviewServer.DefaultPort} is already in use, using ${started.port} instead")
    logger.info(s"Flatmark server started at http://${host}:${started.port}")
    started
  }

  private def startFlatmarkSsrServer(): PotatehSharafServer = {
    logger.debug("Flatmark SSR server starting...")
    val server = FlatmarkSsrServer()
    server.start()
    logger.debug(s"Flatmark SSR server started at http://localhost:${server.port}")
    server
  }
}
