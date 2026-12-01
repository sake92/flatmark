---
title: Template context
description: Variables available to Flatmark Jinja templates
---

# {{page.title}}

Flatmark supplies three top-level objects to Jinja templates: `site`, `page`, and `paginator`.

## `site`

| Field | Type | Description |
|---|---|---|
| `name` | string | Site name from `_config.yaml`. |
| `description` | string | Site description from `_config.yaml`. |
| `base_url` | string or null | Configured base URL. |
| `langs` | list | Languages available for the current logical page. |
| `search.enabled` | boolean | Search-index feature switch. |
| `feed` | feed object | Feeds of the current language. |
| `categories` | mapping | Categories available in the current language. |
| `tags` | mapping | Configured tags, followed by unconfigured tags used in the current language. |
| `code_highlight.enabled` | boolean | Code-highlighting feature switch. |
| `math_highlight.enabled` | boolean | Math-rendering feature switch. |
| `data` | mapping | YAML documents loaded from `_data/`. |

### `site.langs` items

| Field | Type | Description |
|---|---|---|
| `code` | string | BCP 47 language tag. |
| `label` | string | Language name displayed in that language. |
| `url` | string | Matching translation URL, or the language home URL when no translation exists. |

### `site.categories` entries

Each configured category is keyed by its folder name.

| Field | Type | Description |
|---|---|---|
| `label` | string | Configured label. |
| `description` | string | Configured description. |
| `items` | list of page objects | Non-index pages in the category and current language. Empty while ordinary content pages are rendered. |
| `feed` | feed object | Feeds of the category in the current language. |

A category is present only when its `index.md` or `index.html` exists for the current language.

### Feed objects

`site.feed` and `site.categories.<key>.feed` have the same fields.

| Field | Type | Description |
|---|---|---|
| `enabled` | boolean | Whether the feed is generated. False when feeds are disabled or `base_url` is not absolute. |
| `atom_url` | string or null | Absolute URL of the Atom feed (`feed.xml`). |
| `rss_url` | string or null | Absolute URL of the RSS 2.0 feed (`rss.xml`). |

### `site.tags` entries

Each tag is keyed by its key. Configured tags come first, in `_config.yaml` order, followed by unconfigured tags used by
pages in the current language, sorted by key.

| Field | Type | Description |
|---|---|---|
| `key` | string | Tag key. |
| `label` | string | Configured label, or the key for an unconfigured tag. |
| `description` | string | Configured description, or empty. |
| `url` | string or null | URL of the generated tag page in the current language; null when no tag page is generated. |
| `count` | integer | Number of non-index pages in the current language with this tag. Available on every page, so use it for tag clouds and sidebars. |
| `items` | list of page objects | Non-index pages in the current language with this tag, newest `publish_date` first. Empty while ordinary content pages are rendered; use `count` there. |

A tag page is generated only when a `tag.html` layout exists and the tag has at least one page in that language. See
[Tag pages](/howtos/tags.html).

### `site.data`

Every top-level `.yaml` file in `_data/` becomes a field named after the file. For example, `_data/authors.yaml` is
available as `site.data.authors`. Nested YAML mappings and sequences retain their structure.

## `page`

| Field | Type | Description |
|---|---|---|
| `layout` | string | Selected layout template. |
| `title` | string | Page title. |
| `description` | string | Page description. |
| `content` | HTML string | Rendered page body. Populated when the layout is rendered. |
| `lang` | language object | Current language, with `code`, `label`, and `url`. |
| `publish_date` | zoned date-time or null | Publication date in the configured site time zone. |
| `rootRelPath` | string | Generated file path relative to `_site/`. |
| `url` | string | Generated URL, including `base_url` when configured. |
| `image` | string or null | Social preview image URL: the page `image`, or the site default. Absolute when `base_url` is configured. |
| `image_alt` | string | Alt text for `image`; empty when not configured. |
| `meta_tags` | HTML string | Ready-made `<head>` tags for SEO and social previews. See below. |
| `theme_props` | mapping | Theme-specific front-matter values. |
| `toc` | list | Heading hierarchy. Populated when the layout is rendered. |
| `tags` | list | Tags from the page's `tags` front matter, in front-matter order. |
| `tag` | tag object or null | On a generated tag page, the `site.tags` entry being listed. Null on other pages. |
| `draft` | boolean | Whether the front matter sets `draft: true`. |
| `unpublished` | boolean | Whether the page is a draft or scheduled for a future `publish_date`. Only `true` under `flatmark serve`, since `build` omits these pages. |
| `unpublished_reason` | string or null | `draft`, `scheduled`, or null for published pages. |

