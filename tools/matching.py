"""Finds classes and members that were moved or renamed between two versions of the same code base.

Works on neighbouring versions, because less changes in one step, and the steps are chained afterwards.
Every match carries a confidence:
  exact   the evidence leaves no reasonable doubt; scripts may apply it
  likely  probably right; scripts report it, people decide
"""
import re
from collections import Counter, defaultdict
from difflib import SequenceMatcher

import classfile as cf

NUMBERED = re.compile(r"\$\d+(\$|$)")  # anonymous and local classes


def simple(name):
    return name.rsplit("/", 1)[-1].rsplit("$", 1)[-1]


def tokens(name):
    return {w.lower() for w in re.findall(r"[A-Z]+(?![a-z])|[A-Z]?[a-z]+|\d+", name)}


def name_match(a, b):
    """0..1: how much two class names say the same. A shared last word (Feature, Packet) counts for little."""
    if a.lower() == b.lower() or SequenceMatcher(None, a, b).ratio() >= 0.88:
        return 1.0
    x, y = tokens(a), tokens(b)
    last_a, last_b = (re.findall(r"[A-Z]+(?![a-z])|[A-Z]?[a-z]+|\d+", n) or [n] for n in (a, b))
    if last_a[-1].lower() == last_b[-1].lower() and len(x) > 1 and len(y) > 1:
        x, y = x - {last_a[-1].lower()}, y - {last_a[-1].lower()}
        return min(1.0, len(x & y) / len(x | y) + 0.1)
    return len(x & y) / max(1, len(x | y))


def renamer(moves):
    """A function that rewrites internal class names (and descriptors, signatures) in a string."""
    if not moves:
        return None
    inner = re.compile(r"[\w/]+(?:\$[\w$]*)?")

    def one(m):
        word = m.group(0)
        head = "L" if word[0] == "L" and word[1:] in moves or word[1:].split("$")[0] in moves and word[0] == "L" else ""
        name = word[len(head):]
        while name:
            if name in moves:
                return head + moves[name] + word[len(head) + len(name):]
            name = name.rpartition("$")[0]
        return word

    # descriptors run together (primitive letters before L), so split on them first
    def rename(text):
        if "net/" not in text and "com/" not in text:
            return text
        out, pos = [], 0
        for m in re.finditer(r"(?:net|com)/[\w/$]+", text):
            out.append(text[pos:m.start()])
            out.append(inner.sub(one, m.group(0)))
            pos = m.end()
        return "".join(out) + text[pos:]
    return rename


def features(c):
    """Names and code of a class without its own name in them."""
    out = Counter()
    me, short = c.name, simple(c.name)
    for m in c.fields.values():
        if not m.access & cf.SYNTHETIC:
            out[f"{m.name}:{m.desc.replace(me, '@')}"] += 1
    for m in c.methods.values():
        if m.access & cf.SYNTHETIC or m.name in ("values", "valueOf", "<clinit>", "$values"):
            continue
        out[f"{m.name}{m.desc.replace(me, '@')}"] += 1
        if m.size > 8:
            out["#" + m.own] += 1
    for name, desc, _ in c.record or ():
        out[f"r {name}:{desc.replace(me, '@')}"] += 1
    out["super " + (c.super or "").replace(me, "@")] += 0.5
    for i in c.interfaces:
        out["face " + i] += 0.5
    return out


def alike(a, b):
    total = sum(a.values()) + sum(b.values())
    return 2 * sum((a & b).values()) / total if total else 0


def class_moves(old, new):
    """{old internal name: (new internal name, confidence, reason)}. A second round uses the first one's names."""
    first = _class_moves(old, new, None)
    return _class_moves(old, new, renamer({a: b[0] for a, b in first.items()}))


def _class_moves(old, new, rename):
    gone = [n for n in old if n not in new and not NUMBERED.search(n)]
    come = [n for n in new if n not in old and not NUMBERED.search(n)]
    fo, fn = {n: features(old[n]) for n in gone}, {n: features(new[n]) for n in come}
    if rename:
        for n in gone:
            again = Counter()
            for f, k in fo[n].items():
                again[rename(f)] += k
            fo[n] = again
    index = defaultdict(set)
    for n in come:
        for f in fn[n]:
            index[f].add(n)
        index["simple " + simple(n)].add(n)
    names = Counter(simple(n) for n in gone)
    scored = []
    for n in gone:
        near = set(index["simple " + simple(n)])
        for f in fo[n]:
            if len(index[f]) <= 12:
                near |= index[f]
        for m in near:
            score = alike(fo[n], fn[m])
            same = simple(n).lower() == simple(m).lower()
            if score >= 0.3 or same and score >= 0.15:
                # a tie goes to the same name, then to the same outer class or package
                close = (same, n.rpartition("$")[0] == m.rpartition("$")[0], n.rpartition("/")[0] == m.rpartition("/")[0])
                near_name = name_match(simple(n), simple(m))
                if "$" in n and "$" in m and same and score < 0.6 and name_match(simple(n.rpartition("$")[0]), simple(m.rpartition("$")[0])) < 0.3:
                    continue  # two unrelated classes that both have a Builder, Context ...
                scored.append((score + 0.25 * same + 0.2 * near_name, *close, n, m, score, near_name))
    scored.sort(reverse=True)
    out, used = {}, set()
    weight = lambda n: sum(fo[n].values())
    for _, same, *_, n, m, score, near_name in scored:
        if n in out or m in used:
            continue
        small = weight(n) < 5
        # the only class left with that name, and not a nested one with a common name such as Builder
        sole = same and "$" not in n + m and len(index["simple " + simple(n)]) == 1 == names[simple(n)]
        if (sole or same and (score >= 0.5 or not small and score >= 0.35) or not small and (score >= 0.8 or score >= 0.6 and near_name >= 0.5)):
            conf = "exact"
        elif same and not small or near_name >= 0.5 or near_name >= 0.2 and not small and score >= 0.35 or not small and score >= 0.6:
            conf = "likely"
        else:
            continue
        if conf == "exact" and same and not sole and score < 0.6 and len(index["simple " + simple(n)]) > 1:
            conf = "likely"  # split into several classes with this name
        used.add(m)
        out[n] = (m, conf, f"{'same name, ' if same else ''}{round(100 * score)}% alike")
    # nested classes follow their outer class
    for n in gone:
        outer, _, name = n.rpartition("$")
        if n not in out and outer in out and f"{out[outer][0]}${name}" in new and f"{out[outer][0]}${name}" not in used:
            out[n] = (f"{out[outer][0]}${name}", "exact", "moved with its outer class")
    return out


