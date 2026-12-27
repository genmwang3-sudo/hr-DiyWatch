---
name: honor-fit6-watchface
description: Design, generate, pack, and validate custom .hnt watchfaces for Honor Watch Fit 6 (Rio-B19G / RioV2, 410x502, HNHD07) using Fit6WatchfaceKit, TemplateWatch.exe, and verify_hnt.py. Use when asked to create, replicate, modify, or verify an Honor Watch Fit 6 watchface from text or reference images.
---

# Honor Watch Fit 6 Watchface Builder

## Workflow

1. **Read engine rules first**: Open `watchface-kit/references/fit6_engine_rules.md` to confirm `value_type` enums, `WIDGET data_type` targets, `rhine_12` limits, AOD rules, and soft typography requirements.
2. **Design layout for `410×502` (`HNHD07`)**:
   - Keep all critical content inside safe zone `x ∈ [18, 392]`, `y ∈ [18, 484]` (rounded square corners).
   - Design `A100_001.png` with complete chassis/frame/static icons (no hardcoded dynamic numbers) because the Fit 6 long-press switcher displays `A100_001.png` for inactive faces.
   - Use soft, rounded typography via `Fit6WatchfaceKit.FontPack` and `Fit6WatchfaceKit.renderRoundedDigit` (never stiff hand-stroked wireframe digits).
   - Include an independent low-power AOD (`ambient_mode="1"`, `< 10%` non-black pixels, NO second `value_type`).
3. **Implement generator using `Fit6WatchfaceKit`**:
   - Put the new generator in `watchfaces/<slug>/<Name>Generator.java`.
   - Start from `watchface-kit/examples/StarterWatchfaceGenerator.java`.
   - Accept CLI args: `<projectDir> <fontDir> [verifyActive.png] [verifyAod.png] [extraFontDir]` — never hardcode personal paths.
4. **Compile, pack, and validate**:
   ```powershell
   .\watchface-kit\scripts\build_watchface.ps1 `
     -Generator watchfaces\<slug>\<Name>Generator.java `
     -OutHnt watchfaces\<slug>\<Name>_Fit6_v1.hnt `
     -TemplateWatchExe "<path-to>\TemplateWatch.exe" `
     -JdkBin "<path-to>\jdk\bin" `
     -FontDir "C:\Windows\Fonts" `
     -ExtraFontDir "<optional-static-ttf-dir>" `
     -VerifyActivePng watchfaces\<slug>\preview_v1.png `
     -VerifyAodPng watchfaces\<slug>\preview_v1_aod.png
   ```
   Or validate existing packages directly:
   ```bash
   python watchface-kit/scripts/verify_hnt.py --all watchfaces
   ```
5. **Visual QA**:
   - Inspect `preview_v1.png`, `preview_v1_aod.png`, and `A100_001.png` for alignment, clipping, kerning, corner clearance, and overall typography softness.
   - Fix any visual defect, re-pack, and re-run `verify_hnt.py` before delivering.
6. **Honesty in reporting**:
   - Clearly distinguish verified local compilation/Protobuf/QA results from untested real-watch firmware behavior (especially experimental enums like `244..247`).
   - Note that `hdr[1]` defaults to `1` on dark OLED watchfaces due to `TemplateWatch.exe`'s APL-only power estimator.
