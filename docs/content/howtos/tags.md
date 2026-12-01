---
title: Tag pages and list them by tag
description: Assign tags to pages and generate tag listing pages
---

# {{page.title}}

Assign tags in a page's front matter:

```yaml
---
title: Pattern matching in Scala
tags: [scala, tutorial]
---
```

Optionally give tags a label and description in `_config.yaml`. A tag that is not configured uses its key as its label:

```yaml
tags:
  scala:
    label: Scala
    description: Articles about the Scala language
```

## Show a page's tags

Every page object has a `tags` list, including the items of `paginator.items`:

```html
{% raw %}{% for tag in page.tags %}
  {% if tag.url %}<a href="{{ tag.url }}">{{ tag.label }}</a>{% else %}{{ tag.label }}{% endif %}
{% endfor %}{% endraw %}
```

## Generate tag pages

Create `_layouts/tag.html` in the site or theme. Flatmark then writes `_site/tags/<tag>.html` for every tag used by at
least one page, and sets `tag.url` to its URL. On a tag page, `page.tag` is the tag being listed and
`paginator.items` holds its pages, newest first:

```html
{% raw %}{% extends "base.html" %}
{% block content %}
  <h1>{{ page.tag.label }}</h1>
  <p>{{ page.tag.description }}</p>
  <ul>
  {% for item in paginator.items %}
    <li><a href="{{ item.url }}">{{ item.title }}</a></li>
  {% endfor %}
  </ul>
{% endblock %}{% endraw %}
```

To list all tags, create `_layouts/tags.html`. Flatmark writes it to `_site/tags/index.html`:

```html
{% raw %}{% extends "base.html" %}
{% block content %}
  <ul>
  {% for key, tag in site.tags.items() %}
    {% if tag.items %}<li><a href="{{ tag.url }}">{{ tag.label }}</a> ({{ tag.items | length }})</li>{% endif %}
  {% endfor %}
  </ul>
{% endblock %}{% endraw %}
```

In a multilingual site, each language gets its own tag pages, such as `_site/bs/tags/scala.html`, listing only pages in
that language.

To replace a generated page with your own, create a content file at the same path, such as `content/tags/scala.md`.
