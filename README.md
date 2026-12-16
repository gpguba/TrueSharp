# TrueSharp

Offline Android app that sharpens blurred or pixelated number plates, text and faces from dashcam and CCTV images without inventing detail. It measures the blur (motion, focus or pixelation) from the image itself, reverses it with physics-based deconvolution, and reports how far to trust the result:

- **Plates and text:** each character with its probability and alternatives, plus a self-test accuracy for the image's blur and character size
- **Faces:** effective pixels across the face, rated on the IEC 62676-4 detect / observe / recognise / identify scale
- **Every image:** a check that the result reproduces the original when re-blurred, a map of unreliable areas, and the finest detail that can be recovered

## Download

Latest APK: https://github.com/gpguba/TrueSharp/releases/latest/download/TrueSharp.apk

Every push to `main` builds a new APK with GitHub Actions and publishes it as a release.

## Using it

Open a photo or video (or share one to TrueSharp from the gallery or a dashcam app), pinch to zoom, drag a box around the plate or face, set the plate format (for example 1AB 2CD) or the number of characters, and tap **Sharpen**. Results save to `Pictures/TrueSharp`.

- **Video:** pick the clearest frame; TrueSharp lines up the plate or face in up to 25 nearby frames to a fraction of a pixel, drops frames that don't match, and merges the rest (on a 2× finer grid when the sub-pixel offsets allow) before sharpening.
- **Plates:** only the characters on the plate are read (the area with dense character strokes), whatever is around it; dark-on-light or light-on-dark is judged from the plate margin. The reading is shown over the image, colour-coded by confidence, and included in saved images.

## Credits

- Plate locating: YOLOv9-tiny licence-plate detector from [open-image-models](https://github.com/ankandrew/open-image-models) (MIT), run on the device with [onnxruntime-web](https://github.com/microsoft/onnxruntime) (MIT). It only finds where a plate is; it never reads or redraws characters.
- AI second opinion for text: PP-OCRv6 small text recogniser from [PaddleOCR](https://github.com/PaddlePaddle/PaddleOCR) (Baidu, Apache-2.0), packaged by [RapidOCR](https://github.com/RapidAI/RapidOCR) (Apache-2.0).
- AI second opinion: cct-xs-v2 global plate reader from [fast-plate-ocr](https://github.com/ankandrew/fast-plate-ocr) (MIT). It reads the original pixels and is shown beside TrueSharp's own reading; it never changes it.

## Layout

- `app/src/main/assets/ort/`, `models/plate512.onnx`: on-device plate detector runtime and model
- `app/src/main/assets/index.html`: the whole app (restoration engine, character reader and UI in one self-contained page; the engine runs in a background worker)
- `app/src/main/java/.../MainActivity.java`: WebView wrapper that serves the page from a private https origin and adds file picking, saving to Pictures, sharing, and "Share to / Open with TrueSharp"
- `app/truesharp.keystore`: signing key, kept in the repo so each build installs over the previous one (not a secret; don't reuse it for anything else)
