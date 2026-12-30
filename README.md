# Flatmark

Flatmark turns a folder of Markdown, templates, and static assets into a static website.

[Documentation](https://sake92.github.io/flatmark/) · [Releases](https://github.com/sake92/flatmark/releases) ·
[Examples](examples) · [MIT license](LICENSE)

Flatmark renders syntax highlighting, KaTeX math, and Mermaid and Graphviz diagrams during the build, so the generated
site needs no client-side JavaScript for them. It also provides:

- Jinja layouts, includes, and themes
- multilingual routes, YAML data files, tags, and pagination
- Atom and RSS feeds, social preview images, and search indexing
- Sass compilation and a link checker
- a development server with live reload

## Installation

On macOS, install from the Homebrew tap:

```shell
brew tap sake92/tap
brew install --cask flatmark
```

On Debian or Ubuntu, install the `.deb` package from the latest release:

```shell
VERSION=$(curl -fsSLI -o /dev/null -w '%{url_effective}' https://github.com/sake92/flatmark/releases/latest | sed 's|.*/v||')
curl -fLO "https://github.com/sake92/flatmark/releases/download/v${VERSION}/flatmark_${VERSION}_amd64.deb"
sudo apt install "./flatmark_${VERSION}_amd64.deb"
```

On Windows, download and run the `.msi` installer from the
[latest release](https://github.com/sake92/flatmark/releases/latest).

The installers bundle a Java runtime, so you don't need Java installed. See the
[installation guide](https://sake92.github.io/flatmark/tutorials/installation.html) for details.

## Quick start

```shell
flatmark init -i my-site
cd my-site
flatmark serve
```

`init` creates `_config.yaml` and `content/index.md`. `serve` opens <http://localhost:5555> in your browser, and the page
reloads whenever you save a source file. The first run downloads the default theme and a headless Chrome runtime, so it
takes a little longer.

When the site is ready, build it:

```shell
flatmark build
```

Deploy the generated `_site/` folder to any static host. Continue with the
[quickstart tutorial](https://sake92.github.io/flatmark/tutorials/quickstart.html), or see the
[CLI reference](https://sake92.github.io/flatmark/reference/cli.html).

## Documentation

- [Tutorials](https://sake92.github.io/flatmark/tutorials/) teach Flatmark step by step.
- [How-to guides](https://sake92.github.io/flatmark/howtos/) cover specific authoring and configuration tasks.
- [Reference](https://sake92.github.io/flatmark/reference/) documents the CLI, configuration, Markdown, and templates.
- [Explanation](https://sake92.github.io/flatmark/explanation/) describes the build model and its design trade-offs.

## Development

Flatmark is written in Scala 3.10.1 and built with [Deder](https://sake92.github.io/deder/)
([installation](https://sake92.github.io/deder/tutorials/installation.html)):

```shell
deder exec -t test                             # run all tests (SSR tests need Chrome)
deder exec -t assembly -m cli                  # build a fat JAR in .deder/out/cli/assembly/out.jar
deder exec -t jpackage -m cli                  # build the native installer for your OS
deder exec -t run -m cli -- build -i docs      # build the documentation site
deder exec -t run -m cli -- serve -i docs      # preview the documentation with live reload
```

Format the code before committing:

```shell
deder exec -t runMvnApp fmt
```

See [DESIGN.md](DESIGN.md) for the module architecture.
