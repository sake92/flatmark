---
title: Flatmark documentation
description: Build static websites from Markdown, Jinja templates, and static assets
pagination:
  enabled: false
---

# Flatmark

Flatmark turns a folder of Markdown, templates, and static assets into a static website. Code highlighting, math, and
diagrams are rendered during the build, leaving deployable HTML, CSS, images, and other static files in `_site/`.

## Start here

New to Flatmark? [Install it](/tutorials/installation.html), then follow the [Quickstart](/tutorials/quickstart.html)
to create and serve a small site.

Already working on a site? Choose the documentation that matches your task:

- [Tutorials](/tutorials/) — learn Flatmark by building a site step by step.
- [How-to guides](/howtos/) — complete a specific authoring or configuration task.
- [Reference](/reference/) — look up CLI options, configuration keys, file conventions, and template variables.
- [Explanation](/explanation/) — understand Flatmark's static-rendering model and its trade-offs.

## What Flatmark provides

- CommonMark with tables, footnotes, task lists, and other authoring extensions
- build-time syntax highlighting, KaTeX math, and Mermaid and Graphviz diagrams, with no client-side JavaScript
- Jinja layouts, includes, data files, pagination, and theme overrides
- multilingual routes with translation-aware template context
- tags, Atom and RSS feeds, and social preview images
- generated search indexes and Sass compilation
- a link checker for broken links, missing anchors, and missing images
- a local server with file watching and live reload

## A site at a glance

```text
my-site/
├── _config.yaml      site settings
├── content/          Markdown pages; folders become URL paths
│   └── index.md
├── _layouts/         optional Jinja layouts that override the theme
├── _data/            optional YAML data files
└── static/           optional files copied unchanged
```

`flatmark serve` previews the site with live reload, and `flatmark build` writes the deployable site to `_site/`.
See [File layout](/reference/files-layout.html) for every folder Flatmark recognizes.
