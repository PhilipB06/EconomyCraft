import json
import os
import subprocess
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from javatokens import tokenize

BASE = sys.argv[1] if len(sys.argv) > 1 else "8572bc5"
PATH = "common/src/main/java/com/reazip/economycraft/admin/AdminSettingsUi.java"
EN_US = "common/src/main/resources/assets/economycraft/translations/en_us.json"
KEYWORDS = {"separator": "space", "currency_symbol": "none", "currency_name": "none"}

english = json.load(open(EN_US, encoding="utf-8"))
tokens = tokenize(subprocess.run(["git", "show", BASE + ":" + PATH], check=True, capture_output=True).stdout.decode("utf-8"))

checked = 0
mismatches = 0


def check(key, expected, keyword=None):
    global checked, mismatches
    checked += 1
    actual = english.get(key)
    if actual is not None and keyword is not None:
        actual = actual.replace("%1$s", keyword)
    if actual != expected:
        mismatches += 1
        print("MISMATCH %s: %r != %r" % (key, actual, expected))


i = 0
while i < len(tokens) - 2:
    name, open_paren = tokens[i], tokens[i + 1]
    if name[0] == "id" and name[1].isupper() and open_paren[1] == "(":
        j = i + 2
        args = []
        while j < len(tokens) and tokens[j][1] != ")":
            if tokens[j][0] == "str":
                args.append(tokens[j][1])
            j += 1
        first = tokens[i + 2][1] if i + 2 < len(tokens) else ""
        lower = name[1].lower()
        if first == "Category" and len(args) >= 2:
            check("economycraft.admin.settings.%s.name" % lower, args[0])
            check("economycraft.admin.settings.%s.desc" % lower, args[1])
            if len(args) > 2:
                check("economycraft.admin.settings.%s.extra" % lower, args[2], KEYWORDS.get(lower))
        elif len(args) == 2 and tokens[i + 2][0] == "str" and any(t[1] == "Items" for t in tokens[i:j]):
            check("economycraft.admin.settings.category.%s.name" % lower, args[0])
            check("economycraft.admin.settings.category.%s.desc" % lower, args[1])
        i = j
    i += 1

print("%d label(s) checked, %d mismatch(es)" % (checked, mismatches))
sys.exit(1 if mismatches else 0)
