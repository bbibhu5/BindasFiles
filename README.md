# Bindas Files

**Bindas Files** is an all-in-one Android File Manager crafted with **Liquid Glass** surfaces, **Material 3 Expressive** motion, and full **Light/Dark Monet** dynamic theming — created by **Bhupati Sahu (Bindas B)**.

## Highlights

- **Home Hub**: Quick Access pills (Downloads, Documents, Camera, Screenshots, Movies, Scans), Storages (Internal + auto-detected SD/USB OTG volumes), Cloud Drives with live connection badges, Categories, and Recent Files.
- **Look & Feel Customization (`Settings`)**:
  - **Theme Modes**: System, Light, Dark, and pure AMOLED Black.
  - **Light & Dark Monet**: Android 12+ Material You dynamic wallpaper colors + 5 custom Expressive accent palettes.
  - **Liquid Glass & Shape Controls**: Live sliders for Glass Intensity and Corner Roundness, Grid/List default layout, Hidden Files, and Expressive Spring Animations.
- **Upgraded File Icons**: Dual-tone gradient `FileIconBadge` tiles with crisp extension pills (`PDF`, `DOCX`, `XLSX`, `PPTX`, `ZIP`, `RAR`, `IMG`, `BIN`, `KT`, `MP4`, `APK`, etc.) and an adaptive Folder-with-Cloud launcher icon.
- **Built-in Cloud Drives**: Google Drive, OneDrive, Dropbox, MEGA, and WebDAV/Nextcloud/Koofr.
- **Built-in Viewers, Editors & Extractors**: Photo Viewer, Media3 Video Player, ML Kit Document Scanner + PDF Viewer, Syntax-Highlighted Code & Text Editor, ZIP/RAR/TAR/TGZ/7Z/BZ2/BIN/IMG Extractor, and Native DOC/DOCX, XLS/XLSX/CSV, PPT/PPTX Viewer & Editor.

---

## Build APK From Your Android Phone (GitHub Actions / Termux)

```bash
pkg update && pkg install git unzip -y
unzip BindasFiles-Android-Repo.zip -d BindasFiles
cd BindasFiles
git init
git branch -M main
git add .
git commit -m "Initial commit: Bindas Files v1.1.0"
git remote add origin https://github.com/<YOUR_USERNAME>/BindasFiles.git
git push -u origin main
```

Open your repository's **Actions** tab on GitHub and download **BindasFiles-Debug-APK** from the workflow artifacts.

## License

MIT License — Copyright (c) 2026 **Bhupati Sahu (Bindas B)**.
