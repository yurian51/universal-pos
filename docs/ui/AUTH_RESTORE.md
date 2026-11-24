# AuthScreen restore

The AuthScreen.kt on this branch was temporarily corrupted during an automated push.

## Restore from main (run locally)

```bash
git checkout ui/premium-polish
git checkout main -- app/src/main/java/com/example/ui/auth/AuthScreen.kt
# Apply fine-tune
patch -p1 < docs/ui/auth_screen_fine_tune.patch
git add app/src/main/java/com/example/ui/auth/AuthScreen.kt
git commit -m "ui: restore AuthScreen + premium fine-tunes"
git push
```

## Already completed on this branch
- Theme Color.kt + Theme.kt (premium palette)
- Splash screen in MainActivity.kt
