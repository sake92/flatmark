---
title: Use Sass stylesheets
description: Compile Sass from _sass/ into _site/styles/ and link it from a layout
---

# {{page.title}}

Flatmark compiles the site's `_sass/` folder with the external Dart Sass command-line tool. The compiled CSS lands in
`_site/styles/`.

## Install the `sass` executable

Flatmark does not bundle a Sass compiler. Install Dart Sass and make sure the `sass` command is on your `PATH`.

| Platform | Command |
|---|---|
| macOS / Linux (Homebrew) | `brew install sass/sass/sass` |
| Any platform with Node.js | `npm install -g sass` |
| Windows (Chocolatey) | `choco install sass` |
| Any platform | Download a standalone release from [github.com/sass/dart-sass/releases](https://github.com/sass/dart-sass/releases) and add its folder to `PATH`. |

Check the installation:

```shell
sass --version
```

On Windows, Flatmark searches `PATH` for `sass.exe`, `sass.cmd` (created by npm) and `sass.bat` (included in the
standalone release), so any of the installation methods above works.

## Lay out the `_sass/` folder

Put Sass sources in `_sass/` at the site root, next to `content/`:

```text
my-site/
├── _config.yaml
├── _layouts/
│   └── page.html
├── _sass/
│   ├── _variables.scss        (partial, not compiled on its own)
│   ├── base/
│   │   └── _typography.scss   (partial)
│   └── main.scss              (entry point -> _site/styles/main.css)
└── content/
    └── index.md
```

Each file whose name does **not** start with `_` is an entry point and produces its own CSS file. Files whose name starts
with `_` are partials. They are compiled only when another file loads them with `@use` or `@forward`.

Both the SCSS (`.scss`) and indented (`.sass`) syntaxes work. Plain `.css` files in `_sass/` are also copied to
`styles/`.

Example partials:

```scss
// _sass/_variables.scss
$brand: #2a6f97;
$max-width: 48rem;
```

```scss
// _sass/base/_typography.scss
@use "../variables" as v;

h1 { color: v.$brand; }
```

Example entry point:

```scss
// _sass/main.scss
@use "variables" as v;
@use "base/typography";

body {
  max-width: v.$max-width;
  margin: 0 auto;

  a { color: v.$brand; }
}
```

## Build the site

```shell
flatmark build
```

Flatmark runs the equivalent of:

```shell
sass --no-source-map _sass:_site/styles
```

The output mirrors the folder structure of `_sass/`. No source maps are written:

```text
_sass/main.scss        -> _site/styles/main.css
_sass/base/print.scss  -> _site/styles/base/print.css
```

If the site has no `_sass/` folder, Flatmark skips this step. In that case it does not need the `sass` executable.

## Link the stylesheet from a layout

Reference the generated file with a root-relative URL in a layout or include, for example `_layouts/page.html` or a
theme override of `base.html`:

```html
{% raw %}
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8">
  <title>{{ '{{' }} page.title }}</title>
  <link rel="stylesheet" href="/styles/main.css">
</head>
<body>
{{ '{{' }} page.content }}
</body>
</html>
{% endraw %}
```

When `base_url` is set, Flatmark adds it to root-relative `href` values. With `base_url: /docs`, the link above becomes
`/docs/styles/main.css`, so you do not need to add the prefix yourself.

## Use Sass with a theme

Flatmark compiles only the **site's** `_sass/` folder. A theme's `_sass/` folder is not compiled. Themes ship
ready-made CSS in their `static/` folder.

Files are written to `_site/` in this order:

1. The theme's `static/` files.
2. The compiled `_sass/` output in `styles/`.
3. The site's `static/` files.

A later step replaces files at the same path. A compiled `_sass/main.scss` therefore replaces a theme's
`static/styles/main.css`. A site `static/styles/main.css` replaces the compiled one. To add your own styles next to the
theme's styles, pick a name the theme does not use. Then link it from a site override of the theme layout.

## Live reload

`flatmark serve` writes its preview to `_preview/` instead of `_site/`, so the compiled CSS lands in `_preview/styles/`.
It watches the whole site folder except `_site/`, `_preview/` and `.flatmark-cache/`. Saving a file in `_sass/` starts a
full regeneration, which recompiles all Sass. Connected browsers reload after that.

## Errors

The build fails when:

- `_sass/` exists but Flatmark cannot find the `sass` executable. The log says
  `Could not run the Sass compiler 'sass', needed because the site has a _sass/ folder. Install Dart Sass ...`.
- Sass reports a compilation error. Flatmark logs the exit code and Sass's error output:

  ```text
  SEVERE Error during site generation
  ba.sake.flatmark.FlatmarkException: Sass compilation failed with exit code 65:
  Error: Undefined variable.
    ╷
  1 │ body { color: $missing; }
    │               ^^^^^^^^
    ╵
    _sass/broken.scss 1:15  root stylesheet
  ```

- Sass runs for longer than two minutes.

A failed build keeps the previous successful output. With `flatmark serve`, the server keeps serving the last good
preview, and the next save in the site folder tries again.

When the build succeeds but Sass prints warnings, such as deprecations, Flatmark logs them as a warning starting with
`Sass reported:`.
