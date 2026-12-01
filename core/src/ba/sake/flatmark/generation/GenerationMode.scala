package ba.sake.flatmark.generation

/** How a site is generated.
  *
  *   - `Build` produces the publishable site: unpublished pages (drafts and scheduled pages) are left out entirely.
  *   - `Preview` is used by `flatmark serve`: unpublished pages are rendered too, and visibly marked as such.
  */
enum GenerationMode {
  case Build, Preview
}
