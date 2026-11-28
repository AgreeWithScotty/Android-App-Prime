# Android-App-Prime

## Branches

- `main` = new builds
- `testing` = test channel
- `release` = public channel

Updates go `main` -> `testing` -> `release`, never straight to `release`.

Run **Update repository** manually from Actions (`workflow_dispatch` on `main`). It publishes the newest testing APK and, when `release` has one, the public APK. Stable URLs: https://github.com/AgreeWithScotty/Android-App-Prime/releases/latest/download/SmoothPrime.apk and https://github.com/AgreeWithScotty/Android-App-Prime/releases/download/testing/SmoothPrime-testing.apk.
