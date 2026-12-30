#!/usr/bin/env python3
"""Rewrites Java sources from the 26.1.2 API to the 26.4 one where that is certain, and lists what is left.

  python3 port_java.py <mod folder>              show what would change (default: nothing is written)
  python3 port_java.py <mod folder> --apply      write it
  python3 port_java.py <mod folder> --likely     also use matches marked "likely" (read the diff afterwards)
  python3 port_java.py <mod folder> --report port.md   the list of open work as a Markdown file

It rewrites: imports and names of moved classes, constants that went to another class or into a collection, renamed constants, renamed
methods whose receiver has a known type in the file, and the expressions in data/rules.json. It isn't a compiler: types are only known for
variables, fields and parameters declared in the same file. What it can't place, it doesn't touch. build/, .git/ and the like are skipped.
"""
import argparse
import json
import re
import sys
from collections import Counter, defaultdict
from pathlib import Path

from pitfall_links import anchor
from porting_data import DATA, Api, dot, ref_key, source_files

HIDE = re.compile(r'//[^\n]*|/\*.*?\*/|"""(?:\\.|[^\\])*?"""|"(?:\\.|[^"\\\n])*"|\'(?:\\.|[^\'\\\n])+\'', re.S)
IMPORT = re.compile(r"^[ \t]*import\s+(static\s+)?([\w.]+)(\.\*)?\s*;[ \t]*\n?", re.M)
DECLARED = re.compile(r"\b([A-Z]\w*(?:\.[A-Z]\w*)*)(?:<[^;(){}=]*>)?(?:\s*\.\.\.|\[\])?\s+(\w+)\s*(?=[=;,):])")
KEYWORDS = {"return", "new", "else", "case", "throw", "instanceof", "extends", "implements", "super"}
SURE = {"exact"}


def mask(text):
    """Same length, but comments and strings blank: searches don't stop at them."""
    return HIDE.sub(lambda m: re.sub(r"[^\n]", " ", m[0]), text)


def arguments(text, start):
    """Number of arguments of the call whose bracket opens at `start`, and where it closes."""
    depth, commas, any_ = 0, 0, False
    i = start
    while i < len(text):
        c = text[i]
        if c in "([{":
            depth += 1
        elif c in ")]}":
            depth -= 1
            if not depth:
                return commas + any_, i
        elif c == "," and depth == 1:
            commas += 1
        elif not c.isspace():
            any_ = True
        i += 1
    return None, start


def split_params(text):
    """Commas inside <> don't separate parameters."""
    for _ in range(6):
        text = re.sub(r"<[^<>]*>", "", text)
    return [p for p in text.split(",") if p.strip()]


def count_params(desc):
    inside = re.sub(r"\[+", "", desc[desc.index("(") + 1:desc.index(")")])
    return len(re.findall(r"L[^;]+;|[BCDFIJSZ]", inside))


class Names:
    """The data, indexed the way sources refer to things."""

    def __init__(self, likely):
        self.api = Api()
        self.sure = SURE | ({"likely"} if likely else set())
        self.classes = {dot(o): r for o, r in self.api.classes.items()}
        self.by_name = defaultdict(list)
        for (owner, key), r in self.api.members.items():
            self.by_name[owner, key.partition(":")[0]].append(r)
        self.expressions = self.api.expressions
        self.rules = json.loads((DATA / "rules.json").read_text("utf-8"))
        self.internal = {}
        for n in {*self.api.parents, *self.api.classes, *(o for o, _ in self.api.members), *(o for o, _ in self.expressions)}:
            self.internal[dot(n)] = n

    def find(self, owner, name, count=None):
        """Changed members called `name` on owner or what it inherits from."""
        line = self.api.ancestors(owner)
        for o in line:
            rows = [r for r in self.by_name.get((o, name), ()) if count is None or "(" not in r["old"] or count_params(r["old"]) == count]
            rows = [r for r in rows if not set(r.get("still_in", ())) & set(line)]
            if rows:
                return rows
        return []


