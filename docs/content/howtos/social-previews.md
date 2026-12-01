---
title: Add social preview images
description: Show an image and summary when pages are shared on social networks
---

# {{page.title}}

Social networks and chat apps read Open Graph and Twitter card tags to build link previews. These tags need absolute
URLs, so set `base_url` in `_config.yaml` first. You can add a default image for the whole site in the same file:

```yaml
base_url: https://example.com
image: images/social-card.png
image_alt: Example site logo
```

Put the image in your site's `static/` folder, for example `static/images/social-card.png`.

To give one page its own image, set `image` in its front matter. A relative path is resolved against the page URL, so
this image can sit next to the post:

```yaml
---
title: My first post
description: What I learned this week
image: cover.png
image_alt: A laptop on a desk
---
```

Build the site. In templates, `page.image` now holds the absolute image URL.

If your theme does not output preview tags yet, add `page.meta_tags` to the `<head>` of its layouts:

```html
{% raw %}
<head>
  <title>{{ '{{' }} page.title }}</title>
  {{ '{{' }} page.meta_tags }}
</head>
{% endraw %}
```

`page.meta_tags` writes the canonical link and the `og:*` and `twitter:*` tags. The
[template context reference](/reference/template-context.html) lists each tag and when it is written.

Without `base_url`, image URLs stay root-relative and Flatmark logs a warning. Social networks ignore such images.
