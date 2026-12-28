# Dolby Atmos in Legion Extras

The Dolby Atmos section of Legion Extras (LenovoParts). The effect control
and the equalizer are imported from AOSPA's XiaomiDolby
(`swiitch-OFF-Lab/hardware_dolby`, branch `XiaomiDolby`, commit `bcc8cab`),
Apache-2.0. Local changes:

- merged into LenovoParts as a section (package `org.lineageos.lenovoparts.dolby`);
  the settings page is rewritten with SpaLib, the controller saves its own
  settings (`dolby`, `dolby_profile_N`, `dolby_presets` shared preferences);
- profiles limited to the ones in Lenovo's `dax-default.xml` (Dynamic, Movie,
  Music), the Voice profile (8) is not tuned here;
- IEQ preset values mapped to Lenovo's ids (1 detailed, 2 balanced, 3 warm);
- the ten sliders are labeled with the bands they set (every other one of the
  20 in `dax-default.xml`); the original labels, 32 Hz to 16 kHz, were not those;
- `EqualizerScreen` uses `MaterialTheme` (SpaLib on Android 16 dropped
  `SettingsTheme.colorScheme`).

The DAP effects, DMS libraries and `libdapparamstorage` come from the Motorola
DAX 3.6 set of the same repository: the stock Lenovo DAX 3.5 DAP ignores
parameter writes from this app. See `vendor/lenovo/tb9707f/proprietary-files.txt`.

## Headphone correction

`headphones/` gives each pair of headphones a correction from
[AutoEq](https://github.com/jaakkopasanen/AutoEq) (MIT), added to the user's
gains in the 20-band equalizer. `DolbyController.applyOutput()` runs when the
media output changes; the speakers get no correction. `res/raw/autoeq.txt` is
written by `tools/autoeq/update.py`.

The gains are sent in 1/16 dB (`UNITS_PER_DB`): `libswdap.so` limits each one
to +-576 and divides it by 16 on the way to the filters. The equalizer screen
converts them for its numbers; the original divided by 10 and showed too much.
