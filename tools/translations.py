import json
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DIR = os.path.join(ROOT, "common", "src", "main", "resources", "assets", "economycraft", "translations")
PLURAL_FORMS = ("zero", "one", "two", "few", "many", "other")
PLACEHOLDER = re.compile(r"%(?:(\d+)\$)?s|%%")
LINE = re.compile(r"^(\d+)(?:\.(one|few|many|other))?\t(.*)$")


def plural_forms(language):
    base = language.split("_")[0]
    if base in ("zh", "lzh", "ja", "ko", "vi", "th", "id", "ms", "lo"):
        return ["other"]
    if base in ("ru", "uk", "be", "rpr", "pl", "szl"):
        return ["one", "few", "many"]
    if base in ("cs", "sk"):
        return ["one", "few", "other"]
    return ["one", "other"]


def load(language):
    path = os.path.join(DIR, language + ".json")
    if not os.path.exists(path):
        return {}
    return json.load(open(path, encoding="utf-8"))


def placeholders(template):
    found = set()
    sequential = 0
    for match in PLACEHOLDER.finditer(template):
        if match.group(0) == "%%":
            continue
        if match.group(1):
            found.add(int(match.group(1)))
        else:
            sequential += 1
            found.add(sequential)
    return found


def groups():
    english = load("en_us")
    out = []
    seen = set()
    for key, template in english.items():
        head, _, tail = key.rpartition(".")
        if tail in PLURAL_FORMS:
            if head in seen:
                continue
            seen.add(head)
            one = english.get(head + ".one", english.get(head + ".other"))
            other = english.get(head + ".other", one)
            out.append((head, True, one, other))
        else:
            out.append((key, False, template, template))
    return out


def keys_for(language):
    out = []
    for gid, (key, plural, one, other) in enumerate(groups()):
        if not plural:
            out.append((gid, None, key, one))
            continue
        for form in plural_forms(language):
            out.append((gid, form, key + "." + form, one if form == "one" else other))
    return out


def listing():
    for gid, (key, plural, one, other) in enumerate(groups()):
        if plural:
            print("%d\tP\t%s\t|\t%s" % (gid, one, other))
        else:
            print("%d\t\t%s" % (gid, one))


def missing(language):
    existing = load(language)
    for gid, form, key, english in keys_for(language):
        if key not in existing:
            print("%s\t%s" % ("%d.%s" % (gid, form) if form else gid, english))


def build(language, values_path):
    existing = load(language)
    cjk = language.split("_")[0] in ("zh", "ja")
    wanted = {(gid, form): (key, english) for gid, form, key, english in keys_for(language)}
    given = {}
    errors = []
    for number, line in enumerate(open(values_path, encoding="utf-8"), 1):
        line = line.rstrip("\n")
        if not line.strip():
            continue
        match = LINE.match(line)
        if not match:
            errors.append("line %d: not 'id<TAB>text' or 'id.form<TAB>text': %r" % (number, line[:60]))
            continue
        ident = (int(match.group(1)), match.group(2))
        if ident not in wanted:
            errors.append("line %d: %s is not a key this language needs" % (number, line.split("\t")[0]))
            continue
        if ident in given:
            errors.append("line %d: %s given twice" % (number, line.split("\t")[0]))
        value = match.group(3)
        english = wanted[ident][1]
        if not cjk and english.endswith(" ") and not value.endswith(" "):
            value += " "
        given[ident] = value

    for ident, (key, english) in wanted.items():
        if ident not in given:
            if key not in existing:
                errors.append("missing %s (%s): %s" % ("%d.%s" % ident if ident[1] else ident[0], key, english))
            continue
        value = given[ident]
        if not value.strip() and english.strip():
            errors.append("%s: empty translation" % key)
        if placeholders(value) != placeholders(english):
            errors.append("%s: placeholders %s, English has %s: %r" % (key, sorted(placeholders(value)),
                                                                       sorted(placeholders(english)), value))
        if re.search(r"%(?!(\d+\$)?s|%)", value):
            errors.append("%s: stray %% in %r" % (key, value))
        if not cjk and (english.startswith(" ") != value.startswith(" ") or english.endswith(" ") != value.endswith(" ")):
            errors.append("%s: leading/trailing space differs from English: %r" % (key, value))
    if errors:
        raise SystemExit("\n".join(errors))

    merged = {}
    for gid, form, key, english in keys_for(language):
        if (gid, form) in given:
            merged[key] = given[(gid, form)]
        elif key in existing:
            merged[key] = existing[key]
    with open(os.path.join(DIR, language + ".json"), "w", encoding="utf-8", newline="\n") as out:
        json.dump(merged, out, ensure_ascii=False, indent=2)
        out.write("\n")
    print("%s: wrote %d key(s), %d from this input" % (language, len(merged), len(given)))


if __name__ == "__main__":
    command = sys.argv[1] if len(sys.argv) > 1 else ""
    if command == "list":
        listing()
    elif command == "missing":
        missing(sys.argv[2])
    elif command == "build":
        build(sys.argv[2], sys.argv[3])
    else:
        raise SystemExit("usage: translations.py list | missing <language> | build <language> <values.txt>")
