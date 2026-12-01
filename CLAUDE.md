@AGENTS.md

Nested `AGENTS.md` files exist throughout the source tree (under `lib/`,
`game-app/`, `http-clients/`, `gradle/`, `docs/`, etc.). When working in or
beneath a directory that contains an `AGENTS.md`, read that file as well.
Guidance from a nested `AGENTS.md` applies to its directory and descendants,
and takes precedence over higher-level `AGENTS.md` files on conflict.

This is a fork (Johnende/triplea) that must stay easy to update from upstream: before changing
code, read `johnende/UPSTREAM.md` (rules: new features in new files, one-line hooks in upstream
files, no dependencies in `gradle/libs.versions.toml`, UI texts via `Texts.t`). Everything
technical is English: code, identifiers, parameters, comments, file names, commit messages, docs.
German only where players read it (CSV translations, `johnende/windows/LIESMICH.txt`).
