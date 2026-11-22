import re

ESCAPE = re.compile(r'\\(u[0-9a-fA-F]{4}|.)')
SIMPLE = {"n": "\n", "t": "\t", "r": "\r", "b": "\b", "f": "\f", "0": "\0", "s": " "}
OPERATORS = ["->", "::", "++", "--", "+=", "-=", "*=", "/=", "==", "!=", "<=", ">=", "&&", "||", "..."]
OPEN = {"(": ")", "[": "]", "{": "}"}
SEPARATORS = {",", ";", "?", ":", "=", "->", "return", "&&", "||", "==", "!=", "+=", "<", ">", "<=", ">=",
              "-", "*", "/", "!", "throw", "new", "case", "yield"}


def unescape(raw):
    def replace(match):
        token = match.group(1)
        if token[0] == "u" and len(token) == 5:
            return chr(int(token[1:], 16))
        return SIMPLE.get(token, token)
    return ESCAPE.sub(replace, raw)


def java_literal(text):
    out = text.replace("\\", "\\\\").replace('"', '\\"').replace("\n", "\\n").replace("\t", "\\t")
    return '"' + out + '"'


def tokenize(source):
    tokens = []
    i = 0
    n = len(source)
    line = 1
    while i < n:
        c = source[i]
        if c == "\n":
            line += 1
            i += 1
        elif c.isspace():
            i += 1
        elif source.startswith("//", i):
            j = source.find("\n", i)
            i = n if j < 0 else j
        elif source.startswith("/*", i):
            j = source.find("*/", i + 2)
            j = n if j < 0 else j + 2
            line += source.count("\n", i, j)
            i = j
        elif c == '"':
            j = i + 1
            while j < n and source[j] != '"':
                j += 2 if source[j] == "\\" else 1
            tokens.append(("str", unescape(source[i + 1:j]), line, i, j + 1))
            i = j + 1
        elif c == "'":
            j = i + 1
            while j < n and source[j] != "'":
                j += 2 if source[j] == "\\" else 1
            tokens.append(("chr", source[i:j + 1], line, i, j + 1))
            i = j + 1
        elif c.isalpha() or c == "_" or c == "$" or c == "@":
            j = i + 1
            while j < n and (source[j].isalnum() or source[j] in "_$"):
                j += 1
            tokens.append(("id", source[i:j], line, i, j))
            i = j
        elif c.isdigit():
            j = i + 1
            while j < n and (source[j].isalnum() or source[j] in "._"):
                j += 1
            tokens.append(("num", source[i:j], line, i, j))
            i = j
        else:
            for op in OPERATORS:
                if source.startswith(op, i):
                    tokens.append(("sym", op, line, i, i + len(op)))
                    i += len(op)
                    break
            else:
                tokens.append(("sym", c, line, i, i + 1))
                i += 1
    return tokens


def text_of(token):
    return java_literal(token[1]) if token[0] == "str" else token[1]


def matching(tokens, index):
    close = OPEN[tokens[index][1]]
    depth = 0
    for j in range(index, len(tokens)):
        kind, text = tokens[j][0], tokens[j][1]
        if kind != "sym":
            continue
        if text in OPEN:
            depth += 1
        elif text in (")", "]", "}"):
            depth -= 1
            if depth == 0:
                return j if text == close else -1
    return -1


def split_top(tokens, separators):
    parts = [[]]
    depth = 0
    for token in tokens:
        kind, text = token[0], token[1]
        if kind == "sym" and text in OPEN:
            depth += 1
        elif kind == "sym" and text in (")", "]", "}"):
            depth -= 1
        if depth == 0 and (kind in ("sym", "id")) and text in separators:
            parts.append([])
            continue
        parts[-1].append(token)
    return parts


def concatenations(tokens):
    found = []

    def scan(level):
        for segment in split_top(level, SEPARATORS):
            operands = [operand for operand in split_top(segment, {"+"})]
            if len(operands) > 1 and all(operands) and any(len(o) == 1 and o[0][0] == "str" for o in operands):
                found.append(operands)
        i = 0
        while i < len(level):
            token = level[i]
            if token[0] == "sym" and token[1] in OPEN:
                end = matching(level, i)
                if end < 0:
                    return
                scan(level[i + 1:end])
                i = end + 1
            else:
                i += 1

    scan(tokens)
    return found


def pattern_of(operands):
    out = []
    index = 0
    for operand in operands:
        if len(operand) == 1 and operand[0][0] == "str":
            out.append(operand[0][1].replace("%", "%%"))
        else:
            index += 1
            out.append("%" + str(index) + "$s")
    return "".join(out)
