# Syncing PeanutStation with upstream

Record the current local commit with `git rev-parse HEAD` before integrating upstream. Keep the upstream
control flow, fix the local adapters and check the resulting tree against that commit. The comparison
includes staged, unstaged and new untracked Android sources. The default base is `HEAD`, which only shows
local changes after the latest commit.

```sh
python3 scripts/station_check.py --base <pre-sync-commit>
PYTHONPATH=tests python3 -m unittest test_station_check test_dialog_strings test_settings_search test_themes test_ui_sounds
```

Gradle's `check` includes `stationCheck`. It checks the current tree without Git history by default.
Pass `-PstationBase=<pre-sync-commit>` for the diff, or use `--no-diff` for a source-only Python check.

An error exits nonzero. Check missing or duplicate strings, format arguments, the legacy array and
the entry points in [station_features.json](../../scripts/station_features.json). When an upstream
API moves, check its replacement and update the entry point and its test together. The list covers language,
console themes, menu feedback and exit, launcher and picture-in-picture, cloud saves, external displays,
output resolution, signed kit updates and the release identity. Keep signing keys and private assets local.

Review items include old labels and APIs that disappeared, English edits without Chinese changes,
literal UI text, fixed colors, controls and interaction handlers. Removed lines use the old line numbers.
Use `--strict` to fail on these items too. These line-based checks can miss composed text, multiline
calls or an unreachable control. Check each changed screen and follow its click and controller paths.

## Text

Use `AppLanguage.get` with a string resource and numbered format arguments for new display text.
Keep navigation keys, diagnostics and file names stable. Use `AppLanguage.literal` for user data.
The existing label and dialog wrappers translate exact upstream English labels through
`values/legacy_ui.xml`. Keep those entries unique and review the mapping when upstream edits a label.

The default catalog is English. Add a complete `values-<locale>/strings.xml` under `app/src/main/res`
to register a locale through [station.gradle](../../app/station.gradle). The checker also reads strings
in other XML files in that folder. Keep `zh-CN`, `en` and `system` stable for saved preferences.
Check system fallback, search, date formats and the separate advanced settings and title metadata sources.
The interface selection leaves the game's language and process locale alone.

## Themes

Register a console theme in `ui/StationTheme.java`. Keep the persisted key, Android style, icon, guide
preview, home layout, menu palette and audio profile together. The upstream theme picker and renderer
handle their existing themes. Route new UI through the existing themed controls and use `MenuFeel`
for game menu feedback. Check the guide, library, dialogs and in-game menu under NS white, NS black,
PS5 and an upstream theme. Switch between them and check the sound after returning from a game.

Build Debug and Release with the app's [build instructions](../../app/README.md). Follow the
[Android test procedure](android/TESTING.md) with an isolated test package and copied save.
Check the launcher role, picture-in-picture availability and exit to the app. Verify the release
package name and signing configuration before distribution.
