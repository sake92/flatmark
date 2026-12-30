# AGENTS.md — Flatmark

## Build & Test

- **Build tool:** [Deder](https://sake92.github.io/deder/) `0.28.0`, set in `PklProject`; the build is configured in `deder.pkl`
- **Scala:** `3.9.0` (not newer than the Scala of Deder's test runner, see the comment in `deder.pkl`)
- **Formatter:** scalafmt `3.11.5`, Scala 3 dialect, 120 cols
  - Run: `deder exec -t runMvnApp fmt`
  - Verify: `deder exec -t runMvnApp fmtCheck`

### Common commands

| Task | Command |
|------|---------|
| Run all tests | `deder exec -t test` |
| Run one test suite | `deder exec -t test -m ssr-test ba.sake.flatmark.ssr.CodeHighlighterSuite` |
| Fat JAR | `deder exec -t assembly -m cli` (output: `.deder/out/cli/assembly/out.jar`) |
| Run the fat JAR | `java -jar .deder/out/cli/assembly/out.jar build -i docs` |
| Run CLI | `deder exec -t run -m cli -- build -i docs` |
| Native installer (deb/pkg/msi) | `deder exec -t jpackage -m cli` (for the current OS, output in `.deder/out/cli/jpackage/dist/`) |

### Formatting before commit

Always format before committing. The CI doesn't enforce it (no format check), but the convention is to format.

## Architecture

```
cli  ──depends-on──>  core ──depends-on──>  ssr
  │                     (Jinja, CommonMark)   (Selenium/Chrome headless)
  └──depends-on──>  swebserver
                      (sharaf-potateh + file-watch + SSE live-reload)
```

- **`cli/`** — CLI entrypoint (`ba.sake.flatmark.cli.Main`). Subcommands: `build` (generate site), `serve` (dev server with live-reload), `version`.
- **`core/`** — Site generation engine. Parses markdown (CommonMark), renders templates (Jinja), resolves themes, generates search index.
- **`ssr/`** — Server-side rendering via headless browser. Code highlighting (highlight.js), math (KaTeX), Mermaid/Graphviz diagrams. **Requires Chrome + Selenium.**
- **`swebserver/`** — Standalone static file server with live-reload over Server-Sent Events (separate package: `ba.sake.swebserver`).
- **`ssr-bundles/`** — JS bundles for the SSR browser. Built with **Bun** (`bun build index.mjs --outdir .`).

## Testing

- **Framework:** MUnit
- Tests live in `ssr/test/` and `core/test/`.
- SSR tests render content through a headless browser (Selenium/Chrome) — they are **integration tests**, not unit tests.
- Core tests exercise site generation with content that does not require browser-backed rendering.
- Run: `deder exec -t test` or target a suite with `deder exec -t test -m <module>-test <FQCN>`.

## Key constraints

- **Selenium/Chrome required for SSR at runtime** — code highlighting, diagrams, and math all go through a headless browser. The `ssr` module manages the WebDriver lifecycle.
- **Themes are downloaded from git at build/run time** (see `ThemeResolver.scala`). Results are cached in `.flatmark-cache/`.
- **File system layout == URL structure** — the tool maps directory structure directly to URLs.
- **No plugin system** — everything is built into a single fat JAR or native installer.
- **jpackage** is used to create native installers (deb/pkg/msi) via the [packager plugin](https://sake92.github.io/deder-plugins/plugins/packager.html) in `deder.pkl`.
- **Releases** use jreleaser. The mac installer version is hardcoded to `1.0.0` (Apple's pkg format requires `1.x.y+`). See `jreleaser.yml`.

## Environment variables

| Variable | Purpose |
|----------|---------|
| `VERSION` | Sets the version in the JAR manifest and native installer metadata. Read when the Deder server starts: run `deder shutdown` after changing it |
| `FLATMARK_BASE_URL` | Base URL for the generated site (used when dogfooding docs) |

## Docs & examples

- **`docs/`** is itself a Flatmark site (the tool dogfoods itself). To build: `deder exec -t run -m cli -- build -i docs`
- **`examples/`** has 6 sample projects: `simple`, `multilang`, `local-theme`, `data-file`, `minimal`, `empty`.
- **`DESIGN.md`** covers the architectural rationale. **`TODO.md`** is the informal roadmap.

## Code style

- Package root: `ba.sake.flatmark` (CLI-only classes in `ba.sake.flatmark.cli`, SSR classes in `ba.sake.flatmark.ssr`)
- Exception: `swebserver` uses package `ba.sake.swebserver` (independent of flatmark)
- YAML config uses **snake_case** keys (e.g., `base_url`), deserialized via `scala-yaml` + custom readers in `YamlInstances.scala`
- Slf4j with `jdk14` provider in core, `simple` in test
