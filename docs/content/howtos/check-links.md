---
title: Find broken links and images
description: Validate internal links, anchors, images, and heading levels before publishing
---

# {{page.title}}

Run the check from the site root:

```shell
flatmark check
```

Flatmark builds the site and then inspects the generated `_site/` folder. It reports broken internal links, links to
missing `#anchors`, missing images, and headings that skip a level. The command exits with status 1 when it finds an
error, so you can run it in CI before deploying:

```shell
flatmark check -i docs
```

Heading level jumps are warnings and do not fail the check.

## Linking to a heading

Markdown headings get an `id` generated from their text. Punctuation such as `.` and backticks is removed, so the heading
`` ### `page.toc` items `` gets the id `pagetoc-items`. If a link to a heading is reported as a missing anchor, open
the generated page and copy the heading's `id`, or click the heading's anchor link.

See the [CLI reference](/reference/cli.html#check) for the full list of checks and how links are resolved.
