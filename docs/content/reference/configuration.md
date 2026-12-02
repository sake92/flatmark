---
title: Configuration
description: Flatmark site and page configuration reference
---

# {{page.title}}

Flatmark configuration keys use `snake_case`.

## Site configuration

Site configuration is read from `_config.yaml` in the site root. Every key is optional.

| Key | Type | Default | Description |
|---|---|---|---|
| `name` | string | `My Site` | Site name exposed as `site.name`. |
| `description` | string | empty | Site description exposed as `site.description`. |
| `base_url` | string or null | null | URL prefix added to root-relative links and generated page URLs. |
| `image` | string or null | null | Default social preview image for pages without their own `image`. Resolved relative to the site root. |
| `image_alt` | string or null | null | Alt text for the default `image`. |
| `lang` | language tag | `en` | Default content language. |
| `timezone` | time-zone ID | system default | Zone applied to page `publish_date` values. |
| `theme` | object | see below | Theme source and enablement. |
| `search` | object | see below | Search-index generation. |
| `feed` | object | see below | Atom and RSS feed generation. |
| `categories` | mapping | empty | Category keys and their labels. |
| `tags` | mapping | empty | Tag keys and their labels. Pages may also use tags that are not configured here. |
| `code_highlight` | object | see below | Code highlighting during the build. |
| `math_highlight` | object | see below | Math rendering during the build. |

Example:

```yaml
name: My site
description: Notes and articles
base_url: https://example.com/docs
image: images/social-card.png
image_alt: Example site logo
lang: en
timezone: Europe/Sarajevo

theme:
  enabled: true
  source: https://github.com/sake92/flatmark-themes?branch=main&folder=default

search:
  enabled: true
feed:
  enabled: true
  limit: 20
code_highlight:
  enabled: true
math_highlight:
  enabled: true

categories:
  blog:
    label: Blog
    description: Recent articles

tags:
  scala:
    label: Scala
    description: Articles about Scala
```

### Theme

| Key | Type | Default | Description |
|---|---|---|---|
| `theme.enabled` | boolean | `true` | Enables theme loading. |
| `theme.source` | string | Flatmark's default remote theme | Local theme name or HTTP(S) Git repository URL. |

See the [themes reference](/reference/themes.html) for source URL parameters and override behavior.

### Feature switches

| Key | Type | Default | Description |
|---|---|---|---|
| `search.enabled` | boolean | `true` | Generates `_site/search/entries.json`. |
| `code_highlight.enabled` | boolean | `true` | Exposed as `site.code_highlight.enabled` for themes. |
| `math_highlight.enabled` | boolean | `true` | Exposed as `site.math_highlight.enabled` for themes. |

### Feeds

| Key | Type | Default | Description |
|---|---|---|---|
| `feed.enabled` | boolean | `false` | Generates Atom (`feed.xml`) and RSS 2.0 (`rss.xml`) feeds. Off by default. Requires an absolute `base_url`. |
| `feed.limit` | positive integer | `20` | Maximum number of items in each feed. |
| `feed.full_content` | boolean | `false` | Adds the full rendered HTML of each page (Atom `content`, RSS `content:encoded`). |
| `feed.categories` | boolean | `true` | Also generates a feed for each category. |

Feeds contain absolute URLs, so `base_url` (or `FLATMARK_BASE_URL`) must be an absolute `http` or `https` URL. When it
is missing, Flatmark skips the feeds and logs a warning. See the [feeds how-to](/howtos/feeds.html) for output paths.

### Categories and tags

Each entry in `categories` and `tags` has a required `label` and an optional `description`, which defaults to an empty
string. A category appears in a language's template context only when that language contains the category's `index.md`
or `index.html`.

Pages assign tags with the `tags` front-matter key. Configuring a tag is optional: an unconfigured tag uses its key as
its label and an empty description. Tag keys become file names of generated tag pages, so they must be non-blank, must
not contain `/` or `\`, must not have leading or trailing whitespace, and must not be `.` or `..`. See
[Tag pages](/howtos/tags.html).

### Base URL environment fallback

`FLATMARK_BASE_URL` supplies `base_url` when the key is absent from `_config.yaml`. A configured `base_url` takes
precedence. Trailing `/` characters are removed from the resolved value.

## Page configuration

Page configuration is YAML front matter at the beginning of a Markdown or HTML content file. The opening and closing
`---` delimiters are required when front matter is present.

| Key | Type | Default | Description |
|---|---|---|---|
| `layout` | string or null | `index.html` for index pages; `page.html` otherwise | Layout template name. |
| `title` | string | `Untitled` | Page title. |
| `description` | string | empty | Page description. |
| `publish_date` | local date-time or null | null | Date and time (`yyyy-MM-dd HH:mm`) interpreted in the site time zone. A future date makes the page scheduled. |
| `draft` | boolean | `false` | Marks the page as a draft. |
| `image` | string or null | site `image` | Social preview image. Relative paths resolve against the page URL; `/`-prefixed paths against `base_url`. |
| `image_alt` | string or null | site `image_alt` when the site image is used | Alt text for `image`. |
| `ext` | string or null | `html` | Generated filename extension. Must be one path segment. |
| `tags` | list of strings | empty | Tag keys assigned to the page. Exposed as `page.tags`. |
| `pagination` | object | see below | Pagination behavior for index pages. |
| `theme_props` | string mapping | empty | Theme-specific values exposed as `page.theme_props`. |

Example:

```yaml
---
title: Recent posts
description: The latest articles
publish_date: 2025-01-01 11:11
image: cover.png
image_alt: A stack of newspapers
layout: index.html
ext: html
tags: [scala, tutorial]
pagination:
  enabled: true
  per_page: 10
  sort_by: -publish_date
theme_props:
  show_author: "true"
---
```

### Drafts and scheduled pages

A page is **unpublished** when either:

- its front matter has `draft: true` (reason `draft`), or
- its `publish_date`, interpreted in the site `timezone`, is later than the moment generation starts (reason
  `scheduled`).

`draft: true` takes precedence when both apply. Pages without a `publish_date` are never scheduled.

| Command | Unpublished pages |
|---|---|
| `flatmark build` | Left out entirely: no output file, not in category items or index pagination, not in `search/entries.json`. |
| `flatmark serve` | Rendered and listed like other pages, with a warning banner injected at the top of each HTML page. The log lists them. |

The banner is added by Flatmark, independent of the theme, as a `div` with the class `flatmark-unpublished-banner`
and a `data-reason` attribute. It is only added to pages with the `html` extension. Templates can use `page.unpublished`
and `page.unpublished_reason` to mark these pages themselves; see the [template context](/reference/template-context.html).

A scheduled page is published by the first `flatmark build` that runs after its `publish_date`; Flatmark does not
rebuild the site on its own. `flatmark serve` writes its preview to `_preview/`, never to `_site/`, so drafts can't be
deployed by accident.

If an `index.md` or `index.html` is unpublished, `build` also omits it, so its category is not present in the template
context.

### Pagination

| Key | Type | Default | Description |
|---|---|---|---|
| `pagination.enabled` | boolean | `true` | Splits a non-empty index into multiple pages. |
| `pagination.per_page` | positive integer | `10` | Maximum items on each page. |
| `pagination.sort_by` | string | `-publish_date` | Sort order: `publish_date`, `-publish_date`, `title`, or `-title`. |
