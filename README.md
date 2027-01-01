# Soul TV Store

Soul TV Store is an independent fork of [Aurora Store](https://gitlab.com/AuroraOSS/AuroraStore) for Fire TV and Android TV. It focuses on two places where a remote can be awkward to use — searching the catalog and moving between controls on a web sign-in page.

**4.8.6-soul.3** · Version code 80 · `io.thesoul.auroratv`

The TV build uses a separate package ID, so it can coexist with Aurora Store. Aurora OSS develops the original client. This fork is maintained independently by [TheSoul · @Yousif-YSF](https://github.com/Yousif-YSF) and has no affiliation with Google or Amazon.

## Choose how to browse

| Option | Behavior |
| --- | --- |
| Continue as guest | Opens catalog search without requesting an anonymous session. Some downloads and updates require a session. |
| Anonymous | Requests a session through the configured service. If the request fails while online with no saved account, the app can open guest search and explain the change. |
| Google | Opens the existing sign-in page with additional remote controls. The service may decline embedded sign-in. |

Guest mode never marks the user as signed in. Search can fall back to broader web results, so a result may be intended for phones. A TV label indicates available compatibility information. It cannot guarantee that every screen works with a remote.

## Remote controls

- **Search** — Press OK to edit, then use the keyboard’s Search or Done button. Back returns from the results to the field. Press Back again to clear the query.
- **Pointer mode** — Use the arrows to move the dot and OK to activate the control underneath it. Hold a direction to move faster.
- **Field mode** — Press Menu or Play/Pause to switch modes. Down advances to the next field, Up moves back and OK activates the focused control.
- **Scrolling** — Fast-forward and rewind move half a page. Back closes the on-screen keyboard.

## Build

Use a Git checkout with at least one commit. Install JDK 21, Android SDK platform `android-37.0` and Build Tools 36.0.0, then set `ANDROID_HOME`.

```sh
chmod +x gradlew
./gradlew :app:assembleTvRelease
```

The default release output in `app/build/outputs/apk/tv/release/` is unsigned. Keep your release key private. For debug builds, restore the upstream public AOSP test keystore locally. See [build and test details](SOUL-TV.md) for the file location and remote tests.

## Testing and privacy

Local tests cover guest fallback and simulated remote input. Live account sign-in, downloads and physical Fire TV behavior still need verification. Catalog availability depends on upstream services. Recent searches are stored locally and can be cleared. Suggestions send partial queries to the upstream service.

When reporting a focus issue, include the device, OS version, screen, button sequence and where focus ended up. Never include credentials, tokens or verification codes.

## Upstream and licensing

Based on Aurora Store 4.8.6 at [revision aab0875](https://gitlab.com/AuroraOSS/AuroraStore/-/tree/aab087542cb156b145b3b89a4c0fafe20cce7f43). TV changes were made on January 1, 2027. The [original README](README.upstream.md), [GPL-3.0-or-later license](LICENSE), component licenses and attribution notices are preserved. Send feedback about these TV changes to this fork.
