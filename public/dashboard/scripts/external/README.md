# External libraries

Third-party scripts, copied here unchanged (not minified, license headers kept) so the dashboard needs no build step or internet access. Load them with a plain `<script>` tag before the page script that uses them.

| Library | Version | License | Source |
|---|---|---|---|
| marked (`marked.umd.js`, exposes `marked.parse`) | 18.4.2 | MIT | https://cdn.jsdelivr.net/npm/marked/lib/marked.umd.js |
| DOMPurify (`purify.js`, exposes `DOMPurify.sanitize`) | 3.5.2 | Apache-2.0 or MPL-2.0 | https://cdn.jsdelivr.net/npm/dompurify/dist/purify.js |

Text from agents is rendered as `DOMPurify.sanitize(marked.parse(text))` (see `bertilComponents.appendMarkdown`), since marked does not sanitize its output.
