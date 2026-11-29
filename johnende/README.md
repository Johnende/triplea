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
| **Windows-Paket** | Portabler Ordner mit `TripleA.exe`, mitgelieferter Java-Laufzeit und Assets, ohne Installation. | `johnende/windows/` |

## Bauen

Voraussetzung: JDK 25 (z. B. die JBR aus PhpStorm), siehe auch [AGENTS.md](../AGENTS.md).

```powershell
$env:JAVA_HOME = 'C:\Program Files\JetBrains\PhpStorm 2026.1.4\jbr'
.\gradlew.bat :game-headed:run
```

### Windows-Paket

```powershell
.\johnende\windows\paket-bauen.ps1               # baut build\windows\TripleA + TripleA-Windows.zip
.\johnende\windows\paket-bauen.ps1 -Installieren # und spielt es nach C:\TripleA ein
```

Das Skript braucht zusätzlich eine Java-Laufzeit für das Paket (Standard: `C:\TripleA\runtime`)
und MinGW-w64 für den Starter (Standard: `C:\Strawberry\c\bin`). Spielstände und Karten liegen
in `%USERPROFILE%\triplea` und werden nicht angefasst.

## Original-TripleA nachziehen

```powershell
git fetch upstream
git merge upstream/main
```

(`upstream` = `https://github.com/triplea-game/triplea.git`)
