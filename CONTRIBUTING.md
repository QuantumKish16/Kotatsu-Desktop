#### Contributing to Kotatsu-Redo (Fork)

Thank you for your interest in contributing to **Kotatsu-Redo (Fork)**! Whether you want to report a bug, fix a broken manga source, improve the desktop reader UI, or optimize performance, your help is always welcome. 

**Note:** Kotatsu-Redo (Fork) is an unofficial desktop fork built with Kotlin and Compose Multiplatform, powered by [kotatsu-parsers-redo](https://github.com/Kotatsu-Redo/Kotatsu-Redo). 

#### Ways to Contribute

#### 1. Reporting Bugs & Broken Sources

* You can report issues directly from inside the app via **Menu (⋮) → Send Feedback / Report Bug**, which automatically attaches your environment diagnostics, or open a new issue on [GitHub Issues](https://github.com/margacis2/Kotatsu-Desktop/issues).
* Please include: 

  * **App Version** (e.g., v0.4.8)
  * **Operating System & Java Runtime**
  * **Steps to reproduce** the issue (and the source/manga title if it is a parser or download issue)
  * Any relevant error messages or screenshots

#### 2. Suggesting Features

* Open a **Feature Request** on GitHub Issues describing the problem you want to solve and how it should behave on desktop.
* Before starting work on a large feature, open an issue first to discuss the approach.

#### 3. Submitting Pull Requests (Code & UI)

##### Prerequisites

* **JDK 21** (or newer)
* **IntelliJ IDEA** (Community or Ultimate) with the Kotlin & Compose Multiplatform plugins enabled
* **Git**

##### Local Development Setup

1. **Fork** the repository and clone your fork locally: 

bash

git clone https://github.com/margacis2/Kotatsu-Desktop.git
cd Kotatsu-Desktop

Use code with caution.

Copy code text to clipboard.
2. Open the project in **IntelliJ IDEA** and let Gradle sync all dependencies.
3. Run the desktop application locally: 

bash

./gradlew :desktopApp:run

Use code with caution.

Copy code text to clipboard.

*(On Windows PowerShell/CMD, use .\gradlew.bat :desktopApp:run)*

##### Project Structure

* desktopApp/ — Compose Multiplatform desktop UI, reader screens, settings, Windows notifications, and .msi / portable packaging configuration.
* shared/ — Core business logic, MangaService, DesktopMangaContext (OkHttp, DoH DNS, cookies), UserDataStore (JSON & .bk.zip backup/restore), chapter downloader, and diagnostics.

##### Pull Request Guidelines

1. Create a descriptive branch from master: 

bash

git checkout -b fix/reader-shortcut-bug

Use code with caution.

Copy code text to clipboard.
2. Keep changes focused on a single bug fix or feature.
3. Follow standard Kotlin conventions and ensure the project compiles and runs cleanly with ./gradlew :desktopApp:run before submitting.
4. Open a **Pull Request** against master with a clear summary of your changes and screenshots/recordings if you modified the UI.

#### Manga Parser Issues

* Source scrapers come from **kotatsu-parsers-redo**.
* If a specific website changes its layout or blocks requests: 

  * Check whether the issue is desktop-specific (e.g., missing Referer header, DNS/SNI filtering, or DesktopMangaContext configuration) vs. an upstream parser change.
  * Upstream parser fixes can also be contributed directly to [Kotatsu-Redo](https://github.com/Kotatsu-Redo/Kotatsu-Redo).

#### Security Issues

Please **do not** report security vulnerabilities in public issues. Follow the instructions in [SECURITY.md](SECURITY.md) to report them privately.
