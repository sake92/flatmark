# TODO

Ordered by developer-experience impact for site authors: getting started, the edit-preview loop, and catching mistakes come first; output and content features follow.

## Bugs

- `PageRenderer` prefixes `base_url` to every attribute starting with `/`, which breaks protocol-relative URLs like `//cdn.example.com/x.js`.
- `_layouts/` and `_includes/` share one template namespace: `{% include "tags.html" %}` picks up the `tags.html` layout instead of `_includes/tags.html`. Resolve includes from `_includes/` first, or document the clash.
- Jinjava nested interpretation re-renders `{{ ... }}`/`{% ... %}` found in printed values such as `page.content`, so docs need the `{{ '{{' }}` escaping trick and the tags how-to logs an `extends` cycle warning. A one-line fix (`withNestedInterpretationEnabled(false)`) is in commit `0953af5` on `feat/importers`.

## Maintenance

- Replace `sharaf-undertow` and `undertow-core` with `sharaf-potateh` (SSR server, dev server, swebserver).

## Not planned

Skipped for now; unmerged branches `feat/shortcodes-tabs`, `feat/code-blocks` and `feat/importers` keep the
prototypes.

- Add tabbed content for platform-specific instructions, such as Windows, Linux, and macOS. (Medium)
- Add line numbers to code blocks. (Medium)
- Add a download button to code blocks. (Medium)
- Add language selection to code blocks. (Medium)
- Explore shortcodes and other content features, using [tabi's shortcodes](https://welpo.github.io/tabi/blog/shortcodes/) as inspiration. (Large)
- Import sites from WordPress, Jekyll, and other platforms. (Large)

## Theme ideas

- Explore themes from <https://jekyll-themes.com/>, <https://github.com/sharu725/online-cv/tree/master>, and <https://jamstackthemes.dev/>.
