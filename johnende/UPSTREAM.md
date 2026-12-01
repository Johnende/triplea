# Keeping the fork up to date

The fork should always contain the latest upstream TripleA plus its own features. The more often
and the smaller the steps in which upstream is merged, the fewer conflicts there are.

| | |
|---|---|
| Upstream | <https://github.com/triplea-game/triplea>, remote `upstream` (fetch only, push disabled) |
| Fork | <https://github.com/Johnende/triplea>, remote `origin` |
| Last merged | `206fbcb4c` of 2026-11-24 |
| How often | ideally every one or two weeks |

## Merging upstream

```powershell
# 1. See what is new, what would conflict and which new texts arrive (changes nothing)
.\johnende\tools\update-from-upstream.ps1 -Preview

# 2. Merge: branch upstream-YYYY-MM-DD, merge, then translations, formatting, PMD, tests
.\johnende\tools\update-from-upstream.ps1

# 3. When everything passed
git switch main
git merge --ff-only upstream-YYYY-MM-DD
.\johnende\windows\build-package.ps1 -Install   # rebuild the game and play it briefly
git push origin main
```

The script never pushes and does not change `main`. At conflicts it stops and lists the files;
after resolving them: `git add <file>`, `git commit --no-edit` and
`.\johnende\tools\update-from-upstream.ps1 -ChecksOnly`.

Git remembers every resolved conflict (`rerere`, set up by the script). When the same conflict comes
up again, e.g. because the merge is redone, git applies the earlier resolution by itself.

## Resolving conflicts

1. **Translation:** upstream changed a line that the fork wrapped in `Texts.t(...)`. Take upstream's
   line and put `Texts.t(...)` back around the text. A new English text needs a row in
   `game-app/game-core/src/main/resources/i18n/texts/*.csv`; `johnende/tools/check_translations.py`
   reports it.
2. **Redesigned screens** (start menu, game start, battle window, see [README.md](README.md)): carry
   what upstream changed over into the fork's version. Mostly these are fixes or new options; the
   fork's design stays.
3. **Settings** (`ClientSetting`, `ClientSettingSwingUiBinding`): almost always keep both sides.

New English texts from upstream are not translated after the merge yet. The preview (`-Preview`)
lists the likely candidates; they get `Texts.t(...)` and a CSV row. Texts from maps and from the
game logic stay English as before.

## Rules for the fork's own changes

So that updates stay easy in the future:

1. **New feature = new file.** The logic goes into a class of its own; upstream files only get the
   call, ideally one line (example: `WindowBounds.remember(dialog, "production")`).
2. **Do not reformat, rename, move or "clean up" upstream code.** Every changed upstream line is a
   possible conflict.
3. **Own lines as one block**, not scattered between upstream lines (new settings together, new menu
   entries together).
4. **No dependencies in `gradle/libs.versions.toml`.** Upstream changes that file all the time
   (about 145 times a year, mostly automatic version bumps). The fork's libraries are in the fork
   block at the end of `game-app/game-headed/build.gradle.kts`.
5. **Keep the game compatible** (see [AGENTS.md](../AGENTS.md)): no changes to saved fields (saved
   games), to `@RemoteActionCode` interfaces (network) or to reading map XML.
6. **English for everything technical:** code, identifiers, parameters, comments, script and file
   names, commit messages and these docs. German only where players read it: the translations in the
   CSV tables, `johnende/windows/LIESMICH.txt`, the launcher's error messages, and the names of files
   and folders players create themselves (`sprachen`, `hintergrund.jpg`).
7. **Texts** always in English in the code with `Texts.t("...")` and a row in the CSV tables.
8. **What also helps upstream** (fixes, small comfort improvements) is better sent upstream as a pull
   request. Once accepted, the change drops out of the fork at the next update and can never conflict
   again.

## Where conflicts are most likely

As of 2026-12-01 the fork changes 181 upstream files (about 9,700 lines) and has 48 files of its
own. Overview: `git diff --stat upstream/main...main`.

Conflicts are most likely where upstream works often and the fork changed something too (upstream
changes in the last 12 months):

| File | Upstream/year | Fork lines |
|---|---:|---:|
| `game-headed/.../ui/TripleAFrame.java` | 20 | 223 |
| `game-core/.../map/download/DownloadMapsWindow.java` | 20 | 53 |
| `game-core/.../settings/ClientSetting.java` | 12 | 11 |
| `game-headed/.../ui/menubar/TripleAMenuBar.java` | 11 | 3 |
| `game-core/.../settings/ClientSettingSwingUiBinding.java` | 11 | 30 |
| `game-headed/build.gradle.kts` | 9 | 7 |
| `game-core/.../ui/BottomBar.java` | 8 | 16 |

The big redesigns (`GameSelectorPanel`, `BattleDisplay`, `MainPanel`, `MenuPanel`) are rarely
changed upstream, but a conflict there costs the most work.
