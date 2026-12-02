package ba.sake.flatmark.generation

/** How a site is generated.
  *
  *   - `Build` produces the publishable site in `_site/`: unpublished pages (drafts and scheduled pages) are left out
  *     entirely.
  *   - `Preview` is used by `flatmark serve` and writes to `_preview/`, so a preview can never be deployed by accident:
  *     unpublished pages are rendered too, and visibly marked as such.
  */
enum GenerationMode(val outputFolderName: String) {
  case Build extends GenerationMode("_site")
  case Preview extends GenerationMode("_preview")
}
