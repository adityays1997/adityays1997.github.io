# Personal ToolBox

Customised by **Aditya YS**

Personal ToolBox is my customised version of the open-source [ToolBox](https://github.com/jellykitsite/jellykitsite.github.io) project (MIT licence). I rebranded it, made it installable and fully offline, and built the Android app, using AI-assisted ("vibe") coding.

548+ private, offline tools for images, PDFs, data, code, files, audio/video, security and LaTeX. Everything runs on your own device. Nothing is uploaded, and it keeps working without internet.

**Open it:** https://adityays1997.github.io

## Install as an app

Open the link once while online, then:

- **iPhone / iPad:** in Safari, tap Share → **Add to Home Screen**
- **Android:** in Chrome, tap ⋮ → **Install app**
- **Windows / Mac / Linux:** in Chrome or Edge, click the install icon at the right of the address bar

**Android app (APK):** download from the [latest Android release](https://github.com/adityays1997/adityays1997.github.io/releases/tag/android-latest) and open it to install (allow "install unknown apps" for your browser when asked). `PersonalToolBox.apk` has everything, including the offline LaTeX editor (about 125 MB). `PersonalToolBox-lite.apk` is the same app without the LaTeX editor (about 8 MB). Neither needs internet, and neither has internet permission.

After that first visit every tool works offline. The LaTeX editor saves its engine the first time you use it.

## Tool categories

Images · PDF · Data · Developer · Text · Design · Files · Utilities · Media · Business · Security · Social

## How it's built

The source is in `clean-app/` (React + Vite + TypeScript). Pushing to `main` builds the site and deploys it to GitHub Pages through `.github/workflows/deploy-pages.yml`.

```bash
cd clean-app
npm ci
npm run dev          # local dev server
npm run build:web    # production build into dist-web/
npm run test:unit    # unit tests
```

## Android app

`android/` is a small native app that serves the built web app from files inside the APK to a WebView, with no internet permission. Downloads are saved to `Downloads/Personal ToolBox`. The same workflow builds it after the website and publishes both APKs to the `android-latest` release. It is signed with the key stored in the repository secrets `ANDROID_KEYSTORE_BASE64` and `ANDROID_KEYSTORE_PASSWORD`; if those are missing the APK is only test-built, not published.

## License

MIT, see [LICENSE](./LICENSE).
