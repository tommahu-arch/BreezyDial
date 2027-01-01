# Breezy Dial

An Android home-screen widget showing a radial weather clock, fed only by
[Breezy Weather](https://github.com/breezy-weather/breezy-weather): the next 12 hours around the dial, current
conditions, a pressure curve and an optional precipitation histogram in the centre, analog hands on top. Personal project; "Breezy Dial" is a working name.

No internet or location permission, no analytics, no Google Play services.

## Install

Needs Android 13 or later and Breezy Weather 6.1.0 or later.

1. Install the APK from [Releases](https://github.com/tommahu-arch/BreezyDial/releases).
2. In Breezy Weather, enable data sharing.
3. Add the widget, grant access to Breezy data and choose a location.

## Build

`./gradlew assembleDebug`

## Licence

GPL-3.0, see [LICENSE](LICENSE). The Breezy data contract follows
[breezy-weather-data-sharing-lib](https://github.com/breezy-weather/breezy-weather-data-sharing-lib) (LGPL-3.0).
