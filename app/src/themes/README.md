# 主页音频 / Home audio

NS 黑白主题共用音效开关。仓库提供合成音效，可在 `ns/local/res/raw` 放入下表同名 WAV 覆盖。
PS5 主题的音效和音乐单独控制。在 `ps5/res/raw` 放入 `station_menu.mp3`（移动）、
`station_home_menu_load.mp3`（进入主页）和 `station_background.mp3`（循环音乐）。
缺少哪一项，该项就静音。两个本地音频目录均由 Git 忽略，但构建时会打包进 APK。请仅使用有权使用的文件，分发前单独核对授权。

NS Basic White and Basic Black share the `ns_audio` effects setting.
The synthesized defaults in `ns/res` work offline. A Peanuts build uses
matching WAV files from `ns/local/res/raw` when present. This directory is
ignored by Git. Those files are included in the resulting APK, so keep that
build private. Check the rights to audio separately before distribution.

| HOME action | Local file | Source |
| --- | --- | --- |
| Move along the shelf | ns_move.wav | [SeGameIconFocus.wav][menu] |
| Move between controls | ns_focus.wav | [SeBtnFocus.wav][menu] |
| Confirm | ns_ok.wav | [SeBtnDecide.wav][menu] |
| Return | ns_back.wav | [SeFooterDecideBack.wav][menu] |
| Game activity accepted | ns_start.wav | [launch.wav][launch] |

PS5 keeps its original `console_audio` effects and music settings.
In `ps5/res/raw`, station_menu is movement, station_home_menu_load is
the entry cue and station_background is the music loop. These optional
MP3 files are ignored by Git. Each missing track stays silent. Any files
supplied locally are packaged in the APK. [Source][ps5].

[menu]: https://github.com/TOM-BadEN/Nintendo-Switch-Sounds-Effect/tree/70614a3e0b912068476ed54d9836d08e8d6878b0/WAV
[launch]: https://github.com/Mipaichik/Nintendo-Switch-UI-Steam-Deck-Sound-Pack-/blob/a36f5f44b74d37be16808806cdd48d10e5cd7000/Nintendo%20Switch%20UI%20Sounds/launch.wav
[ps5]: https://github.com/baunov/ps5-ui/tree/main/public/sounds