def member_renames(old, new):
    """{(class, member key): (new key, confidence, reason)} for classes that exist in both. `old` already uses new class names."""
    swaps, seen_old = defaultdict(Counter), Counter()
    for name, a in old.items():
        b = new.get(name)
        if not b:
            continue
        for key, m in a.methods.items():
            n = b.methods.get(key)
            if not n or m.own == n.own:
                continue
            ra, rb = Counter(m.refs), Counter(n.refs)
            left, right = ra - rb, rb - ra
            for r in left:
                seen_old[r] += 1
                for s in right:
                    if left[r] == right[s] and r.partition(".")[0] == s.partition(".")[0] and (":(" in r) == (":(" in s):
                        swaps[r][s] += 1 / (1 if len(right) < 4 else len(right) / 3)
    out = {}
    for name, a in old.items():
        b = new.get(name)
        if not b:
            continue
        for kind in ("fields", "methods"):
            old_m, new_m = getattr(a, kind), getattr(b, kind)
            gone = {k: m for k, m in old_m.items() if k not in new_m and not m.access & (cf.SYNTHETIC | cf.BRIDGE) and m.name[0] != "<"}
            come = {k: m for k, m in new_m.items() if k not in old_m and not m.access & (cf.SYNTHETIC | cf.BRIDGE) and m.name[0] != "<"}
            pairs = []
            for k, m in gone.items():
                desc = k[len(m.name):]
                rivals = [x for x, n in gone.items() if x[len(n.name):] == desc]
                options = [x for x, n in come.items() if x[len(n.name):] == desc]
                for x in options:
                    n = come[x]
                    why, score, kinds = [], 0, 0
                    near = len(tokens(m.name) & tokens(n.name)) / max(1, len(tokens(m.name) | tokens(n.name)))
                    if kind == "methods" and m.own and m.own == n.own:
                        strong = m.size > 5 and sum(1 for y in options if come[y].own == m.own) == 1
                        score += 3 if strong else 1.5
                        kinds += 2 if strong else 1
                        why.append("same code")
                    if kind == "fields":
                        i, j = a.inits.get(m.name), b.inits.get(n.name)
                        if i and i == j and sum(1 for v in b.inits.values() if v == i) == 1:
                            strong = not any("lambda$" in t for t in i)
                            score += 3 if strong else 1
                            kinds += 2 if strong and any(t[0] == '"' for t in i) else 1
                            why.append("same initial value")
                    votes = swaps[f"{name}.{m.name}:{m.desc}"]
                    ref = f"{name}.{n.name}:{n.desc}"
                    if votes[ref] and votes.most_common(1)[0][0] == ref:
                        share = votes[ref] / max(1, seen_old[f"{name}.{m.name}:{m.desc}"])
                        strong = votes[ref] >= 2 and share >= 0.6
                        score += 2 if strong else 1
                        kinds += 2 if votes[ref] >= 10 and share >= 0.8 else 1 if strong else 0
                        why.append(f"callers switched ({max(1, round(votes[ref]))})")
                    if len(options) == 1 and len(rivals) == 1:
                        score += 1
                        why.append("only candidate")
                    if near >= 0.5:
                        kinds += 1
                        why.append("similar name")
                    score += near
                    if (len(why) > 1 or score >= 2) and score >= 1.4:
                        pairs.append((score, k, x, ", ".join(why), kinds))
            used = set()
            for score, k, x, why, kinds in sorted(pairs, reverse=True):
                if (name, k) not in out and x not in used:
                    used.add(x)
                    out[name, k] = (x, "exact" if kinds >= 2 else "likely", why)
    # the same rename in several classes is one rename of an overridden method
    votes = Counter((k, x) for (_, k), (x, *_) in out.items())
    for (name, k), (x, conf, why) in out.items():
        if votes[k, x] >= 3 and conf != "exact":
            out[name, k] = (x, "exact", f"{why}, renamed in {votes[k, x]} classes")
    return out
