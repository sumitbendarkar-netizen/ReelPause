# ReelPause

**A local-first anti-doomscrolling app for Android and the web.** ReelPause recognizes rapid scrolling, forecasts whether a streak may continue and offers an optional breathing break. You can also set a session limit and review your weekly activity.

[**Launch the web app**](https://sumitbendarkar-netizen.github.io/ReelPause/) · [**Read the illustrated guide**](docs/ReelPause-Guide.pdf) · [Android test APK](https://sumitbendarkar-netizen.github.io/ReelPause/ReelPause.apk) · [Browser extension ZIP](https://sumitbendarkar-netizen.github.io/ReelPause/ReelPause-extension.zip)

[![Android](https://github.com/sumitbendarkar-netizen/ReelPause/actions/workflows/android.yml/badge.svg)](https://github.com/sumitbendarkar-netizen/ReelPause/actions/workflows/android.yml)
[![Pages](https://github.com/sumitbendarkar-netizen/ReelPause/actions/workflows/pages.yml/badge.svg)](https://github.com/sumitbendarkar-netizen/ReelPause/actions/workflows/pages.yml)

[![Dashboard with a fictional example week](docs/dashboard.png)](https://sumitbendarkar-netizen.github.io/ReelPause/)

## Try it in one minute

1. Open [ReelPause](https://sumitbendarkar-netizen.github.io/ReelPause/). Under **Settings**, select a 10-second breathing break. Leave early reminders enabled.
2. On **Today**, choose **Try the detector**. Swipe up or tap eight times within 20 seconds, about one second apart.
3. Choose **Take a break** and follow the breathing circle. A finished break appears under **Activity**. Practice swipes stay out of your history.
4. Choose **Preview a sample week** to see the chart populated with fictional activity. Switch back to **Last 7 days** for your records.

## Where it works

| Version | What it measures | Setup |
|---|---|---|
| Android 8+ test build | Scroll events in selected Instagram, YouTube and TikTok packages. Ordinary feeds can count too. | Install the [signed APK](https://sumitbendarkar-netizen.github.io/ReelPause/ReelPause.apk). Select apps in Settings. Review the permissions disclosure in the app. |
| Desktop Chrome or Edge | Wheel, vertical touch, supported navigation keys and route changes on Instagram Reels, YouTube Shorts and TikTok feed/video paths. | Extract the [extension ZIP](https://sumitbendarkar-netizen.github.io/ReelPause/ReelPause-extension.zip). At `chrome://extensions` or `edge://extensions` enable Developer mode and choose Load unpacked. Select the folder containing `manifest.json`. Reload any previously open feed tabs. |
| Web, iPhone or offline HTML | Manual timer, practice swipes and guided break sessions. Websites cannot monitor other apps. | Use the [web app](https://sumitbendarkar-netizen.github.io/ReelPause/) or Add to Home Screen. After the first load, supported browsers cache the interface. Return to the page if a sleeping tab delays a timer. |

**Android permissions.** Cross-app recording starts off. For automatic monitoring, choose the specific apps you want, then open **Permissions**. Allow notifications if you want reminders. Review the disclosure before choosing **Agree and open Accessibility**. Android lists the service as **ReelPause scroll reminders**. You can disable it there at any time. Some devices restrict Accessibility for sideloaded APKs. The manual timer works without it. This is a test build outside Google Play. Install only from a trusted source. [Published checksums](downloads/SHA256SUMS) cover both packages.

## Design

- **Session detection.** Merge signals closer than 800 ms in the Android service and extension. A gap greater than 45 seconds starts a new session. Time is estimated between the first and last accepted events. Passive watching can be missed. Changing apps or browser tabs may split sessions.
- **Three reminder paths.** A 10-minute session limit runs independently of early reminders. With early reminders enabled, eight events within 20 seconds can trigger a prompt. After 50 seconds a model also checks for a likely continued streak. A two-minute cooldown limits repeat prompts in automatic sessions.
- **User control.** Android can post a notification. The extension displays a dismissible overlay. The daily goal is a progress indicator. Completing the countdown logs a break, even if the user chose to look at the screen.
- **Local storage.** No account, analytics, backend or cross-device sync. The APK declares no internet permission. The Android service receives filtered scroll events and reads package names and timing without retrieving window contents or performing gestures. The extension checks the current route locally and stores no video URLs, typed text or media. Each installation keeps a limited local history, filtered to 30 days and at most 500 recent entries when viewed. **Settings → Clear history** removes records. Exported copies remain under your control.

## Time-series model

[The simulator](ml/train.py) creates 2,000 synthetic sessions from 500 fictional users with differing pace and persistence. The model predicts whether the **next 30 seconds** will contain at least eight signals and at least one in each ten-second bin. It uses only five prior ten-second counts, each capped at ten. Features are total count, newest count, pace change, nonempty bins, peak and absolute change sum.

A logistic regression is trained with standardized features. The scaler is folded into the [exported coefficients](shared/model.json) so Java and JavaScript can run the same model offline. The split holds out users, with 350 for training, 75 for validation and 75 for testing. Seed 42. Validation F1 selected a 0.32 cutoff.

| Synthetic test metric | Repeat the preceding 30-second pattern | Forecast model |
|---|---:|---:|
| Accuracy | 72.89% | 73.60% |
| Precision | 46.27% | 47.72% |
| Recall | 55.09% | 62.92% |
| F1 | 0.5030 | 0.5428 |

[Full results](ml/results.json) include ROC-AUC **0.7714**, average precision **0.5208** and 1,538 test windows. Always predicting no continued streak scores 75.10% accuracy and zero recall. At the chosen threshold, 264 of 505 positive forecasts were false alarms. The classifier trades some accuracy for sensitivity. These are simulated forecast results. Real-world accuracy, mental health outcomes and screen-time reduction have not been established.

## Build and test

Use Python 3.12, Node.js 22+ and JDK 21. Building the web app requires only the Python standard library.

```bash
git clone https://github.com/sumitbendarkar-netizen/ReelPause.git
cd ReelPause
python scripts/build.py
node --test tests/engine.test.js
python tests/parity.py
python -m http.server 3973 --bind 127.0.0.1 -d site
```

Open http://127.0.0.1:3973. The build writes the website to `site/`, the unpacked extension to `build/extension/` and an offline HTML file and extension ZIP to `dist/`. For browser tests with the server running, use the Playwright setup from [the Pages workflow](.github/workflows/pages.yml). Tests use intercepted HTML fixtures without connecting to personal feeds.

```bash
python -m venv .venv
source .venv/bin/activate
python -m pip install -r ml/requirements.txt
python ml/train.py
python scripts/build.py
```

For Android, set `ANDROID_HOME` to the SDK with platform 35 and build-tools 35.0.0 installed. Run `bash scripts/android.sh` after the web build. The script calls AAPT2, the Java compiler, D8, zipalign and apksigner. A local test key is generated under `build/` and stays out of Git. A differently signed build cannot update an installed APK in place. Back up records before uninstalling.

| Component | Source |
|---|---|
| Timer, charts, practice feed and breathing guide | [web](web) |
| Event windows, routing and scoring | [shared](shared) |
| Android WebView and optional AccessibilityService | [android](android/src/app/reelpause) |
| Manifest V3 extension | [extension](extension) |
| Build scripts and automated checks | [scripts](scripts) · [tests](tests) · [Actions](https://github.com/sumitbendarkar-netizen/ReelPause/actions) |

An Android 14 emulator check verifies installation and dashboard launch. Physical-device notification delivery and real social feed changes require further testing.

Built by **Sumit Bendarkar**. [MIT license](LICENSE) for project code. [Geist](web/Geist-LICENSE.txt) and [Lucide](web/Lucide-LICENSE.txt) retain their licenses.
