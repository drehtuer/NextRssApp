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
