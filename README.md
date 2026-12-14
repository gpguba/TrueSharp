# TrueSharp

Offline Android app that sharpens blurred or pixelated number plates, text and faces from dashcam and CCTV images without inventing detail. It measures the blur (motion, focus or pixelation) from the image itself, reverses it with physics-based deconvolution, and reports how far to trust the result:

- **Plates and text:** each character with its probability and alternatives, plus a self-test accuracy for the image's blur and character size
- **Faces:** effective pixels across the face, rated on the IEC 62676-4 detect / observe / recognise / identify scale
- **Every image:** a check that the result reproduces the original when re-blurred, a map of unreliable areas, and the finest detail that can be recovered

## Download

Latest APK: https://github.com/gpguba/TrueSharp/releases/latest/download/TrueSharp.apk

Every push to `main` builds a new APK with GitHub Actions and publishes it as a release.

## Using it

Open a photo or video (or share one to TrueSharp from the gallery or a dashcam app), pinch to zoom, drag a box around the plate or face, set the number of characters, and tap **Sharpen**. Results save to `Pictures/TrueSharp`.

## Layout

- `app/src/main/assets/index.html`: the whole app (restoration engine, character reader and UI in one self-contained page; the engine runs in a background worker)
- `app/src/main/java/.../MainActivity.java`: WebView wrapper that serves the page from a private https origin and adds file picking, saving to Pictures, sharing, and "Share to / Open with TrueSharp"
- `app/truesharp.keystore`: signing key, kept in the repo so each build installs over the previous one (not a secret; don't reuse it for anything else)
