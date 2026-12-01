package ba.sake.flatmark.feed

/** Minimal XML tree with a serializer that escapes all text and attribute values.
  *
  * Characters that are not allowed in XML 1.0 (e.g. most C0 control characters) are dropped, so the output is always
  * well-formed regardless of page content.
  */
private[flatmark] enum Xml {
  case Elem(name: String, attributes: Seq[(String, String)], children: Seq[Xml])
  case Text(value: String)
}

private[flatmark] object Xml {

  def elem(name: String, attributes: (String, String)*)(children: Xml*): Xml =
    Elem(name, attributes, children)

  def text(name: String, value: String, attributes: (String, String)*): Xml =
    Elem(name, attributes, Seq(Text(value)))

  def render(root: Xml): String = {
    val sb = new StringBuilder("""<?xml version="1.0" encoding="UTF-8"?>""")
    sb.append('\n')
    write(sb, root, indent = 0)
    sb.toString
  }

  private def write(sb: StringBuilder, node: Xml, indent: Int): Unit = node match {
    case Text(value) =>
      escape(sb, value, attribute = false)
    case Elem(name, attributes, children) =>
      sb.append("  " * indent).append('<').append(name)
      attributes.foreach { case (key, value) =>
        sb.append(' ').append(key).append("=\"")
        escape(sb, value, attribute = true)
        sb.append('"')
      }
      if children.isEmpty then sb.append("/>\n")
      else if children.forall(_.isInstanceOf[Text]) then {
        sb.append('>')
        children.foreach(write(sb, _, indent))
        sb.append("</").append(name).append(">\n")
      } else {
        sb.append(">\n")
        children.foreach(write(sb, _, indent + 1))
        sb.append("  " * indent).append("</").append(name).append(">\n")
      }
  }

  private[flatmark] def escape(sb: StringBuilder, value: String, attribute: Boolean): Unit =
    value.codePoints().forEach { cp =>
      cp match {
        case '&'                    => sb.append("&amp;")
        case '<'                    => sb.append("&lt;")
        case '>'                    => sb.append("&gt;")
        case '"' if attribute       => sb.append("&quot;")
        case '\n' if attribute      => sb.append("&#10;")
        case '\r'                   => sb.append("&#13;")
        case '\t' if attribute      => sb.append("&#9;")
        case _ if isAllowedChar(cp) => sb.appendAll(Character.toChars(cp))
        case _                      => () // not representable in XML 1.0, drop it
      }
    }

  private def isAllowedChar(cp: Int): Boolean =
    cp == 0x9 || cp == 0xa || cp == 0xd ||
      (cp >= 0x20 && cp <= 0xd7ff) ||
      (cp >= 0xe000 && cp <= 0xfffd) ||
      (cp >= 0x10000 && cp <= 0x10ffff)
}
