package ba.sake.flatmark.templates

import ba.sake.flatmark.markdown.FlatmarkMarkdownRenderer

import java.util as ju
import java.util.Locale
import org.slf4j.LoggerFactory
import com.hubspot.jinjava.{Jinjava, JinjavaConfig}
import com.hubspot.jinjava.loader.{CascadingResourceLocator, FileLocator}
import ba.sake.flatmark.{FlatmarkException, FrontMatterUtils}

class FlatmarkTemplateHandler(
    flatmarkClassLoader: ClassLoader,
    siteRootFolder: os.Path,
    themeFolder: Option[os.Path],
    markdownRenderer: FlatmarkMarkdownRenderer
) {

  private val logger = LoggerFactory.getLogger(getClass.getName)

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
    val (_, template) = FrontMatterUtils.extract(rawTemplate)
    jinjava.render(template, context)
  }

}
