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
| `version` | Print the version and exit. |

Unknown commands exit with status 1.

To create a site in a new folder:

```shell
flatmark init -i my-site
```

## Options

| Option | Default | Description |
|---|---:|---|
| `-v`, `--version` | off | Print the version and exit. |
| `-i`, `--input` | `.` | Site root folder. |
| `-h`, `--host` | `localhost` | Host interface used by `serve`. |
| `-p`, `--port` | `5555` | HTTP port used by `serve`. |
| `-l`, `--log-level` | `info` | Log level: `debug`, `info`, or `error`. |
| `--no-cache` | off | Skip cached server-side rendering results. |
| `--update-theme` | off | Pull the configured remote theme when it is already cached. |
| `--open-browser` | `true` | Open the site in the default browser after `serve` finishes the initial generation. Use `--open-browser false` to turn it off. |

`--host` and `--port` have no effect on the generated site produced by `build`.

By default, `serve` opens `http://{host}:{port}` in your default browser once the initial generation finishes. When
`--host` is `0.0.0.0`, the browser opens `localhost` instead. Flatmark skips this step when no display is available,
for example when the `CI` environment variable is set or, on Linux, when neither `DISPLAY` nor `WAYLAND_DISPLAY` is set.
If the browser cannot be opened, `serve` logs a message and keeps running.

## Environment variables

| Variable | Description |
|---|---|
| `FLATMARK_BASE_URL` | Supplies `base_url` when `_config.yaml` does not define it. |

## Exit behavior

`init` exits with status 1 when the target folder is not empty. `build` exits with status 1 when generation fails. `serve` remains active until interrupted and stops its HTTP and
server-side-rendering servers during shutdown.

## Development server label

Pages served by `serve` include a live-reload script and a small "development server" badge, so a local preview is not
mistaken for the production site. Both are injected into the HTTP response only: files in `_preview/` are never modified,
and `build` output in `_site/` never contains them. Clicking the badge hides it until the browser tab is closed.
