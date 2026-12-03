# Design

## Principles

- One executable, no plugins.
- The file system layout is the URL structure.
- Everything that needs a browser (syntax highlighting, math, diagrams) is rendered at build time by headless Chrome,
  driven through Selenium. Selenium also installs Chrome, so users don't have to.
  - Even Mermaid diagrams end up as plain SVGs in the generated HTML.
  - Rendered fragments are cached on disk, so unchanged snippets are not rendered twice.

## Modules

```
cli ──> core ──> ssr
 └────> swebserver
```

- `ssr-bundles` bundles, with Bun, the JavaScript that the SSR browser needs for syntax highlighting and diagram rendering.
- `ssr` runs the server-side rendering: it serves HTML pages that highlight code and render math and diagrams.
  `core` calls its routes to render code snippets and diagrams.
- `core` contains the site-generation pipeline:
  - `SiteConfigLoader` and `SiteSourceLoader` validate configuration and source files at the boundary.
  - `SitePlanner` derives routes, languages, categories, sorting, and pagination without writing output.
  - `PageRenderer` renders planned pages through Jinja, Markdown, and Jsoup.
  - `AssetPublisher` publishes static assets and compiles Sass.
  - Completed builds replace `_site` transactionally; failed builds leave the previous site intact.
- `cli` contains the command-line interface.
- `swebserver` is a static file server with live reload over Server-Sent Events.
