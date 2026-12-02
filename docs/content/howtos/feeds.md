---
title: Publish Atom and RSS feeds
description: Generate Atom and RSS feeds for your site, languages and categories
---

# {{page.title}}

Feeds are off by default. Turn them on with `feed.enabled: true`. They need absolute URLs, so also set an absolute
`base_url` in `_config.yaml`:

```yaml
base_url: https://example.com
timezone: Europe/Sarajevo

categories:
  blog:
    label: Blog

feed:
  enabled: true
  limit: 20
  full_content: false
  categories: true
```

You can also leave `base_url` out and set the `FLATMARK_BASE_URL` environment variable when building.
Without either, Flatmark generates no feeds and logs a warning.

Give every post a `publish_date`. Feeds include only category pages that have one, newest first:

```yaml
---
title: My first post
description: Shown as the feed item summary
publish_date: 2025-01-01 11:11
---
```

Build the site:

```shell
flatmark build
```

Flatmark writes these files:

| File | Contents |
|---|---|
| `_site/feed.xml` (Atom), `_site/rss.xml` (RSS 2.0) | Posts from all categories in the default language |
| `_site/<category>/feed.xml`, `_site/<category>/rss.xml` | Posts from one category |
| `_site/<lang>/feed.xml`, `_site/<lang>/rss.xml` | Posts in a translation language |
| `_site/<lang>/<category>/feed.xml`, `_site/<lang>/<category>/rss.xml` | Posts from one category in a translation |

Each item has a title, an absolute link, the publish date with the site time zone offset, and a summary. The summary
is the page's `description` or, when that is empty, the beginning of the page text. Set `feed.full_content: true` to
include the full rendered HTML too. To skip per-category feeds, set `feed.categories: false`.

## Advertise the feeds in your theme

Feed URLs are available as `site.feed` and `site.categories.<key>.feed`. To let browsers and feed readers find them,
add links like these to your layout's `<head>`:

```html
{% raw %}
{{ '{%' }} if site.feed.enabled %}
<link rel="alternate" type="application/atom+xml" title="{{ '{{' }} site.name }}" href="{{ '{{' }} site.feed.atom_url }}">
<link rel="alternate" type="application/rss+xml" title="{{ '{{' }} site.name }}" href="{{ '{{' }} site.feed.rss_url }}">
{{ '{%' }} endif %}
{% endraw %}
```

See the [template context reference](/reference/template-context.html) for all fields.
