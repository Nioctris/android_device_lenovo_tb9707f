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

Questions and bug reports: [XDA thread](https://xdaforums.com/t/rom-unofficial-17-gen-1-lineageos-24-0-for-legion-y700-2022-tb-9707f.4813616/).

## Installation

Unofficial builds are signed with their own keys. A release contains the
signed zip, `copy-partitions-tb9707f-signed.zip` and four images: `boot.img`,
`dtbo.img`, `vbmeta.img` and `recovery.img` (check them against
`SHA256SUMS`).

Before you start:

- An unlocked bootloader.
- Stock ZUI 15.0.342 or 15.0.418 on the tablet (both are tested). LineageOS
  uses the stock modem, DSP and bootloader firmware, which are not part of
  the zip.
- Installing wipes the tablet. Back up everything first.
- You need `adb` and `fastboot` (Android platform tools) on a computer.

First installation:

1. Reboot to the bootloader (Volume down + Power) and flash the images:

   ```bash
   fastboot flash boot boot.img
   fastboot flash dtbo dtbo.img
   fastboot flash vbmeta vbmeta.img
   fastboot flash recovery recovery.img
   fastboot reboot recovery
   ```

2. Make both A/B slots run the same stock firmware (modem, DSP, bootloader
   and the rest; the LineageOS zip doesn't carry them): Apply update >
   Apply from ADB, then on the computer
   `adb sideload copy-partitions-tb9707f-signed.zip`. It copies the firmware
   of the active slot to the other one and checks the copy. Then Advanced >
   Reboot to recovery.
3. In LineageOS Recovery: Factory reset > Format data / factory reset.
   The stock data and encryption can't be kept.
4. Apply update > Apply from ADB, then on the computer:

   ```bash
   adb sideload lineage-24.0-YYYYMMDD-UNOFFICIAL-tb9707f-signed.zip
   ```

   The recovery checks the zip signature against the build's key.
5. Optional: Google apps. Before the first boot, sideload
   [MindTheGapps for Android 17 (arm64)](https://github.com/MindTheGapps/17.0.0-arm64/releases/latest)
   the same way, and let the recovery reboot it. The zip is signed with the
   MindTheGapps key, so the recovery warns about the signature: choose Yes.
   This zip has not been tested here; a build with the same project's
   Google apps built in was.
6. Reboot system. The first boot takes a few minutes.

Updates: Settings > System > System update finds, downloads and installs new
builds. Sideloading the next zip from the recovery works too. Either way the
update goes to the other A/B slot and keeps your data. The Updater asks
`y700-ota.duckdns.org` for the build list (that server sees the device's IP
address, build type and current build number) and downloads the zip from
GitHub Releases.
A build signed with other keys (an official or another unofficial build)
needs a data wipe.

Another system in the other slot (for example U-Boot and a Linux
distribution): an update replaces `boot`, `dtbo`, `vbmeta`, `vbmeta_system`
and `recovery` of that slot, so the other system would no longer boot. The Updater refuses to
install then, and the recovery asks first. To keep both systems, don't
sideload: extract the images from the zip's `payload.bin` (for example with
payload-dumper-go) and flash them to the slot LineageOS runs from. With
LineageOS running, `adb reboot fastboot`, check that
`fastboot getvar current-slot` names its slot, and `fastboot flash` each of
`boot`, `dtbo`, `vbmeta`, `vbmeta_system`, `recovery`, `system`,
`system_ext`, `product`, `vendor` and `odm`. Such an update has no fallback slot: back up first.

Going back to stock: flash a stock ZUI package with the Lenovo
tools (or QFIL) and relock the bootloader only after that.

Notes:

- Verified boot stays off (the bootloader stays unlocked): the Lenovo
  bootloader does not accept custom AVB keys.
- Play Integrity passes neither DEVICE nor STRONG with an unlocked
  bootloader; some banking apps and Netflix in Play Store may refuse to work.
  Widevine stays L1.
- HDR10/HLG/HDR10+ video plays with tone mapping for the 500-nit panel, as
  on stock.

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
a framework NPE, video recording in Aperture, Bluetooth SBC XQ and dual SBC
offload, the face unlock service). Apply them once after `repo sync`:

```bash
device/lenovo/tb9707f/patches/apply.sh
source build/envsetup.sh
lunch lineage_tb9707f cp2a userdebug
m bacon
```

`cp2a` is the LineageOS 24.0 release configuration (stable flags, the
current security patch level). Release builds are signed with private keys
kept outside the repositories: build `m target-files-package otatools`, then
`sign_target_files_apks -o -d <keys> ...` and `ota_from_target_files -k
<keys>/releasekey ...` (each APEX needs its own key, see
`META/apexkeys.txt`). `daxService` is signed with the platform key, so it is
re-signed with the rest.

### Optional: Google apps and face unlock

Neither is part of a build made from the manifest above. The released builds
include face unlock, but no Google apps.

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

- Display 60/120 Hz and adaptive refresh (60 Hz on static content, 30 Hz optional),
  brightness and auto-brightness, LiveDisplay picture adjustment and color
  calibration
- Touch (stock Novatek firmware), pen input, double-tap to wake
- Wi-Fi, Bluetooth (A2DP offload including LDAC, SBC XQ), sensors (SSC:
  accelerometer, gyro, compass, light, proximity), dual haptic motors
- Speakers (CS35L45, stock gain and speaker protection), built-in
  microphones, 3.5 mm headset with microphone, Dolby Atmos
- Rear camera (photo, video), front camera, face unlock (in the released
  builds, see above)
- Charging, charging limit, bypass charging, deep sleep; the battery level
  comes from the pack's BQ27541 gauge, as on stock
- Side switch (see Legion Extras below)

Legion Extras (LenovoParts; launcher app, also in Settings and quick settings):

- Power: live charger, battery and charge pump readings, battery health,
  bypass charging, fast charging and a charging power cap
- Performance profiles (power saving, balanced, performance) with live CPU,
  GPU, temperature and memory readings
- Power and load charts keep recording in the background (last 10 minutes)
- Display: refresh rate, refresh rate counter, color calibration wheel with
  saturation and a lock, test images
- Overlay over all apps (also a quick settings tile): real frame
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
- Display output over USB-C: builds up to 20261228 work only on some
  plug-ins. Fixed in the kernel source, the next build will include it.
- WGP pens: the axis scale is corrected in the kernel source, but not yet
  confirmed with a pen.
- Headset button thresholds need calibration.

## Tools

`patches/build_soong.patch` only limits soong's memory use (GOMEMLIMIT
22 GiB); skip it on hosts with plenty of RAM.

`tools/copy-partitions/` is the source of the copy-partitions zip (step 2
of the installation): zip `META-INF` and sign it with the release key
(`signapk -w`).

`tools/ram-test/` holds the early kernel bring-up tools (U-Boot RAM boot with
a diagnostic initramfs). The Lineage build does not use them.
