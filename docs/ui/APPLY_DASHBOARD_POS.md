# Apply Dashboard + POS Terminal polish

Shared component `MetricKpiCard` is already on branch (`EnterpriseComponents.kt`).

Apply screen-level patches locally (files are large for remote single-shot update):

```bash
git checkout ui/premium-polish

# Dashboard KPI tiles
patch -p1 < docs/ui/dashboard_kpi.patch

# POS cart panel + line items
patch -p1 < docs/ui/pos_terminal.patch

git add app/src/main/java/com/example/ui/screens/DashboardScreen.kt \
        app/src/main/java/com/example/ui/screens/PosTerminalScreen.kt
git commit -m "ui: polish Dashboard KPI tiles and POS cart surfaces"
git push origin ui/premium-polish
```

## Visual changes

### Dashboard `KpiCard`
- Light elevation + refined border
- Larger icon chip (34dp)
- Accent underline bar under the value
- Tighter typography hierarchy

### POS Terminal
- Cart panel: 14dp radius, elevation, softer border
- Cart line items: subtle shadow + softer border

### Shared (already committed)
- `PosSectionCard` with border
- New reusable `MetricKpiCard` for future screens
