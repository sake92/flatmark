---
title: CLI
description: Flatmark command-line reference
---

# {{page.title}}

## Syntax

```text
flatmark [command] [options]
```

The default command is `build`.

## Commands

| Command | Description |
|---|---|
| `init` | Create a minimal site (`_config.yaml`, `content/index.md`, `.gitignore`) in the `--input` folder. The folder must be new or empty; a `.git` folder is allowed. |
| `build` | Generate the site and exit. Drafts and pages with a future `publish_date` are omitted. |
| `serve` | Generate a preview into `_preview/`, serve it, watch source files, and reload connected browsers after changes. Served pages show a small "development server" badge in the bottom-left corner (click it to hide it for the browser tab session). Drafts and scheduled pages are included and marked with a banner. |
| `check` | Generate the site, then validate the generated `_site/` (see [Check](#check)). |
| `version` | Print the version and exit. |

Unknown commands exit with status 1.

To create a site in a new folder:

```shell
flatmark init -i my-site
```

## Options

| Option | Default | Description |
|---|---:|---|
| `--help` | off | Print the commands and options, and exit. Works after a command too. |
| `-v`, `--version` | off | Print the version and exit. |
| `-i`, `--input` | `.` | Site root folder. |
| `-h`, `--host` | `localhost` | Host interface used by `serve`. |
| `-p`, `--port` | `5555` | HTTP port used by `serve`. Without it, `serve` uses the next free port when 5555 is taken. With it, a taken port is an error. |
| `-l`, `--log-level` | `info` | Log level: `debug`, `info`, or `error`. |
| `--no-cache` | off | Skip cached server-side rendering results. |
| `--update-theme` | off | Pull the configured remote theme when it is already cached. |
| `--open-browser` | `true` | Open the site in the default browser after `serve` finishes the initial generation. Use `--open-browser false` to turn it off. |

`--host` and `--port` have no effect on the generated site produced by `build`.

By default, `serve` opens `http://{host}:{port}` in your default browser once the initial generation finishes. When
`--host` is `0.0.0.0`, the browser opens `localhost` instead. Flatmark skips this step when no display is available,
for example when the `CI` environment variable is set or, on Linux, when neither `DISPLAY` nor `WAYLAND_DISPLAY` is set.
If the browser cannot be opened, `serve` logs a message and keeps running.

## Preview errors and missing pages

When a change breaks the site, `serve` keeps serving the last successful version and shows the error over the open
pages. The error disappears once a later change fixes it.

Missing pages are answered with the site's `404.html` (e.g. generated from `content/404.md`), if there is one.

## Environment variables

| Variable | Description |
|---|---|
| `FLATMARK_BASE_URL` | Supplies `base_url` when `_config.yaml` does not define it. |

## Exit behavior

`init` exits with status 1 when the target folder is not empty. `build`, `check` and `serve` exit with status 1 when the `--input` folder does not exist or has no `content/` folder. `build` exits with status 1 when generation fails. `check` exits with status 1 when generation fails or when the check
reports at least one error; warnings alone do not change the exit status. `serve` remains active until interrupted and stops its HTTP and
server-side-rendering servers during shutdown.

## Development server label

Pages served by `serve` include a live-reload script and a small "development server" badge, so a local preview is not
mistaken for the production site. Both are injected into the HTTP response only: files in `_preview/` are never modified,
and `build` output in `_site/` never contains them. Clicking the badge hides it until the browser tab is closed.

## Check

`flatmark check` runs a normal build and then inspects every HTML file in `_site/`. It does not access the network:
links to other sites are skipped.

| Problem | Severity | Description |
|---|---|---|
| Broken link | error | An internal `<a href>` does not resolve to a generated file. |
| Missing anchor | error | A link's `#fragment` does not match an `id` (or `<a name>`) on the target page. `#` and `#top` are always accepted. |
| Missing image | error | An internal `<img src>`, `<img srcset>`, or `<picture><source srcset>` path does not exist. |
| Invalid URL | error | A URL cannot be parsed, leaves the site root, or is root-relative but outside the `base_url` path. |
| Heading level jump | warning | A heading skips a level, for example `h2` followed by `h4`. |

A link is internal when it is relative (`guide.html`, `../index.html`), root-relative (`/docs/guide.html`), or an
absolute URL that starts with an absolute `base_url`. When `base_url` has a path, such as
`https://example.com/docs`, that path is removed before resolving the link against `_site/`.

A link target resolves when one of these files exists in `_site/`:

- the path itself, for example `/guide.html`
- `index.html` for a folder path, for example `/docs/` or `/docs`
- the path with `.html` appended, for example `/guide`

Heading levels are checked inside the page's `<main>` element. When the page has no `<main>`, Flatmark uses the first
`<article>`, and then `<body>`.

Each problem is printed on one line with the generated file, line number, element, and description:

```text
ERROR   howtos/gotchas.html:61 <a href="/reference/template-context.html#toc">: anchor '#toc' not found in 'reference/template-context.html'
WARNING blog/post.html:40 <h4>Details</h4>: heading level jumps from h2 to h4
Checked 21 page(s): 1 error(s), 1 warning(s)
```
