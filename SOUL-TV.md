# Soul TV Store

This is an independently maintained Android TV fork of Aurora Store, based on
Aurora OSS revision aab087542cb156b145b3b89a4c0fafe20cce7f43 (version 4.8.6).
It is not an official Aurora or Google release. Changes were made on 2027-01-01.
The upstream GPL-3.0-or-later license, notices, sources and build scripts are included.

## Install and sign in

This build is 4.8.6-soul.3, version code 80. On a device with the previous Soul TV Store
build, choose Update when opening the APK. Your settings remain in place. The one
old default service address is removed if it was the only address. Custom sets are retained.

Choose Continue as guest (the initial focus) for the catalog without a saved Google account. This opens
Search using Aurora's web catalog. The Red Ball 4 shortcut opens its listing.
The existing account-free Play client handles app details and eligible downloads.
Some apps, account operations and updates require sign-in. Availability varies by
region, device and service. A guest is never marked as signed in.

Choose Anonymous to request a real session. If the list is empty, this explicit
action selects the upstream Aurora OSS service and saves it for refresh. Existing
custom settings are respected. No request is made by Guest. An online TV user with
no saved account who explicitly chose Anonymous is offered guest search automatically
on a dispenser failure, including 403. The notification distinguishes guest mode
from a signed-in session. A refusal is not retried. The server remains in control.

Choose Google to open the existing sign-in page. The arrows move a pointer and OK
taps the center dot. Hold an arrow to move faster or scroll at an edge.
Menu switches to field navigation. Down goes forward and Up goes back one field.
OK activates the focused control. Press Menu again to return to the pointer.
Use the Fire TV keyboard for typing and Back to close the keyboard. Play/Pause also toggles pointer mode and fast forward and rewind scroll by half
a page. IME actions are left with the editor. The changes apply to TV only.
Authentication is handled by the existing Aurora and Google flow. Google may refuse
a login in an embedded browser. Never share passwords or verification codes here.

## Using the remote

Open Search in the side menu. Press OK on the field to edit it. Submit with the
keyboard search button. When the app receives Down while editing nonempty text, it
also submits the query. If the system keyboard handles Down internally, use its Done
or Search button first. Moving back onto the field leaves the keyboard closed.
Back from a result takes you to the field. Back again clears the query.
Use the Red Ball 4 shortcut to request the FDG listing directly.

## Changes and limitations

- The app uses package io.thesoul.auroratv. It can coexist with Aurora Store and has its own data.
- TV search tries the current device session first when possible. An empty or unavailable
  device search falls back to the wider web catalog. Results may include phone apps.
- Recent searches stay on the device and can be cleared. Suggestions wait until typing
  pauses for 300 ms. Aurora's existing web suggestions service receives the partial query.
- Each tile decodes one bounded image. The focus outline replaces the zoom effect.
  Moving to the navigation drawer leaves the app grid at a fixed width.
- TV support is labeled when Play provides explicit TV metadata. After installation
  the details page looks for a TV launcher. This does not verify remote controls or
  the availability of Google Play services on your device.
- Store catalog data and downloads still depend on Aurora and Google services.
  The fork has no automatic self-update feed. Updates for installed apps remain available.
  No credentials or public token dispenser are bundled as defaults.

## Building

Install JDK 21, Android SDK platform android-37.0 and Build Tools 36.0.0.
Set ANDROID_HOME. The upstream build reads git metadata. If starting from this ZIP,
initialize an empty local repository with a local commit in this directory.

    git init
    git add .
    git -c user.name=Local -c user.email=build@localhost commit -m "Local TV build"
    chmod +x gradlew
    ./gradlew :app:assembleTvRelease

The release build in `app/build/outputs/apk/tv/release` is unsigned by default.
Use your own private Android release key with apksigner. Keep it private for updates.

This source bundle excludes all keystores. To run debug builds that require the
public AOSP debug fixture, restore `app/testkey.jks` from the
[matching Aurora OSS source revision](https://gitlab.com/AuroraOSS/AuroraStore/-/tree/aab087542cb156b145b3b89a4c0fafe20cce7f43/app)
or copy that file from the original Aurora-based source package into your local checkout.
The test key is publicly known. Never use it for a release.

## Regression tests

    ./gradlew :app:testTvDebugUnitTest --tests '*GuestFallbackTest' --tests '*DispenserRetryTest' --tests '*TvSearchPolicyTest' --tests '*DeviceSearchTest'
    ./gradlew :app:connectedTvDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.aurora.store.tv.ui.home.TvRemoteSearchTest

    ./gradlew :app:connectedTvDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.aurora.store.tv.ui.SignInRemoteTest

The remote tests require an Android emulator or test device. They use local fixtures
to exercise delayed result delivery, directional navigation and accidental editor re-entry.
