# TripleA – fork by Johnende

This fork is the regular [TripleA](https://github.com/triplea-game/triplea) with a few features of
its own on top. Everything else comes unchanged from upstream and is merged from there (see
[UPSTREAM.md](UPSTREAM.md)).

## Fork features

| Feature | What it does | Where in the code |
|---|---|---|
| **Real dice via camera** | Tick "Real dice via camera" (German: „Echte Würfel per Kamera“) when starting a game. On every roll a window shows the camera picture (webcam or a phone as webcam); the dice are recognized and taken over. | `game-core/.../engine/random/CameraDiceRandomSource.java`, `DiceCamera.java`; `game-headed/.../org/triplea/game/client/dice/` |
| **Rolling like on the board** | One roll per attack or defense value, strongest group first (tanks at 3, then everything at 2, then infantry at 1). The dice window shows whom the roll is for and which pips hit. | `game-core/.../delegate/dice/calculator/RolledDice.java` |
| **"TripleA Dark" theme** | Dark default theme with a warm accent and the Inter font. The old FlatLaf themes can still be chosen. | `game-headed/.../ui/swing/laf/TripleaDarkLaf.java` + `.properties` |
| **Languages** | Language under Settings → "Sprache / Language" (takes effect after a restart). Translations are CSV tables that anyone can extend, see below. Built in: English, German. | `game-core/.../org/triplea/i18n/Texts.java`, `game-core/src/main/resources/i18n/` |
| **Start menu like a game** | Left-aligned menu with logo, entries of equal width, hover with a red bar; "Back" and "Exit" are part of the list. The background is a darkened photo of Omaha Beach, June 1944 (U.S. Navy, NARA 80-G-45714, public domain, via Wikimedia Commons). Own picture: put `hintergrund.jpg` or `hintergrund.png` into `%USERPROFILE%\triplea\`. Sizes follow the window height. | `game-headed/.../startup/ui/MenuPanel.java`, `MenuBackground.java`, `LaunchScreenStyle.java` |
| **Game start screen** | Two cards over the dimmed photo: on the left the chosen map with preview, game name, round and the entries choose game / saved game / maps / game options; on the right the players with nation flag, type choice and a colored alliance chip. At the bottom Back on the left, Exit and the red Play button on the right. With little room the left card gets narrower and its preview smaller first (laptop windows keep both side by side without scrolling); only very narrow windows stack the cards. Colors follow the chosen theme (light/dark). Also used by the network and PBEM/PBF screens. | `game-headed/.../panels/main/MainPanel.java` (CardsLayout), `game-core/.../selector/GameSelectorPanel.java`, `SetupPanel.java`, `PlayerSelectorRow.java`, `LaunchScreenStyle.java` |
| **Battle window** | Cards instead of grey frames: at the top per side the flag, name and units on the dice scale (pips instead of numbers) with a color bar (attacker red, defender blue), the territory in between; on the left the steps as a timeline (done: check mark, current: bold with a dot); dice drawn in the theme's colors and sharp at every display scaling, hits as red dice (a map's own dice images lie on light tiles, hits with a red ring); at the bottom the casualties per side and an accent button for the next action. Colors, spacing and font sizes come from the theme (`TripleA.Battle.*` in `TripleaDarkLaf.properties`); other themes get matching defaults. Preview without playing: `johnende/tools/BattleScreenshot.java`. | `game-core/.../ui/BattleDisplay.java`, `BattleStyle.java`, `BattleStepsPanel.java`, `DicePanel.java` |
| **Full screen** | Borderless over the whole screen; F11 or View → Full screen toggles it, and it is remembered. | `game-headed/.../framework/ui/FullScreen.java` |
| **Windows remember where they were** | Purchase, repair, battle window, battle calculator, select casualties, units to move and camera dice open where and as large as they were last time, also after a restart. Never smaller than their content; if the monitor is gone, they open as before. | `lib/swing-lib/.../WindowBounds.java` |
| **Windows package** | Portable folder with `TripleA.exe`, the bundled Java runtime and the assets, no installation. | `johnende/windows/` |

## Languages and translations

A translation is a CSV table (UTF-8, separator `;`, Excel/LibreOffice work):

```
en;de;fr
Play;Spielen;Jouer
Move {0} units;{0} Einheiten bewegen;Déplacer {0} unités
```

- Column 1 `en` is the English text exactly as it is in the code (it is the key).
- Every further column is a language; its header is the language code (`de`, `fr`, `es` …).
  **New column = new language**; it shows up in the language choice automatically.
- `{0}`, `{1}` are placeholders; `%s` stays as in English (or `%1$s` if the translation needs
  another order).
- Built-in tables: `game-app/game-core/src/main/resources/i18n/texts/*.csv`, listed in
  `i18n/index.txt`.
- Players' tables without rebuilding: put `*.csv` into `%USERPROFILE%\triplea\sprachen\`. They add
  to or override the built-in texts.
- What is still missing, the game writes while playing to `sprachen\fehlend_<code>.csv` (second
  column empty). Fill it in, rename it (e.g. `meine.csv`), restart.

In the code: `Texts.t("English text", args…)` for every visible text. Identifiers (player types,
step names, everything that is saved or compared) stay English and are only translated for display,
e.g. with `TranslatingListCellRenderer`.

Texts the game logic builds itself ("Russians retreat?", income summary, battle steps, why a move
is not allowed, history entries) stay English in the game logic: they also go over the network and
into the saved game. They are translated only when shown, with `Texts.message(text)`. It recognizes
the finished sentence by its template (`{0} retreat?;{0}: Rückzug?`) and takes templates only from
tables whose name starts with `messages` (built in: `texts/messages.csv`; players' tables named
`meldungen*.csv`, the earlier name, count as well). The other tables have user interface templates
such as `{0} win` that would also match texts of a map. HTML messages are translated piece by piece
between the tags. A sentence without a matching template stays English.

**Maps are not translated.** What a map brings (names of nations, territories and units, step
names, the map's notifications, game notes) stays as the map provides it. Placeholders in templates
are filled with these names unchanged. That way every downloadable map works without changes; what
is translated is the core of the game.

Also deliberately English is what goes to other players or servers: chat messages, lobby comments,
PBEM mails and forum posts (including the turn summary), dice server requests.

Check: `python -I johnende\tools\check_translations.py` reports texts without a German row, wrong
placeholders, duplicate rows and `Texts.t` in `static final` fields.

## Building

Requires JDK 25 (e.g. the JBR of a JetBrains IDE or Temurin 25), see also [AGENTS.md](../AGENTS.md).

```powershell
$env:JAVA_HOME = 'C:\Tools\jdk25'
.\gradlew.bat :game-headed:run
```

Do not clone the repository into `%USERPROFILE%\triplea`: the game keeps saved games, maps, the
log and the folder `sprachen` there (unless `Documents\triplea` exists).

### Windows package

```powershell
.\johnende\windows\build-package.ps1            # builds build\windows\TripleA + TripleA-Windows.zip
.\johnende\windows\build-package.ps1 -Install   # and installs it to C:\TripleA
```

The script finds what it needs and shows what it found at the start:

- **JDK 25:** `JAVA_HOME`, the JBR of a JetBrains IDE, `C:\Tools\jdk25` or Eclipse Adoptium.
- **Java runtime for the package:** `C:\TripleA\runtime`; if it does not exist, the script cuts one
  from the JDK with jlink once (`build\windows\runtime`).
- **MinGW-w64 for the launcher:** `gcc` on the PATH, Strawberry Perl or WinLibs
  (`winget install BrechtSanders.WinLibs.POSIX.UCRT`).

`-JavaHome`, `-Runtime`, `-MingwBin` and `-Target` set any path explicitly. Saved games and maps
live in `%USERPROFILE%\triplea` and are not touched. The players' readme in the package,
`johnende/windows/LIESMICH.txt`, is German on purpose.

## Merging upstream TripleA

```powershell
.\johnende\tools\update-from-upstream.ps1 -Preview   # what is new, what would conflict
.\johnende\tools\update-from-upstream.ps1            # merge and check
```

Workflow, resolving conflicts and the rules that keep upstream updates easy:
[UPSTREAM.md](UPSTREAM.md).
