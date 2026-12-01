# TripleA – Fork von Johnende

Dieser Fork ist das normale [TripleA](https://github.com/triplea-game/triplea) mit ein paar
eigenen Funktionen obendrauf. Alles andere kommt unverändert vom Original und wird von dort
übernommen.

## Eigene Funktionen

| Funktion | Was sie tut | Wo im Code |
|---|---|---|
| **Echte Würfel per Kamera** | Im Spielstart den Haken „Echte Würfel per Kamera“ setzen. Bei jedem Wurf zeigt ein Fenster das Kamerabild (Webcam oder Handy als Webcam), die Würfel werden erkannt und übernommen. | `game-core/.../engine/random/CameraDiceRandomSource.java`, `DiceCamera.java`; `game-headed/.../org/triplea/game/client/dice/` |
| **Würfeln wie am Brett** | Pro Angriffs- bzw. Verteidigungswert ein eigener Wurf, stärkste Gruppe zuerst (erst Panzer mit 3, dann alles mit 2, dann Soldaten mit 1). Das Würfelfenster zeigt, für wen gerade gewürfelt wird und bei welchen Augen getroffen wird. | `game-core/.../delegate/dice/calculator/RolledDice.java` |
| **Design „TripleA Dark“** | Dunkles Standard-Design mit warmem Akzent und der Schrift Inter. Die alten FlatLaf-Designs bleiben wählbar. | `game-headed/.../ui/swing/laf/TripleaDarkLaf.java` + `.properties` |
| **Sprachen** | Sprache unter Einstellungen → „Sprache / Language“ (gilt nach Neustart). Übersetzungen sind CSV-Tabellen, beliebig erweiterbar, siehe unten. Eingebaut: Englisch, Deutsch. | `game-core/.../org/triplea/i18n/Texts.java`, `game-core/src/main/resources/i18n/` |
| **Startmenü wie im Spiel** | Linksbündiges Menü mit Logo, Einträge gleich breit, Hover mit rotem Balken; „Zurück“ und „Beenden“ stehen in der Liste. Hintergrund ist ein abgedunkeltes Foto vom Omaha Beach, Juni 1944 (U.S. Navy, NARA 80-G-45714, gemeinfrei, über Wikimedia Commons). Eigenes Bild: `hintergrund.jpg` oder `hintergrund.png` in `%USERPROFILE%\triplea\` ablegen. Größen richten sich nach der Fensterhöhe. | `game-headed/.../startup/ui/MenuPanel.java`, `MenuBackground.java`, `LaunchScreenStyle.java` |
| **Spielstart-Bildschirm** | Zwei Karten über dem gedimmten Foto: links die gewählte Karte mit Vorschaubild, Spielname, Runde und den Einträgen Spiel wählen / Spielstand / Karten / Spieloptionen; rechts die Spieler mit Nationsflagge, Typ-Auswahl und farbigem Bündnis-Chip. Unten Zurück links, Beenden und der rote Spielen-Knopf rechts. Bei wenig Platz wird erst die linke Karte schmaler und ihr Vorschaubild kleiner (Laptop-Fenster bleiben ohne Scrollen nebeneinander), erst in sehr schmalen Fenstern stehen die Karten untereinander; Farben folgen dem gewählten Design (hell/dunkel). Gilt auch für Netzwerk- und PBEM/PBF-Bildschirme. | `game-headed/.../panels/main/MainPanel.java` (CardsLayout), `game-core/.../selector/GameSelectorPanel.java`, `SetupPanel.java`, `PlayerSelectorRow.java`, `LaunchScreenStyle.java` |
| **Schlachtfenster** | Karten statt grauer Rahmen: oben je Seite Flagge, Name und Einheiten auf der Würfelskala (Würfelaugen statt Zahlen) mit Farbbalken (Angreifer rot, Verteidiger blau), dazwischen das Gebiet; links der Ablauf als Zeitleiste (erledigt Haken, aktuell fett mit Punkt); Würfel gezeichnet in den Farben des Themes und scharf bei jeder Bildschirmskalierung, Treffer als roter Würfel (bringt eine Karte eigene Würfelbilder mit, liegen sie auf hellen Kacheln, Treffer mit rotem Ring); unten die Verluste je Seite und ein Akzent-Knopf für die nächste Aktion. Farben, Abstände und Schriftgrößen stellt das Theme ein (`TripleA.Battle.*` in `TripleaDarkLaf.properties`), andere Designs bekommen passende Standardwerte. Vorschau ohne Spiel: `johnende/tools/SchlachtFoto.java`. | `game-core/.../ui/BattleDisplay.java`, `BattleStyle.java`, `BattleStepsPanel.java`, `DicePanel.java` |
| **Vollbild** | Randlos über den ganzen Bildschirm, F11 oder Ansicht → Vollbild schaltet um, wird gemerkt. | `game-headed/.../framework/ui/FullScreen.java` |
| **Windows-Paket** | Portabler Ordner mit `TripleA.exe`, mitgelieferter Java-Laufzeit und Assets, ohne Installation. | `johnende/windows/` |

## Sprachen und Übersetzungen

Eine Übersetzung ist eine CSV-Tabelle (UTF-8, Trenner `;`, Excel/LibreOffice geht):

```
en;de;fr
Play;Spielen;Jouer
Move {0} units;{0} Einheiten bewegen;Déplacer {0} unités
```

- Spalte 1 `en` ist der englische Text genau so, wie er im Code steht (er ist der Schlüssel).
- Jede weitere Spalte ist eine Sprache, die Überschrift ist der Sprachcode (`de`, `fr`, `es` …).
  **Neue Spalte = neue Sprache**, sie erscheint automatisch in der Sprachauswahl.
- `{0}`, `{1}` sind Platzhalter, `%s` bleibt wie im Englischen (oder `%1$s`, wenn die Reihenfolge
  in der Übersetzung anders ist).
- Eingebaute Tabellen: `game-app/game-core/src/main/resources/i18n/texte/*.csv`, eingetragen in
  `i18n/index.txt`.
- Eigene Tabellen ohne Neubauen: `*.csv` in `%USERPROFILE%\triplea\sprachen\` ablegen. Sie
  ergänzen oder überschreiben die eingebauten Texte.
- Was noch fehlt, schreibt das Spiel beim Spielen nach `sprachen\fehlend_<code>.csv` (zweite Spalte
  leer). Ausfüllen, umbenennen (z. B. `meine.csv`), neu starten.

Im Code: `Texts.t("English text", args…)` für jeden sichtbaren Text. Kennungen (Spielertypen,
Schritt-Namen, alles was gespeichert oder verglichen wird) bleiben englisch und werden nur bei der
Anzeige übersetzt, z. B. mit `TranslatingListCellRenderer`.

Texte, die die Spiellogik selbst baut („Russians retreat?“, Einkommensübersicht, Schlachtschritte,
warum ein Zug nicht erlaubt ist, Einträge im Spielverlauf), bleiben in der Spiellogik englisch: Sie
gehen auch übers Netz und in den Spielstand. Übersetzt werden sie erst beim Anzeigen mit
`Texts.message(text)`. Das erkennt den fertigen Satz an seiner Vorlage (`{0} retreat?;{0}: Rückzug?`)
und nimmt Vorlagen nur aus Tabellen, deren Name mit `meldungen` beginnt (eingebaut:
`texte/meldungen.csv`; eigene Meldungstabellen ebenso benennen). Die übrigen Tabellen haben
Vorlagen der Oberfläche wie `{0} win`, die sonst auch Kartentexte treffen würden. HTML-Meldungen
werden Stück für Stück zwischen den Tags übersetzt. Ein Satz ohne passende Vorlage bleibt englisch.

**Karten werden nicht übersetzt.** Was eine Karte mitbringt (Namen von Nationen, Gebieten und
Einheiten, Schrittnamen, Benachrichtigungen der Karte, Spielnotizen), bleibt, wie die Karte es
liefert. Platzhalter in Vorlagen werden mit diesen Namen unverändert gefüllt. So funktioniert jede herunterladbare
Karte ohne Anpassung; übersetzt ist der Kern des Spiels.

Bewusst englisch bleibt außerdem, was an andere Spieler oder Server geht: Chat-Nachrichten,
Lobby-Kommentare, PBEM-Mails und Forenbeiträge (auch die Zugzusammenfassung), Würfelserver-Anfragen.

Prüfen: `python -I johnende\tools\uebersetzungen_pruefen.py` meldet Texte ohne deutsche Zeile,
falsche Platzhalter, doppelte Zeilen und `Texts.t` in `static final`-Feldern.

## Bauen

Voraussetzung: JDK 25 (z. B. die JBR aus PhpStorm oder Temurin 25), siehe auch
[AGENTS.md](../AGENTS.md).

```powershell
$env:JAVA_HOME = 'C:\Program Files\JetBrains\PhpStorm 2026.1.4\jbr'
.\gradlew.bat :game-headed:run
```

Das Repo nicht nach `%USERPROFILE%\triplea` klonen: Dort legt das Spiel Spielstände, Karten, Log
und den Ordner `sprachen` ab (außer es gibt `Dokumente\triplea`).

### Windows-Paket

```powershell
.\johnende\windows\paket-bauen.ps1               # baut build\windows\TripleA + TripleA-Windows.zip
.\johnende\windows\paket-bauen.ps1 -Installieren # und spielt es nach C:\TripleA ein
```

Das Skript sucht selbst, was es braucht, und zeigt am Anfang, was es gefunden hat:

- **JDK 25:** `JAVA_HOME`, die JBR einer JetBrains-IDE, `C:\Tools\jdk25` oder Eclipse Adoptium.
- **Java-Laufzeit fürs Paket:** `C:\TripleA\runtime`; gibt es die nicht, baut es sie einmal mit
  jlink aus dem JDK (`build\windows\runtime`).
- **MinGW-w64 für den Starter:** `gcc` im PATH, Strawberry Perl oder WinLibs
  (`winget install BrechtSanders.WinLibs.POSIX.UCRT`).

Mit `-JavaHome`, `-Runtime` und `-MingwBin` lässt sich jeder Pfad auch selbst angeben.
Spielstände und Karten liegen in `%USERPROFILE%\triplea` und werden nicht angefasst.

## Original-TripleA nachziehen

```powershell
git fetch upstream
git merge upstream/main
```

(`upstream` = `https://github.com/triplea-game/triplea.git`)