class Source:
    def __init__(self, path, shown, names):
        self.path, self.shown, self.n = path, shown, names
        self.text = path.read_text("utf-8")
        self.before = self.text
        self.open, self.done = [], Counter()
        self.covered = set()

    def todo(self, pos, message, where, name=""):
        line = self.text.count("\n", 0, pos) + 1
        if name and (line, name) in self.covered:
            return  # a rule says it better
        self.open.append((line, message, where))

    def read_imports(self):
        """simple name -> dotted full name, for what the file can see"""
        self.seen, self.wild, self.static = {}, [], {}
        hidden = mask(self.text)
        for m in IMPORT.finditer(hidden):
            if m[3]:
                self.wild.append((m[2], bool(m[1])))
            elif m[1]:
                self.static[m[2].rpartition(".")[2]] = m[2].rpartition(".")[0]
            else:
                self.seen[m[2].rpartition(".")[2]] = m[2]

    def resolve(self, word):
        """Slot, Slot.Section or a.b.Slot -> name with slashes, when it is a game or NeoForge class"""
        first, _, rest = word.partition(".")
        full = self.seen.get(first)
        if full:
            return self.n.internal.get(full + ("." + rest if rest else ""))
        if word in self.n.internal:
            return self.n.internal[word]
        for package, static in self.wild:
            if not static and f"{package}.{word}" in self.n.internal:
                return self.n.internal[f"{package}.{word}"]
        return None

    def add_import(self, full):
        if re.search(rf"^[ \t]*import\s+{re.escape(full)}\s*;", self.text, re.M):
            return
        package = re.search(r"^\s*package\s+([\w.]+)\s*;", mask(self.text), re.M)
        if package and package[1] == full.rpartition(".")[0]:
            return
        found = list(re.finditer(r"^import (?!static)([\w.]+);[ \t]*\n", self.text, re.M))
        after = [m for m in found if m[1] < full]
        at = after[-1].end() if after else found[0].start() if found else (self.text.index("\n", package.end()) + 1 if package else 0)
        self.text = self.text[:at] + f"import {full};\n" + self.text[at:]

    def drop_import(self, name, full):
        """Remove an import that nothing uses any more."""
        body = IMPORT.sub("", self.text)
        if not re.search(rf"\b{name}\b", body):
            self.text = re.sub(rf"^[ \t]*import\s+{re.escape(full)}\s*;[ \t]*\n", "", self.text, flags=re.M)

    def replace(self, regex, fn, what):
        """Regex replacement that ignores matches starting in comments and strings."""
        hidden, out, last = mask(self.text), [], 0
        for m in re.finditer(regex, self.text):
            if hidden[m.start()] != self.text[m.start()] or m.start() < last:
                continue
            new = fn(m)
            if new is None or new == m[0]:
                continue
            out += [self.text[last:m.start()], new]
            last = m.end()
            self.done[what] += 1
        self.text = "".join(out) + self.text[last:]

    # ---- the steps, in this order: members first, while names are still the old ones

    def members(self):
        self.overrides()
        self.calls()
        self.constants()  # last, because it adds imports: up to here the line numbers are those of the original file

    def constants(self):
        """Class.CONSTANT and Class.staticMethod(...)"""
        add, gone = set(), {}

        def swap(m):
            word, name = m[1], m[2]
            owner = self.resolve(word)
            if not owner:
                return None
            following = self.text[m.end():m.end() + 1]
            e = self.n.expressions.get((owner, name))
            if e and e["confidence"] in self.n.sure:
                if e.get("after") and not self.text[:m.start()].rstrip().endswith(e["after"]):
                    self.todo(m.start(), f"{word}.{name}: {e['new']} is a key, not a SoundType", "sound-sets")
                    return None
                gone[word.partition(".")[0]] = self.seen.get(word.partition(".")[0])
                if e.get("import"):
                    add.add(dot(e["import"]))
                new = e["new"]
                simple = new.partition(".")[0]
                return new if simple in self.seen or e.get("import") else f"{word}{new[len(simple):]}"
            count = arguments(mask(self.text[m.end():m.end() + 4000]), 0)[0] if following == "(" else None
            rows = self.n.find(owner, name, count) if following == "(" else [r for r in self.n.find(owner, name) if "(" not in r["old"]]
            if not rows:
                return None
            r = rows[0]
            where = anchor(owner, r["old"])
            if len(rows) == 1 and r["kind"] == "renamed" and r["confidence"] in self.n.sure and not r.get("overloaded"):
                return f"{word}.{re.split('[(:]', r['new'])[0]}"
            if len({x.get("new_class") for x in rows}) == 1 and r["kind"] == "moved" and r["confidence"] in self.n.sure and "$" not in r["new_class"]:
                full = dot(r["new_class"])
                add.add(full)
                gone[word.partition(".")[0]] = self.seen.get(word.partition(".")[0])
                return f"{full.rpartition('.')[2]}.{name}"
            self.report(m.start(), owner, name, rows, where)
            return None

        self.replace(r"(?<![\w.])((?:[a-z]\w*\.)*[A-Z]\w*(?:\.[A-Z]\w*[a-z]\w*)*)\.(\w+)\b(?!\.class)", swap, "constants")
        for full in sorted(add):
            self.add_import(full)
        for name, full in gone.items():
            if full:
                self.drop_import(name, full)
        for name, full in self.static.items():
            owner = self.n.internal.get(full)
            if owner and (self.n.find(owner, name) or (owner, name) in self.n.expressions):
                self.todo(self.text.find(f"{full}.{name}"), f"static import {full}.{name} changed", anchor(owner, name))

    def report(self, pos, owner, name, rows, where):
        kinds = {r["kind"] for r in rows}
        if kinds <= {"generic", "access", "deprecated"}:
            return
        r = next(x for x in rows if x["kind"] not in ("generic", "access", "deprecated"))
        if r.get("overloaded") and r["kind"] != "renamed":
            return  # another overload fits; if not, the compiler says so
        simple = dot(owner).rpartition(".")[2]
        if r["kind"] == "signature" and r.get("old_text", "").replace("Holder.Reference<", "Holder<") == r["new_text"]:
            return
        if r["kind"] == "signature":
            message = f"{simple}.{name} is now {r['new_text']}"
        elif r["kind"] == "renamed":
            message = f"{simple}.{name} is probably {r['new_text']} ({r['confidence']})"
        elif r["kind"] == "moved":
            message = f"{simple}.{name} went to {dot(r['new_class'])} ({r['confidence']})"
        else:
            message = f"{simple}.{name} is gone" + (f"; callers use {dot(r['callers_use'])}" if r.get("callers_use") else "")
        self.todo(pos, message, where, name)

    def types(self):
        """variable -> class, only when every declaration of that name in the file agrees"""
        found = defaultdict(set)
        for m in DECLARED.finditer(mask(self.text)):
            if m[1].split(".")[0] not in KEYWORDS and m[2] not in KEYWORDS:
                found[m[2]].add(self.resolve(m[1]) or "")
        return {v: next(iter(c)) for v, c in found.items() if len(c) == 1 and "" not in c}

    def calls(self):
        """variable.method(...) and variable.field"""
        types = self.types()

        def swap(m):
            owner = types.get(m[1])
            if not owner:
                return None
            call = self.text[m.end():m.end() + 1] == "("
            count = arguments(mask(self.text[m.end():m.end() + 4000]), 0)[0] if call else None
            rows = [r for r in self.n.find(owner, m[2], count) if ("(" in r["old"]) == call]
            if not rows:
                return None
            r = rows[0]
            if len(rows) == 1 and r["kind"] == "renamed" and r["confidence"] in self.n.sure and not r.get("overloaded"):
                return f"{m[1]}.{re.split('[(:]', r['new'])[0]}"
            self.report(m.start(), owner, m[2], rows, anchor(r["class"], r["old"]))
            return None

        self.replace(r"(?<![\w.)])(?:this\.)?(\w+)\.(\w+)\b", lambda m: self.keep_this(m, swap(m)), "calls")

    @staticmethod
    def keep_this(m, new):
        return new and ("this." + new if m[0].startswith("this.") else new)

    def overrides(self):
        """Methods that override something that is gone: the game would never call them."""
        hidden = mask(self.text)
        parents = [w for m in re.finditer(r"\b(?:class|record|enum|interface)\s+\w+[^{;]*?\b(?:extends|implements)\s+([^{]+)\{", hidden)
                   for w in re.findall(r"[\w.]+", re.sub(r"<[^{]*?>(?=\s*[,{\s]|$)", "", m[1]))]
        owners = [o for o in dict.fromkeys(filter(None, map(self.resolve, parents)))]
        if not owners:
            return
        edits = []
        for m in re.finditer(r"\b(?:public|protected)\s+(?:final\s+|abstract\s+|synchronized\s+|<[^>]+>\s+)*[\w.<>\[\], ?@]+?\s(\w+)\s*(?=\()", hidden):
            if re.search(r"\bstatic\b", m[0]):
                continue
            end = arguments(hidden, m.end())[1]
            count = len(split_params(hidden[m.end() + 1:end]))
            for owner in owners:
                rows = [r for r in self.n.find(owner, m[1], count) if "(" in r["old"] and r["kind"] in ("removed", "signature", "renamed")]
                if not rows:
                    continue
                r = rows[0]
                if len(rows) == 1 and r["kind"] == "renamed" and r["confidence"] in self.n.sure and not r.get("overloaded"):
                    edits.append((m.start(1), m.end(1), re.split("[(:]", r["new"])[0]))
                else:
                    what = {"removed": "is gone", "signature": "is now " + r.get("new_text", ""), "renamed": "is probably " + r.get("new_text", "")}[r["kind"]]
                    self.todo(m.start(1), f"override of {dot(r['class']).rpartition('.')[2]}.{m[1]}, which {what}", anchor(r["class"], r["old"]) or "overrides", m[1])
                break
        for a, b, new in reversed(edits):
            self.text = self.text[:a] + new + self.text[b:]
            self.done["overrides"] += 1

    def rule_reports(self):
        """The rules that only point at something, and those too uncertain to apply."""
        hidden = mask(self.text)
        for rule in self.n.rules:
            if rule["repl"] is None or rule.get("confidence") not in self.n.sure:
                for m in re.finditer(rule["regex"], hidden):
                    note = ": ".join(filter(None, (m[0].strip(" (") if rule["repl"] else "", rule["note"])))
                    self.todo(m.start(), note, rule["anchor"])
                    line = self.text.count("\n", 0, m.start()) + 1
                    self.covered |= {(line, w) for w in re.findall(r"\w+", m[0])}

    def rules(self):
        for rule in self.n.rules:
            if rule["repl"] is None or rule.get("confidence") not in self.n.sure:
                continue
            count = self.done["rules"]
            self.replace(rule["regex"], lambda m, r=rule: m.expand(r["repl"]), "rules")
            if self.done["rules"] > count:
                for full in rule.get("imports", ()):
                    self.add_import(full)

    def classes(self):
        """Imports, full names and simple names of moved classes; removed ones are reported."""
        rename = {}
        taken = {k: v for k, v in self.seen.items()}

        def new_name(full):
            """(new dotted name, row) of a class or a class nested in one that moved"""
            parts = full.split(".")
            for i in range(len(parts), 1, -1):
                r = self.n.classes.get(".".join(parts[:i]))
                if r:
                    if r["kind"] != "moved":
                        return None, r
                    return ".".join([dot(r["new"]), *parts[i:]]), r
            return None, None

        def swap_import(m):
            full = m[2]
            if m[3]:
                return None
            head, member = (full.rpartition(".")[0], "." + full.rpartition(".")[2]) if m[1] else (full, "")
            new, r = new_name(head)
            if not r:
                return None
            if not new:
                see = ", ".join(dot(s) for s in r.get("see", []))
                self.todo(m.start(), f"{head} is gone" + (f"; see {see}" if see else "") + (f". {r['note']}" if r.get("note") else ""), anchor(r["old"]))
                return None
            if r["confidence"] not in self.n.sure:
                self.todo(m.start(), f"{head} is probably {new}", anchor(r["old"]))
                return None
            a, b = head.rpartition(".")[2], new.rpartition(".")[2]
            if not m[1] and a != b:
                if b in taken and taken[b] != full:
                    self.todo(m.start(), f"{head} is {new}, but {b} is imported already", anchor(r["old"]))
                    return None
                rename[a] = b
            return m[0].replace(full, new + member)

        self.replace(IMPORT.pattern.replace("^", "(?m:^)"), swap_import, "imports")
        for package, static in self.wild:
            if package.startswith(("net.minecraft", "net.neoforged", "com.mojang.blaze3d")):
                self.todo(self.text.find(package), f"import {package}.*: moved classes in it aren't found, write the imports out", "names")
        if rename:
            words = "|".join(sorted(map(re.escape, rename), key=len, reverse=True))
            self.replace(rf"(?<![\w.])({words})\b(?!\s*\()|(?<=new )({words})\b", lambda m: rename[m[1] or m[2]], "class names")

        def swap_full(m):
            if self.text.rfind("\n", 0, m.start()) + 1 <= m.start() and re.match(r"\s*(import|package)\b", self.text[self.text.rfind("\n", 0, m.start()) + 1:m.start() + 1]):
                return None
            new, r = new_name(m[0])
            return new if new and r["confidence"] in self.n.sure else None

        self.replace(r"(?<![\w.])(?:net\.minecraft|net\.neoforged|com\.mojang)(?:\.[a-z]\w*)*(?:\.[A-Z]\w*)+", swap_full, "class names")

    def run(self):
        self.read_imports()
        self.rule_reports()
        self.members()
        self.rules()
        self.read_imports()
        self.classes()
        return self.text != self.before


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("folder", type=Path)
    p.add_argument("--apply", action="store_true", help="write the changes")
    p.add_argument("--likely", action="store_true", help="also apply matches with confidence likely")
    p.add_argument("--report", type=Path, help="write the open work to this file instead of printing it")
    p.add_argument("--quiet", action="store_true", help="only totals")
    a = p.parse_args()
    root = a.folder.resolve()
    if not root.exists():
        sys.exit(f"{a.folder} doesn't exist")
    names, total, open_, changed, count = Names(a.likely), Counter(), [], 0, 0
    for path in source_files(root, ".java"):
        count += 1
        shown = str(path.relative_to(root)) if root.is_dir() else path.name
        try:
            s = Source(path, shown, names)
        except UnicodeDecodeError:
            open_.append((shown, 1, "not UTF-8, skipped", ""))
            continue
        if s.run():
            changed += 1
            if a.apply:
                path.write_text(s.text, "utf-8")
        total += s.done
        open_ += [(shown, *x) for x in sorted(set(s.open))]
    kinds = Counter(re.sub(r";.*", "", m) for _, _, m, _ in open_)
    lines = [f"# Open work after port_java.py", "", f"{len(open_)} places in {len({f for f, *_ in open_})} of {count} files.", "", "## Most common", "", "| Places | What | Pitfall |", "|---|---|---|"]
    where = {re.sub(r";.*", "", m): w for _, _, m, w in open_}
    for m, n in kinds.most_common(40):
        cell = m.replace("|", "\\|")
        lines.append(f"| {n} | {cell} | {'[' + where[m] + '](pitfalls.md#' + where[m] + ')' if where[m] else ''} |")
    lines += ["", "## Files by open places", "", "| Places | File |", "|---|---|"]
    lines += [f"| {n} | {f} |" for f, n in Counter(f for f, *_ in open_).most_common(40)]
    lines += ["", "## All places", ""]
    lines += [f"- {f}:{n}: {m}" + (f" [pitfalls.md#{w}]" if w else "") for f, n, m, w in open_]
    if a.report:
        a.report.write_text("\n".join(lines) + "\n", "utf-8")
        print(f"wrote {a.report}")
    elif not a.quiet:
        print("\n".join(lines))
    print(f"\n{changed} of {count} files changed: " + (", ".join(f"{n} {k}" for k, n in total.most_common()) or "nothing") + f"; {len(open_)} places need a hand"
          + ("" if a.apply else "  (dry run, nothing written; --apply writes)"))
    print("Line numbers are those of the file before the change.")


if __name__ == "__main__":
    main()
