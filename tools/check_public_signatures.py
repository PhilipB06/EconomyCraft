import re
import subprocess
import sys

BASE = sys.argv[1]
SIGNATURE = re.compile(r'^\s*public\s+(?:static\s+|final\s+|abstract\s+|synchronized\s+|default\s+)*'
                       r'(?:<[^>]+>\s+)?[\w.<>\[\],? ]+?\s+(\w+)\s*\(([^)]*)\)')


def signatures(source):
    found = set()
    for line in source.replace("\r\n", "\n").split("\n"):
        match = SIGNATURE.match(line)
        if not match:
            continue
        params = []
        for param in filter(None, (p.strip() for p in re.sub(r'<[^<>]*(?:<[^<>]*>[^<>]*)*>', '', match.group(2)).split(","))):
            parts = [token for token in param.split() if not token.startswith("@") and token != "final"]
            params.append(parts[0] if parts else param)
        found.add(match.group(1) + "(" + ", ".join(params) + ")")
    return found


changed = subprocess.run(["git", "diff", "--name-only", BASE, "--", "api/src/main", "common/src", "fabric/src", "neoforge/src"],
                         check=True, capture_output=True).stdout.decode("utf-8").split()
removed_total = 0
for path in changed:
    if not path.endswith(".java"):
        continue
    old = subprocess.run(["git", "show", BASE + ":" + path], capture_output=True)
    if old.returncode != 0:
        continue
    before = signatures(old.stdout.decode("utf-8"))
    after = signatures(open(path, encoding="utf-8").read())
    removed = sorted(before - after)
    added = sorted(after - before)
    removed_total += len(removed)
    print("%s: %d public signatures before, %d kept, %d removed, %d added"
          % (path, len(before), len(before & after), len(removed), len(added)))
    for signature in removed:
        print("  REMOVED " + signature)

print("removed public signatures in total: %d" % removed_total)
