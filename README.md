# Bindas Files

**Bindas Files** is a fast, all-in-one Android File Manager built with **Material 3 Expressive** design, frosted zero-border cards, a blurred floating bottom dock, and full **Light/Dark Monet** dynamic theming — created by **Bhupati Sahu (Bindas B)**.

## Features

- **Clean Home Hub**: Storage usage rings (Internal Storage + auto-detected SD Card / USB OTG), list-style Quick Access (Downloads, Documents, Camera, Screenshots, Movies, Scans), Categories, and Recent Files.
- **Full Native File Manager**: Select All, Copy & Move across storages, Rename, Delete with permanent confirmation dialog, Compress to ZIP, Share, Properties, Search, Sort, Grid/List toggle, Hidden Files toggle, and LRU-cached native APK app icons.
- **Look & Feel Customization (`Settings`)**:
  - **Theme Modes**: System, Light, Dark, and pure AMOLED Black.
  - **Light & Dark Monet**: Android 12+ Material You dynamic wallpaper colors + custom Expressive accent palettes.
  - **Layout & Shape Controls**: Live sliders for card translucency and corner roundness, default Grid/List view, Hidden Files, and smooth animations.
- **Built-in Viewers, Editors & Tools**:
  - **Photo Viewer**: Swipe smoothly between photos in the same folder with double-tap/pinch zoom, rotate, share, and file info.
  - **Video Player (Media3)**: Playback speed (`0.5x`–`2.0x`), aspect ratio toggle (`FIT`/`ZOOM`/`FILL`), landscape rotation toggle, and screen touch lock.
  - **Document Scanner & Scan Studio (ML Kit)**: Scan multi-page documents with filters (Original, Magic Color, B&W, Grayscale, Vivid), crop, rotate, and export directly to PDF in your chosen folder.
  - **PDF Viewer**: Fast native `PdfRenderer` viewer.
  - **Text & Code Editor**: Syntax highlighting, Find & Replace, Undo/Redo history, symbol bar, font scaling, and unsaved indicator.
  - **Archive & Disk Image Extractor**: Inspect and extract `ZIP`, `RAR`, `TAR`, `TGZ`, `7Z`, `BZ2`, `GZ`, `.img`, and `.bin` files.
  - **Native Office Editors**: View and edit `DOC/DOCX` (word count, heading/bullet helpers), `XLS/XLSX/CSV` (live `=SUM/=AVG/=MIN/=MAX` formulas, add rows/columns), and `PPT/PPTX` (add/edit/delete slides).

## Build APK From Your Android Phone (Termux + GitHub Actions)

```bash
pkg update && pkg install git unzip gh -y
gh auth login
unzip BindasFiles-Android-Repo.zip -d ~/BindasFiles
cd ~/BindasFiles
git init
git branch -M main
git add -A
git commit -m "Bindas Files v1.8.1"
gh repo create BindasFiles --private --source=. --remote=origin --push
sleep 10 && gh run watch
rm -rf ~/storage/downloads/BindasFiles-APK && gh run download -n BindasFiles-APK -D ~/storage/downloads/BindasFiles-APK
```

Install **`app-release.apk`** from **`Downloads/BindasFiles-APK`**.

## License

MIT License — Copyright (c) 2026 **Bhupati Sahu (Bindas B)**.
