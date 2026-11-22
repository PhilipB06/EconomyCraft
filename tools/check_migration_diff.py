import difflib
import json
import os
import re
import subprocess
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from javatokens import OPEN, matching, split_top, text_of, tokenize

BASE = sys.argv[1]
FILES = sys.argv[2:]
EN_US = "common/src/main/resources/assets/economycraft/translations/en_us.json"

english = json.load(open(EN_US, encoding="utf-8"))
PLACEHOLDER = re.compile(r'%(?:(\d+)\$)?s|%%')


def sym(text):
    return ("sym", text, 0)


def ident(text):
    return ("id", text, 0)


def is_sym(token, text):
    return token[0] == "sym" and token[1] == text


def is_id(token, text):
    return token[0] == "id" and token[1] == text


def receiver_start(tokens, dot):
    j = dot - 1
    while j >= 0:
        if is_sym(tokens[j], ")"):
            depth = 0
            while j >= 0:
                if is_sym(tokens[j], ")"):
                    depth += 1
                elif is_sym(tokens[j], "("):
                    depth -= 1
                    if depth == 0:
                        break
                j -= 1
            j -= 1
        if j < 0 or tokens[j][0] != "id":
            return j + 1
        if j >= 1 and is_sym(tokens[j - 1], "."):
            j -= 2
            continue
        return j
    return 0


def template_tokens(template, args, line):
    parts = []
    last = 0
    sequential = 0
    for match in PLACEHOLDER.finditer(template):
        literal = template[last:match.start()]
        last = match.end()
        if match.group(0) == "%%":
            parts.append(("lit", literal + "%"))
            continue
        if literal:
            parts.append(("lit", literal))
        if match.group(1):
            index = int(match.group(1)) - 1
        else:
            index = sequential
            sequential += 1
        if index >= len(args):
            return None
        parts.append(("arg", index))
    if template[last:]:
        parts.append(("lit", template[last:]))

    merged = []
    for kind, value in parts:
        if kind == "lit" and merged and merged[-1][0] == "lit":
            merged[-1] = ("lit", merged[-1][1] + value)
        else:
            merged.append((kind, value))

    out = []
    for kind, value in merged:
        if out:
            out.append(("sym", "+", line))
        if kind == "lit":
            out.append(("str", value, line))
        else:
            out.extend(args[value])
    return out or [("str", "", line)]


def strip_literal_wrappers(tokens):
    out = []
    i = 0
    while i < len(tokens):
        if (i + 3 < len(tokens) and is_id(tokens[i], "Component") and is_sym(tokens[i + 1], ".")
                and is_id(tokens[i + 2], "literal") and is_sym(tokens[i + 3], "(")):
            end = matching(tokens, i + 3)
            if end > 0:
                out.extend(strip_literal_wrappers(tokens[i + 4:end]))
                i = end + 1
                continue
        out.append(tokens[i])
        i += 1
    return out


def drop_imports(tokens):
    out = []
    i = 0
    while i < len(tokens):
        if is_id(tokens[i], "import"):
            while i < len(tokens) and not is_sym(tokens[i], ";"):
                i += 1
            i += 1
            continue
        out.append(tokens[i])
        i += 1
    return out


def substitute_keys(tokens):
    out = []
    i = 0
    while i < len(tokens):
        token = tokens[i]
        if ((is_id(token, "tr") or is_id(token, "string")) and i >= 1 and is_sym(tokens[i - 1], ".")
                and i + 2 < len(tokens) and is_sym(tokens[i + 1], "(") and tokens[i + 2][0] == "str"):
            end = matching(tokens, i + 1)
            key = tokens[i + 2][1]
            template = english.get(key)
            if end > 0 and template is not None:
                arguments = split_top(tokens[i + 2:end], {","})[1:]
                arguments = [substitute_keys(argument) for argument in arguments]
                replacement = template_tokens(template, arguments, token[2])
                if replacement is not None:
                    start = receiver_start(out, len(out) - 1)
                    del out[start:]
                    out.extend(replacement)
                    i = end + 1
                    continue
        if (is_id(token, "itemName") and i >= 2 and is_sym(tokens[i - 1], ".") and is_id(tokens[i - 2], "Translations")
                and i + 1 < len(tokens) and is_sym(tokens[i + 1], "(")):
            end = matching(tokens, i + 1)
            if end > 0:
                del out[-2:]
                out.extend(substitute_keys(tokens[i + 2:end]))
                line = token[2]
                out.extend([("sym", ".", line), ("id", "getHoverName", line), ("sym", "(", line), ("sym", ")", line),
                            ("sym", ".", line), ("id", "getString", line), ("sym", "(", line), ("sym", ")", line)])
                i = end + 1
                continue
        out.append(token)
        i += 1
    return out


def drop_translator_arguments(tokens):
    out = []
    i = 0
    while i < len(tokens):
        if (is_sym(tokens[i], "(") and i + 2 < len(tokens) and is_id(tokens[i + 1], "t")
                and (is_sym(tokens[i + 2], ",") or is_sym(tokens[i + 2], ")"))):
            out.append(tokens[i])
            i += 3 if is_sym(tokens[i + 2], ",") else 2
            continue
        out.append(tokens[i])
        i += 1
    return out


def normalize_old(source):
    return strip_literal_wrappers(drop_imports(tokenize(source)))


def normalize_new(source):
    return strip_literal_wrappers(drop_translator_arguments(substitute_keys(drop_imports(tokenize(source)))))


def render(tokens):
    return " ".join(text_of(token) for token in tokens)


remaining = 0
retyped = 0
for path in FILES:
    old_source = subprocess.run(["git", "show", BASE + ":" + path], check=True, capture_output=True).stdout.decode("utf-8")
    old = normalize_old(old_source)
    new = normalize_new(open(path, encoding="utf-8").read())
    matcher = difflib.SequenceMatcher(None, [text_of(t) for t in old], [text_of(t) for t in new], autojunk=False)
    print("== " + path)
    for tag, a0, a1, b0, b1 in matcher.get_opcodes():
        if tag == "equal":
            continue
        if [text_of(t) for t in old[a0:a1]] == ["String"] and [text_of(t) for t in new[b0:b1]] == ["Component"]:
            retyped += 1
            continue
        remaining += 1
        line = new[b0][2] if b0 < len(new) else (new[-1][2] if new else 0)
        print("@@ line %d" % line)
        if a1 > a0:
            print("  - " + render(old[a0:a1]))
        if b1 > b0:
            print("  + " + render(new[b0:b1]))

print("%d differing hunk(s) left after substituting keys, plus %d String -> Component type change(s)" % (remaining, retyped))
