---
title: Quickstart
description: Build and serve your first Flatmark site
---

# {{page.title}}

In this tutorial, you will create a one-page site, preview it with live reload, and produce a deployable build.

## Before you start

Install Flatmark by following the [installation guide](/tutorials/installation.html), then check that it runs:

```shell
flatmark --version
```

## Create the site

Create a new site in a folder named `my-site`:

```shell
flatmark init -i my-site
cd my-site
```

Flatmark creates `content/index.md` with this content:

```markdown
---
title: Home
description: Home page
---

# Hello, Flatmark!

Edit `content/index.md` and save to see your changes.
```

Your site now has this structure:

```text
my-site/
├── .gitignore
├── _config.yaml
└── content/
    └── index.md
```

## Preview the site

Start the development server from the `my-site` folder:

```shell
flatmark serve
```

The first run downloads the default theme and a headless Chrome runtime, so it takes a little longer. When the initial
generation finishes, Flatmark opens <http://localhost:5555> in your default browser. You will see the heading and paragraph from
`content/index.md`. If the browser does not open, or you ran `flatmark serve --open-browser false`, open the address yourself.

`_config.yaml` holds site settings such as the name and description. See the
[configuration reference](/reference/configuration.html) for all options.

Change the heading in `content/index.md` and save the file. Flatmark rebuilds the site and reloads the page in your
browser.

Stop the server with <kbd>Ctrl</kbd>+<kbd>C</kbd>.

## Create a production build

Run:

```shell
flatmark build
```

Flatmark writes the generated site to `_site/`. The folder contains static files and can be deployed to any static
hosting service.

You now have a complete Flatmark build. Continue with the [multilingual site tutorial](/tutorials/multilang.html), or
look up the available commands in the [CLI reference](/reference/cli.html).
