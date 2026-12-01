"""Checks the translations: every Texts.t("...") text in the code (also SwingTexts.t in lib/) needs a
row in the CSV tables.

Usage (in the repository root):  python johnende/tools/check_translations.py [language]

Reports
- texts in the code without a translation into the language (default: de),
- placeholders {0}/%s that the translation lacks or adds,
- English texts listed twice with different translations,
- Texts.t(...) in static final fields (translated too early).
Also counts CSV rows whose English text does not appear literally in the code (for information:
unit names and the like are translated through variables).
Exit code 1 if something was found.
"""

import csv
import io
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[2]
I18N = ROOT / "game-app/game-core/src/main/resources/i18n"
LANG = sys.argv[1] if len(sys.argv) > 1 else "de"

CALL = re.compile(r'Texts\.t\(\s*')
STATIC_FIELD = re.compile(r'static\s+final\s+[^;=]*=\s*[^;]*Texts\.t\(', re.S)
PLACEHOLDER = re.compile(r'\{\d+\}|%[sd]')
POSITIONAL = re.compile(r'%(\d+)\$[sd]')


def placeholders_fit(en, tr):
    """Same placeholders; a translation may use %1$s instead of %s to reorder or repeat them."""
    if POSITIONAL.search(tr):
        count = len(re.findall(r'%[sd]', en))
        braces_ok = sorted(re.findall(r'\{\d+\}', en)) == sorted(re.findall(r'\{\d+\}', tr))
        plain_left = re.findall(r'%[sd]', POSITIONAL.sub('', tr))
        return braces_ok and not plain_left and all(
            1 <= int(i) <= count for i in POSITIONAL.findall(tr))
    return sorted(PLACEHOLDER.findall(en)) == sorted(PLACEHOLDER.findall(tr))


def java_string_at(text, pos):
    """Reads a Java string literal (or text block) starting at pos; returns (value, end) or None."""
    if text.startswith('"""', pos):
        end = text.index('"""', pos + 3)
        raw = text[pos + 3:end]
        raw = raw[raw.index("\n") + 1:] if "\n" in raw else raw
        lines = raw.split("\n")
        indent = min((len(l) - len(l.lstrip()) for l in lines if l.strip()), default=0)
        value = "\n".join(l[indent:] for l in lines)
        return unescape(value), end + 3
    if not text.startswith('"', pos):
        return None
    i = pos + 1
    out = []
    while text[i] != '"':
        if text[i] == "\\":
            out.append(text[i:i + 2])
            i += 2
        else:
            out.append(text[i])
            i += 1
    return unescape("".join(out)), i + 1


def unescape(s):
    return (s.replace("\\n", "\n").replace('\\"', '"').replace("\\t", "\t")
             .replace("\\'", "'").replace("\\\\", "\\"))


def string_constants(text):
    """static final String NAME = "literal" (also "a" + "b") in one file."""
    result = {}
    for m in re.finditer(r'static\s+final\s+String\s+([A-Z][A-Z0-9_]*)\s*=\s*', text):
        parsed = java_string_at(text, m.end())
        if parsed is None:
            continue
        value, end = parsed
        while True:
            cm = re.match(r'\s*\+\s*', text[end:end + 200])
            nxt = java_string_at(text, end + cm.end()) if cm else None
            if nxt is None:
                break
            value += nxt[0]
            end = nxt[1]
        if re.match(r'\s*;', text[end:end + 5]):
            result[m.group(1)] = value
    return result


def code_texts():
    found = {}
    static_problems = []
    # lib/: swing-lib translates with SwingTexts.t(...), which is matched as Texts.t( as well
    paths = [p for root in ("game-app", "lib") for p in (ROOT / root).rglob("*.java")]
    for path in paths:
        if "/test/" in path.as_posix() or "\\test\\" in str(path):
            continue
        text = path.read_text(encoding="utf-8")
        if "Texts.t(" not in text:
            continue
        for m in STATIC_FIELD.finditer(text):
            static_problems.append(f"{path.relative_to(ROOT)}: {m.group(0)[:90]!r}")
        constants = string_constants(text)
        for m in CALL.finditer(text):
            parsed = java_string_at(text, m.end())
            if parsed is None:
                # Texts.t(CONSTANT): a String constant of the same file with a literal value
                name = re.match(r'([A-Z][A-Z0-9_]*)\s*[,)]', text[m.end():m.end() + 80])
                if name and name.group(1) in constants:
                    found.setdefault(constants[name.group(1)], set()).add(
                        str(path.relative_to(ROOT)))
                continue  # computed text
            value, end = parsed
            # "a" + "b" concatenated literals
            while True:
                rest = text[end:end + 200]
                cm = re.match(r'\s*\+\s*', rest)
                if not cm:
                    break
                nxt = java_string_at(text, end + cm.end())
                if nxt is None:
                    break
                value += nxt[0]
                end = nxt[1]
            if re.match(r"\s*\+", text[end:end + 20]):
                continue  # literal + variable: key is built at runtime
            found.setdefault(value, set()).add(str(path.relative_to(ROOT)))
    return found, static_problems


def csv_rows():
    files = [l.strip() for l in (I18N / "index.txt").read_text(encoding="utf-8-sig").splitlines()
             if l.strip() and not l.startswith("#")]
    rows = {}
    problems = []
    for name in files:
        content = (I18N / name).read_text(encoding="utf-8-sig")
        reader = csv.reader(io.StringIO(content), delimiter=";")
        header = next(reader)
        if LANG not in header:
            continue
        col = header.index(LANG)
        for row in reader:
            if not row or not row[0] or row[0].startswith("# "):
                continue
            en = row[0]
            tr = row[col] if col < len(row) else ""
            if en in rows and rows[en][0] != tr and tr:
                problems.append(f"listed twice, translated differently: {en!r} ({rows[en][1]} / {name})")
            if tr or en not in rows:
                rows[en] = (tr, name)
    return rows, problems


def main():
    code, static_problems = code_texts()
    rows, problems = csv_rows()
    missing = sorted(t for t in code if not rows.get(t, ("",))[0])
    unused = sorted(t for t in rows if t not in code)
    placeholder = []
    for en, (tr, name) in rows.items():
        if tr and not placeholders_fit(en, tr):
            placeholder.append(f"{name}: {en!r} -> {tr!r}")

    print(f"Texts in the code: {len(code)}, rows with '{LANG}': {sum(1 for v in rows.values() if v[0])}")
    sections = [
        ("Not translated", [f"{t!r}  ({', '.join(sorted(code[t]))[:120]})" for t in missing]),
        ("Placeholders do not match", placeholder),
        ("Listed twice", problems),
        ("Texts.t in static final", static_problems),
    ]
    bad = False
    for title, items in sections:
        if items:
            bad = True
            print(f"\n== {title} ({len(items)})")
            for item in items:
                print("  " + item)
    # unused rows are only informative (unit names etc. are translated via variables)
    print(f"\n(Info) CSV rows whose English text is not literally in the code: {len(unused)}")
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main())
