import json
import os
import subprocess
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from javatokens import concatenations, pattern_of, tokenize

COMMIT = sys.argv[1] if len(sys.argv) > 1 else "8572bc5"
OUT = sys.argv[2] if len(sys.argv) > 2 else "common/src/test/resources/legacy/literals.json"
ROOTS = ("common/src/",)


def git(*args):
    return subprocess.run(["git", *args], check=True, capture_output=True).stdout.decode("utf-8")


full_commit = git("rev-parse", COMMIT).strip()
files = [f for f in git("ls-tree", "-r", "--name-only", COMMIT).splitlines()
         if f.endswith(".java") and f.startswith(ROOTS)]

literals = set()
patterns = set()
for path in files:
    tokens = tokenize(git("show", COMMIT + ":" + path))
    literals.update(token[1] for token in tokens if token[0] == "str")
    patterns.update(pattern_of(operands) for operands in concatenations(tokens))

with open(OUT, "w", encoding="utf-8", newline="\n") as out:
    json.dump({"commit": full_commit, "files": len(files),
               "literals": sorted(literals), "patterns": sorted(patterns)},
              out, ensure_ascii=False, indent=0)
    out.write("\n")

print(full_commit, len(files), "files", len(literals), "literals", len(patterns), "patterns")