See [drafts and scheduled pages](/reference/configuration.html#drafts-and-scheduled-pages) for the publishing rule.
These fields are also available on page objects in `paginator.items` and `site.categories` items.

### `page.tags` items

| Field | Type | Description |
|---|---|---|
| `key` | string | Tag key. |
| `label` | string | Configured label, or the key for an unconfigured tag. |
| `description` | string | Configured description, or empty. |
| `url` | string or null | URL of the generated tag page, or null when no tag page is generated. |

Page objects in `paginator.items`, `site.categories` items, and `site.tags` items also carry `tags`.

### `page.image`

Flatmark resolves `image` like this:

- Absolute (`https://...`) and protocol-relative (`//...`) URLs are kept as they are.
- Root-relative paths (`/images/a.png`) are prefixed with `base_url`.
- Relative paths (`cover.png`) are resolved against the page URL, so `cover.png` on `/blog/post.html` becomes
  `/blog/cover.png`.
- The site default `image` from `_config.yaml` is resolved relative to the site root.

Open Graph requires absolute image URLs. Without `base_url`, `page.image` is root-relative and Flatmark logs a warning.

### `page.meta_tags`

`page.meta_tags` contains HTML for the layout's `<head>`. Insert it with `{% raw %}{{ '{{' }} page.meta_tags }}{% endraw %}`. All values are
HTML-escaped.

| Tag | Emitted when |
|---|---|
| `<link rel="canonical">`, `og:url` | `base_url` is configured, so the page URL is absolute. |
| `og:type` | Always: `article` when the page has `publish_date`, otherwise `website`. |
| `og:title`, `twitter:title` | Always, from `page.title`. |
| `og:description`, `twitter:description` | Page `description`, or the site `description`, is not empty. |
| `og:site_name` | Site `name` is not empty. |
| `og:locale` | Always, from the page language (for example `en_US`). |
| `og:image`, `twitter:image` | `page.image` is set. |
| `og:image:alt`, `twitter:image:alt` | `page.image` and `page.image_alt` are set. |
| `twitter:card` | Always: `summary_large_image` with an image, otherwise `summary`. |

Themes that need different tags can build them from `page.title`, `page.description`, `page.url`, and `page.image`
instead.

### `page.toc` items

| Field | Type | Description |
|---|---|---|
| `level` | integer | HTML heading level from 1 through 6. |
| `title` | string | Heading text. |
| `url` | string | Fragment URL beginning with `#`. |
| `children` | list | Nested heading items. |

## `paginator`

`paginator` is populated for `index.md` and `index.html` pages and for generated tag pages. It is an empty mapping on
other pages. On a tag page, `paginator.items` holds all pages with that tag and pagination is disabled.

| Field | Type | Description |
|---|---|---|
| `enabled` | boolean | Whether pagination is enabled in front matter. |
| `items` | list of page objects | Items assigned to the current page. |
| `per_page` | integer | Configured page size. |
| `total_items` | integer | Number of items across all pages. |
| `total_pages` | integer | Number of generated pages. |
| `current` | integer | Current one-based page number. |
| `prev` | integer | Previous page number. |
| `next` | integer | Next page number. |
| `has_prev` | boolean | Whether a previous page exists. |
| `has_next` | boolean | Whether a next page exists. |
| `prev_url` | string | URL calculated for the previous page number. |
| `next_url` | string | URL calculated for the next page number. |

`prev_url` and `next_url` are always present; check `has_prev` or `has_next` before rendering their links.
