package ba.sake.flatmark.templates

import ba.sake.flatmark.markdown.FlatmarkMarkdownRenderer

import java.util as ju
import java.util.Locale
import scala.jdk.CollectionConverters.*
import scala.jdk.OptionConverters.*
import org.slf4j.LoggerFactory
import com.hubspot.jinjava.{Jinjava, JinjavaConfig}
import com.hubspot.jinjava.interpret.{FatalTemplateErrorsException, TemplateError}
import com.hubspot.jinjava.loader.{CascadingResourceLocator, FileLocator}
import ba.sake.flatmark.{FlatmarkException, FrontMatterUtils}

class FlatmarkTemplateHandler(
    flatmarkClassLoader: ClassLoader,
    siteRootFolder: os.Path,
    themeFolder: Option[os.Path],
    markdownRenderer: FlatmarkMarkdownRenderer
) {

  private val logger = LoggerFactory.getLogger(getClass.getName)
  private val NestedError = """(?s)Error in `([^`]+)` on line (\d+): (.*)""".r

  // Lookup order for {% include %} and {% extends %}: includes before layouts, so an include is never shadowed by a
  // same-named layout (e.g. "tags.html"); site before theme. The root folders come last, which allows explicit paths
  // like "_includes/tags.html" or "_layouts/base.html".
  private val resourceFolders =
    Seq(siteRootFolder / "_includes", siteRootFolder / "_layouts") ++
      themeFolder.toSeq.flatMap(tf => Seq(tf / "_includes", tf / "_layouts")) ++
      Seq(siteRootFolder) ++ themeFolder.toSeq

  // Templates are rendered once. Without this, Jinjava re-renders `{{ ... }}` / `{% ... %}` found in the *output* of an
  // expression, e.g. a literal code sample inside `page.content` when a layout prints it.
  private val jinjava = new Jinjava(JinjavaConfig.newBuilder().withNestedInterpretationEnabled(false).build())
  jinjava.setResourceLocator(
    new CascadingResourceLocator(
      resourceFolders.filter(os.exists).map(_.wrapped.toFile).map(new FileLocator(_))*
    )
  )
  jinjava.getGlobalContext.registerFilter(
    JinjaMarkdownFilter(markdownRenderer)
  )

  private val layoutLocations =
    Seq(siteRootFolder / "content", siteRootFolder / "_layouts") ++
      themeFolder.toSeq.map(_ / "_layouts")

  def render(templateName: String, context: ju.Map[String, Object], locale: Locale): String = {
    logger.debug(s"Rendering '${templateName}' with context: ${context}")
    val templatePath = locally {
      layoutLocations.map(_ / os.RelPath(templateName)).find(os.exists).getOrElse {
        throw FlatmarkException(s"Template '$templateName' not found in content/ or _layouts/ or theme _layouts/.")
      }
    }
    val rawTemplate = os.read(templatePath)
    val (_, template, lineOffset) = FrontMatterUtils.extractWithLineOffset(rawTemplate)
    try jinjava.render(template, context)
    catch {
      case e: FatalTemplateErrorsException =>
        throw FlatmarkException(describeErrors(templatePath, lineOffset, e), e)
    }
  }

  /** One line per error: `file:line: message`. Errors inside an included or extended template name that template. */
  private def describeErrors(templatePath: os.Path, lineOffset: Int, e: FatalTemplateErrorsException): String = {
    val errors = e.getErrors.asScala.toSeq
    if errors.isEmpty then s"${displayPath(templatePath)}: ${e.getMessage}"
    else errors.map(describeError(templatePath, lineOffset, _)).mkString("\n")
  }

  private def describeError(templatePath: os.Path, lineOffset: Int, error: TemplateError): String =
    error.getMessage match {
      // errors inside an included/extended template carry their real location in the message
      case NestedError(name, line, message) => s"${templateDisplayName(name)}:${line}: ${message}"
      case message                          =>
        val location = error.getSourceTemplate.toScala.filter(_.nonEmpty) match {
          case Some(name) => templateDisplayName(name)
          case None       => displayPath(templatePath)
        }
        val line = if error.getLineno > 0 then s":${error.getLineno + lineOffset}" else ""
        s"${location}${line}: ${message}"
    }

  /** Maps a template name used in include/extends to its file, e.g. "nav.html" -> "_includes/nav.html". */
  private def templateDisplayName(name: String): String =
    resourceFolders.map(_ / os.RelPath(name)).find(os.exists).map(displayPath).getOrElse(name)

  private def displayPath(path: os.Path): String =
    if path.startsWith(siteRootFolder) then path.relativeTo(siteRootFolder).toString else path.toString

}
