# AuthScreen — restore + fine-tune

`AuthScreen.kt` on branch `ui/premium-polish` was corrupted during an automated large-file push.

## Fix (run once on your machine)

```bash
git fetch origin
git checkout ui/premium-polish
git checkout main -- app/src/main/java/com/example/ui/auth/AuthScreen.kt
patch -p1 < docs/ui/auth_screen_fine_tune.patch
git add app/src/main/java/com/example/ui/auth/AuthScreen.kt
git commit -m "ui: restore AuthScreen + premium fine-tunes"
git push origin ui/premium-polish
```

## Fine-tune summary
- Background gradient aligned with new theme canvas
- Softer ambient glows + grid
- Portal card: 18dp radius, lighter border, better spacing
- Google CTA uses brand `AzurePrimary600`; arrow is white

## Already done on this branch (no action needed)
- `Color.kt` + `Theme.kt` premium palette
- Splash screen polish in `MainActivity.kt`
