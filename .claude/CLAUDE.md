# NextRss: project rules

NextRss is an Android RSS reader whose backend is the user's self-hosted Nextcloud News instance. The target device is
the **Google Pixel 10a** on Android 17. See [README.md](../README.md); the design, specifications and tasks are in
[openspec/](../openspec/).

## Modules

- `:domain` and `:nextcloud` are plain Kotlin/JVM modules. They must never depend on Android or AndroidX.
- All behaviour lives in `:domain`: parsing, sync decisions, state machines, use cases.
  `:nextcloud` is the HTTP client, `:data` persists what `:domain` decided, `:app` is UI, widget and wiring.
- Android-facing classes (ViewModels, workers, DAOs, Glance callbacks, the Keystore adapter) stay thin: they translate
  between Android APIs and `:domain` and contain no decisions of their own.

## Documentation

- The documentation is in [doc/](../doc/) and every document is linked from [README.md](../README.md).
- Code and documentation change together: a change that alters behaviour, a state machine, a screen transition, a
  request or the database schema updates the matching document in the same commit.
- The documents describe the code as it is. When they disagree, fix the document; `openspec/` holds the plan.
- Markdown is linted with markdownlint-cli2 (rules in `.markdownlint.yaml`, relaxed for OpenSpec's format in
  `openspec/.markdownlint.yaml`). CI runs it in `.github/workflows/markdown.yml`; run it before pushing:
  `devcontainer exec --workspace-folder . npx markdownlint-cli2@0.24.2`.
- Repository hygiene (whitespace, merge markers, private keys, executable bits, YAML/JSON/TOML/XML syntax) and the
  workflows (actionlint for syntax and shell, zizmor for security) are checked by [prek](https://prek.j178.dev) from
  `.pre-commit-config.yaml`, in CI by `.github/workflows/prek.yml`. Run `prek run --all-files` before pushing, or
  `prek install` once to make it the git hook.

## Testing

- Test-first: write the tests from the spec scenarios, see them fail, then implement until they pass.
- Every public function is unit tested. A change that adds or modifies a function includes its tests.
- State machines are tested exhaustively: every (state, event) pair has a test, including pairs that must be ignored.
- Prefer fakes over mocks. Fakes of `:domain` interfaces live in `:domain`'s `testFixtures` and are shared.
- Line and branch coverage come from the JVM and Robolectric tests (`./gradlew coverageReports`). Instrumented tests on
  the emulator and checks on the phone do not count toward coverage, so they are for what cannot run on the JVM.
- Coverage exclusions are only for generated code, never to reach a number.

## Building

- Build and test only in the devcontainer, never with a toolchain on the host:
  `devcontainer exec --workspace-folder . ./gradlew <tasks>`.
- CI runs `./gradlew ktlintCheck detekt lint coverageReports :app:assembleDebug :app:assembleDebugAndroidTest` in the
  same image's toolchain; run that before pushing.
- Instrumented tests run on the API 37 emulator in the devcontainer (`/dev/kvm` is passed through).

## Security

- HTTPS only. Never add a fallback to plain HTTP, and never log the app password or the Authorization header.
