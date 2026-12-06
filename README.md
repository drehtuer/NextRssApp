# NextRssApp

[![Build](https://github.com/drehtuer/NextRssApp/actions/workflows/build.yml/badge.svg)](https://github.com/drehtuer/NextRssApp/actions/workflows/build.yml)
[![License: GPL-3.0](https://img.shields.io/github/license/drehtuer/NextRssApp)](LICENSE)

> An RSS reader for Android that uses [Nextcloud News](https://github.com/nextcloud/news) as its backend.

Feeds are subscribed and organized in Nextcloud; the app shows the unread entries, in the app and in a home-screen
widget, and marks them read on the server, so the read state is the same on every device. Images, webcomics in
particular, are rendered natively instead of in a web view.

The target device is a Google Pixel 10a on Android 17.

## Building

Builds run in the devcontainer, which uses the shared images of
[BuildContainers](https://github.com/drehtuer/BuildContainers):

```sh
devcontainer up   --workspace-folder .
devcontainer exec --workspace-folder . ./gradlew coverageReports :app:assembleDebug
```

### Static analysis

CI runs three checks on every module, set up once in the root `build.gradle.kts`:

```sh
devcontainer exec --workspace-folder . ./gradlew ktlintCheck detekt lint
```

- **ktlint** checks the formatting, with the style in `.editorconfig`; `./gradlew ktlintFormat` fixes what it can.
- **detekt** checks the Kotlin code for complexity, likely bugs and naming: the default rules plus the overrides in
  `config/detekt/detekt.yml`. Its copies of the formatting rules are off, so that ktlint alone decides on formatting.
- **Android lint** checks `:app` and `:data` against the platform. Warnings fail the build like errors, and `:app` also
  lints the modules it depends on. The checks that only report a newer version of a dependency, of the Android Gradle
  plugin or of Gradle are off: they would fail a build that changed nothing, and updates are Renovate's job.

The findings that were already in the code when the checks were added are recorded in baseline files next to each
module's build file (`ktlint-baseline.xml`, `detekt-baseline.xml`, `lint-baseline.xml`) and are not reported again;
anything new fails the build. Fix what a baseline lists and then shrink it with `ktlintGenerateBaseline`,
`detektBaseline` or `updateLintBaseline`, but never regenerate a baseline to make a new finding go away.

## Documentation

- [Architecture](doc/architecture.md): modules, state machines, and the transitions between the screens.
- [Nextcloud adapter](doc/nextcloud.md): login with Login Flow v2, and sync with the News API.
- [Android adapter](doc/android.md): wiring, background work, screens, widget and credential storage.
- [Database](doc/database.md): tables, queries and transactions of the local database.

## Planning

The design, specifications and tasks are kept with [OpenSpec](https://github.com/Fission-AI/OpenSpec) in
[openspec/](openspec/).

## License

NextRssApp is free software: you can redistribute it and/or modify it under the terms of the GNU General Public License
as published by the Free Software Foundation, either version 3 of the License, or (at your option) any later version.
See [LICENSE](LICENSE).
