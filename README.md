# LineageOS device tree for the Lenovo Legion Y700 2022 (TB-9707F)

| | |
|---|---|
| SoC | Qualcomm SM8250-AC (Snapdragon 870, kona) |
| RAM / storage | 12 GB / UFS 3.1 |
| Display | 8.8" 2560x1600 120 Hz, NT36523 TDDI (dual-DSI C-PHY), KTZ8866 backlight |
| Audio | 2x CS35L45 (CSPL), WCD938x 3.5 mm jack, Dolby Atmos |
| Wi-Fi / BT | QCA6390 |
| Shipped with | ZUI 15 (Android 13, vendor Android 11) |

Target: `lineage_tb9707f`, LineageOS 24.0.

## Sources

```xml
<!-- .repo/local_manifests/tb9707f.xml -->
<manifest>
  <remote name="nioctris" fetch="https://github.com/Nioctris" />
  <project path="device/lenovo/tb9707f" name="android_device_lenovo_tb9707f" remote="nioctris" revision="lineage-24.0" />
  <project path="vendor/lenovo/tb9707f" name="proprietary_vendor_lenovo_tb9707f" remote="nioctris" revision="lineage-24.0" />
  <project path="kernel/lenovo/sm8250" name="android_kernel_lenovo_sm8250" remote="nioctris" revision="lineage-24.0-tb9707f" />
</manifest>
```

The kernel is a fork of
[Sparxikle/android_kernel_lenovo_sm8250](https://github.com/Sparxikle/android_kernel_lenovo_sm8250)
(`vendor/kona-perf_defconfig` + `vendor/lenovo/tb9707f.config`, Clang r450784d).

Proprietary files come from
[proprietary_vendor_lenovo_tb9707f](https://github.com/Nioctris/proprietary_vendor_lenovo_tb9707f)
(ZUI 15.0.342). Some Dolby blobs there are not stock, see its README before
running `extract-files.py`.

## Build

A few LineageOS projects need local fixes (missing includes, `vendor_available`
for libraries the stock blobs link against, recovery on the split DSI panel,
a framework NPE, Bluetooth SBC XQ and dual SBC offload, the face unlock
service). Apply them once after `repo sync`:

```bash
device/lenovo/tb9707f/patches/apply.sh
source build/envsetup.sh
lunch lineage_tb9707f trunk_staging userdebug
m bacon
```

### Optional: Google apps and face unlock

Neither is part of a default build.

- Google apps: add MindTheGapps and build with `WITH_GMS=true`
  (the blobs are in Git LFS, run `git lfs pull` in `vendor/gapps`).
- Face unlock: add ParanoidSense. It uses the front camera and is a weak
  (Class 2) biometric, so it cannot authorize payments. The fork captures
  frames with Camera2; the stock Camera1 path gets no frames from this CamX
  HAL.

```xml
<remote name="mtg" fetch="https://gitlab.com/MindTheGapps" />
<project path="vendor/gapps" name="vendor_gapps" remote="mtg" revision="cinnamonbun" clone-depth="1" />
<project path="packages/apps/FaceUnlock" name="android_packages_apps_FaceUnlock" remote="nioctris" revision="17-tb9707f" clone-depth="1" />
```

## Boot and partitions

- Stock ABL, boot image header v2, no `vendor_boot` / `init_boot`.
- A/B, dynamic partitions in the stock `super` (`system`, `system_ext`,
  `product`, `vendor`, `odm`).
- The ABL-selected dtbo is the stock ZUI one (`prebuilt/dtbo.img`).
- The precompiled SELinux policy lives in `odm`: flash `odm` together with
  `vendor` after sepolicy changes.

## Status

Working:

- Display 60/120 Hz and adaptive refresh (down to 30 Hz on static content),
  brightness and auto-brightness, LiveDisplay picture adjustment and color
  calibration
- Touch (stock Novatek firmware), pen input, double-tap to wake
- Wi-Fi, Bluetooth (A2DP offload including LDAC, SBC XQ), sensors (SSC:
  accelerometer, gyro, compass, light, proximity), dual haptic motors
- Speakers (CS35L45), built-in microphones, Dolby Atmos
- Rear camera (photo, video), front camera, optional face unlock
- Charging, charging limit, bypass charging, deep sleep
- Side switch (rotation lock or Do Not Disturb)

Legion Extras (LenovoParts; launcher app, also in Settings and quick settings):

- Power: live charger, battery and charge pump readings, battery health,
  bypass charging, fast charging and a charging power cap
- Performance profiles (power saving, balanced, performance) with live CPU,
  GPU, temperature and memory readings
- Power and load charts keep recording in the background (last 10 minutes)
- Display: refresh rate, refresh rate counter, color calibration wheel with
  saturation and a lock, test images
- Performance overlay over all apps (also a quick settings tile): real frame
  rate of the app in front, CPU, GPU and memory load, charger power and
  signed battery power, each with a short graph; per-row colors, compact
  mode, update rate and corner
- Dolby Atmos: profiles, intelligent and graphic equalizer, virtualization,
  dialogue enhancer, volume leveler (also in Settings > Sound and as the
  audio effect panel of music players)
- Bluetooth audio: codec quality and per-headphone profiles
- Side switch action: silent mode, Do not disturb, performance profile, game
  mode (performance, Do not disturb, 120 Hz, overlay, bypass charging),
  microphone off or rotation lock; switching back restores the previous state

Known issues:

- USB-PD fast charging (PPS through the SMB1396 charge pumps) is being
  tuned: the pumps can trip their input current limit at full current.
- Display output over USB-C: the monitor is detected and works, but DP AUX
  only comes up on some plug-ins (the stock ROM is more reliable).
- 3.5 mm headphones are not re-tested: earlier builds hit a kernel panic on
  the WCD938x headphone path.
- Pen pressure/axis scale for WGP pens is not calibrated yet.
- Headset button thresholds need calibration.

## Tools

`patches/build_soong.patch` only limits soong's memory use (GOMEMLIMIT
22 GiB); skip it on hosts with plenty of RAM.

`tools/ram-test/` holds the early kernel bring-up tools (U-Boot RAM boot with
a diagnostic initramfs). The Lineage build does not use them.
