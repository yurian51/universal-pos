# Universal POS · Print Studio

Offline-first, plain HTML/CSS/Vanilla JS invoice theme laboratory. No build step, external fonts, CDN, or runtime network calls.

## Open
Open `index.html` directly in a modern browser. For Android WebView integration, copy the `print-studio/` folder into the app's local assets and load `file:///android_asset/print-studio/index.html` (adapt the path to the host app's asset conventions).

## Architecture
- `assets/print-studio.js`: theme registry, transaction fixtures, calculations, localization, amount-in-words, settings UI, and single invoice renderer.
- `assets/print-studio.css`: responsive studio UI, theme layout identities, paper rules, thermal sizing, and print styles.
- `config/settings-schema.json`: typed defaults and control mapping for every setting.
- `tests/self-test.js`: browser-console calculation and catalogue assertions.

## Themes
6 portrait, 2 landscape, 4 tax-focused, 2 premium, and 2 thermal themes. Ten grayscale-aware accent palettes plus a custom colour input. Themes share one renderer and use layout classes/configuration.

## Test
Open the page, then paste the contents of `tests/self-test.js` into DevTools. Check the console for PASS results. Select the 45-item transaction and use Print to inspect repeated table headers and pagination. Select Counter 58 / Counter 80 and inspect print preview width.

## Integration contract
The renderer is intentionally data-driven. Replace the four local sample records with the app's mapped transaction object. Expected transaction shape: `{business, party, items, taxes, totals, payments, settings}`; the demo fixture keeps commonly used fields at the top level for readability. Keep tax rates and tax labels in transaction tax metadata in production; CGST/SGST/IGST are display labels, never tax calculation modes.

## Scope notes
The preview uses illustrative business identity details. The logo and signature-image switches are schema-ready but require the host app to supply local image data before they can render. Thermal auto-cut, cash-drawer pulse, copy count, and default-printer selection are hardware/driver actions; this web preview exposes the preferences but does not trigger device commands. Print CSS provides paper sizing and repeated table headers; exact pagination and thermal feed/cut behaviour remain browser/printer dependent. No live data is stored or transmitted.
