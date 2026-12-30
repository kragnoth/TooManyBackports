#!/usr/bin/env python3
"""Reads .class files and jars with the standard library only.

Gives what a comparison needs: kind, modifiers, supertypes, fields and methods with generic signatures, and for each
method a fingerprint of its code that ignores constant pool order, line numbers, jump widths, lambda and anonymous
class numbering. Nothing here prints or stores method bodies.
"""
import hashlib
import re
import struct
import zipfile

PUBLIC, PRIVATE, PROTECTED, STATIC, FINAL = 1, 2, 4, 8, 16
BRIDGE, VARARGS, INTERFACE, ABSTRACT, SYNTHETIC, ANNOTATION, ENUM = 0x40, 0x80, 0x200, 0x400, 0x1000, 0x2000, 0x4000
DEPRECATED = 0x20000  # not a real access bit: set from the Deprecated attribute

# operand layout per opcode: n none, b 1 byte, s 2 bytes, c 1-byte pool index, C 2-byte pool index, j 2-byte jump, J 4-byte jump
OPS = ["n"] * 256
for _op in (0x10, 0xbc, *range(0x15, 0x1a), *range(0x36, 0x3b), 0xa9):
    OPS[_op] = "b"
OPS[0x11] = OPS[0x84] = "s"
OPS[0x12] = "c"
for _op in (0x13, 0x14, *range(0xb2, 0xb9), 0xbb, 0xbd, 0xc0, 0xc1):
    OPS[_op] = "C"
for _op in (*range(0x99, 0xa9), 0xc6, 0xc7):
    OPS[_op] = "j"
OPS[0xc8] = OPS[0xc9] = "J"
OPS[0xb9] = OPS[0xba] = "I"   # pool index + 2 bytes
OPS[0xc5] = "M"               # pool index + 1 byte
OPS[0xaa], OPS[0xab], OPS[0xc4] = "T", "L", "W"

LAMBDA = re.compile(r"lambda\$([\w$<>-]*?)\$\d+")
ANON = re.compile(r"\$\d+(?=[;\b.:$)]|$)")


class Member:
    __slots__ = ("name", "desc", "sig", "access", "const", "refs", "own", "lambdas", "size", "code", "strings")

    @property
    def key(self):
        return self.name + (":" if self.desc[0] != "(" else "") + self.desc


class ClassFile:
    __slots__ = ("name", "super", "interfaces", "sig", "access", "fields", "methods", "record", "inner", "inits")

    def member(self, key):
        return self.fields.get(key) or self.methods.get(key)


def _utf(b):
    try:
        return b.decode("utf-8")
    except UnicodeDecodeError:
        return b.decode("utf-8", "surrogatepass") if b"\xed" in b else b.replace(b"\xc0\x80", b"\0").decode("utf-8", "replace")


class _Pool:
    """`rename` maps old class names inside any constant, `rename_ref` maps one owner.name:desc reference."""

    def __init__(self, data, rename=None, rename_ref=None):
        self.rename_ref = rename_ref
        count = struct.unpack_from(">H", data, 8)[0]
        self.raw, self.text, pos, i = [None] * count, [None] * count, 10, 1
        while i < count:
            tag = data[pos]
            if tag == 1:
                n = (data[pos + 1] << 8) | data[pos + 2]
                text = _utf(data[pos + 3:pos + 3 + n])
                self.raw[i] = (1, rename(text) if rename and "/" in text else text)
                pos += 3 + n
            elif tag in (3, 4):
                self.raw[i] = (tag, data[pos + 1:pos + 5].hex())
                pos += 5
            elif tag in (5, 6):
                self.raw[i] = (tag, data[pos + 1:pos + 9].hex())
                pos += 9
                i += 1
            elif tag in (7, 8, 16, 19, 20):
                self.raw[i] = (tag, (data[pos + 1] << 8) | data[pos + 2])
                pos += 3
            elif tag in (9, 10, 11, 12, 17, 18):
                self.raw[i] = (tag, *struct.unpack_from(">HH", data, pos + 1))
                pos += 5
            elif tag == 15:
                self.raw[i] = (tag, data[pos + 1], (data[pos + 2] << 8) | data[pos + 3])
                pos += 4
            else:
                raise ValueError(f"constant tag {tag}")
            i += 1
        self.end = pos

    def utf(self, i):
        return self.raw[i][1] if i else None

    def cls(self, i):
        return self.raw[self.raw[i][1]][1] if i else None

    def value(self, i):
        """A readable, index-free form of any constant."""
        if self.text[i] is None:
            e = self.raw[i]
            tag = e[0]
            if tag == 1:
                t = e[1]
            elif tag in (3, 4, 5, 6):
                t = f"{'  ifld'[tag - 1] if tag < 7 else ''}{e[1]}"
            elif tag == 8:
                t = '"' + self.raw[e[1]][1]
            elif tag in (7, 16, 19, 20):
                t = self.raw[e[1]][1]
            elif tag in (9, 10, 11):
                n = self.raw[e[2]]
                t = f"{self.cls(e[1])}.{self.raw[n[1]][1]}:{self.raw[n[2]][1]}"
                if self.rename_ref:
                    t = self.rename_ref(t)
            elif tag == 12:
                t = f"{self.raw[e[1]][1]}:{self.raw[e[2]][1]}"
            elif tag == 15:
                t = "h" + self.value(e[2])
            else:  # 17, 18
                t = f"@{e[1]} {self.value(e[2])}"
            self.text[i] = t
        return self.text[i]


def _attrs(data, pos, pool):
    count = (data[pos] << 8) | data[pos + 1]
    pos += 2
    out = {}
    for _ in range(count):
        name, n = struct.unpack_from(">HI", data, pos)
        out[pool.raw[name][1]] = (pos + 6, n)
        pos += 6 + n
    return out, pos


def _code(data, pos, pool, boots):
    n = struct.unpack_from(">I", data, pos + 4)[0]
    start, end = pos + 8, pos + 8 + n
    i, items, where, jumps, refs, strings = start, [], {}, [], [], []
    ops, value, raw = OPS, pool.value, pool.raw
    while i < end:
        where[i - start] = len(items)
        op = data[i]
        kind = ops[op]
        if kind == "n":
            items.append(op)
            i += 1
        elif kind == "b":
            items.append((op, data[i + 1]))
            i += 2
        elif kind == "s":
            items.append((op, data[i + 1], data[i + 2]))
            i += 3
        elif kind in "cCIM":
            if kind == "c":
                idx = data[i + 1]
                i += 2
                op = 0x13
            else:
                idx = (data[i + 1] << 8) | data[i + 2]
                extra = data[i + 3] if kind == "M" else 0
                i += {"C": 3, "I": 5, "M": 4}[kind]
                op = (op, extra) if extra else op
            text, tag = value(idx), raw[idx][0]
            if tag in (17, 18):
                handles = boots[raw[idx][1]]
                refs += [h[1:] for h in handles if h[0] == "h"]
                strings += [h[1:] for h in handles if h[0] == '"']
                text = text.partition(" ")[2] + "|" + "|".join(handles)
            elif tag == 8:
                strings.append(text[1:])
            elif tag in (9, 10, 11):
                refs.append(text)
            elif tag == 7:
                refs.append(text)
            items.append((op, text))
        elif kind in "jJ":
            off = struct.unpack_from(">h" if kind == "j" else ">i", data, i + 1)[0]
            jumps.append((len(items), i - start + off))
            items.append(op)
            i += 3 if kind == "j" else 5
        elif kind == "W":
            size = 6 if data[i + 1] == 0x84 else 4
            items.append((op, data[i + 1:i + size].hex()))
            i += size
        else:  # switches
            here = i - start
            i = start + ((here + 4) & ~3)
            default, a = struct.unpack_from(">ii", data, i)
            if kind == "T":
                high = struct.unpack_from(">i", data, i + 8)[0]
                count = high - a + 1
                targets = struct.unpack_from(f">{count}i", data, i + 12)
                keys = (a, high)
                i += 12 + 4 * count
            else:
                flat = struct.unpack_from(f">{2 * a}i", data, i + 8)
                keys, targets = flat[::2], flat[1::2]
                i += 8 + 8 * a
            jumps.append((len(items), here + default))
            jumps += [(len(items), here + t) for t in targets]
            items.append((op, keys))
    flow = [(a, where.get(t, -1)) for a, t in jumps]
    count = (data[end] << 8) | data[end + 1]
    handlers = []
    for k in range(count):
        a, b, h, t = struct.unpack_from(">HHHH", data, end + 2 + 8 * k)
        handlers.append((where.get(a), where.get(b, -1), where.get(h), pool.cls(t)))
    return items, flow, handlers, refs, strings


def _inits(items, owner):
    """What each static field is set from: {field name: [text of the constants used since the previous field]}."""
    out, part = {}, []
    for item in items:
        if type(item) is tuple and item[0] == 0xb3 and item[1].startswith(owner + "."):
            out.setdefault(item[1].partition(":")[0][len(owner) + 1:], part)
            part = []
        elif type(item) is tuple and type(item[1]) is str:
            part.append(item[1])
    return out


def parse(data, bodies=True, rename=None, rename_ref=None):
    pool = _Pool(data, rename, rename_ref)
    c = ClassFile()
    pos = pool.end
    c.access, this, sup = struct.unpack_from(">HHH", data, pos)
    c.name, c.super = pool.cls(this), pool.cls(sup)
    n = struct.unpack_from(">H", data, pos + 6)[0]
    c.interfaces = [pool.cls(x) for x in struct.unpack_from(f">{n}H", data, pos + 8)]
    pos += 8 + 2 * n
    spots = []
    for kind in (0, 1):
        count = (data[pos] << 8) | data[pos + 1]
        pos += 2
        for _ in range(count):
            access, name, desc = struct.unpack_from(">HHH", data, pos)
            attrs, pos = _attrs(data, pos + 6, pool)
            spots.append((kind, access, pool.utf(name), pool.utf(desc), attrs))
    attrs, _ = _attrs(data, pos, pool)
    boots = []
    if "BootstrapMethods" in attrs:
        p = attrs["BootstrapMethods"][0]
        count = struct.unpack_from(">H", data, p)[0]
        p += 2
        for _ in range(count):
            ref, m = struct.unpack_from(">HH", data, p)
            args = struct.unpack_from(f">{m}H", data, p + 4)
            boots.append([pool.value(ref), *(pool.value(a) for a in args)])
            p += 4 + 2 * m
    c.sig = pool.utf(struct.unpack_from(">H", data, attrs["Signature"][0])[0]) if "Signature" in attrs else None
    if "Deprecated" in attrs:
        c.access |= DEPRECATED
    c.record = None
    if "Record" in attrs:
        p = attrs["Record"][0]
        count = struct.unpack_from(">H", data, p)[0]
        p += 2
        c.record = []
        for _ in range(count):
            name, desc = struct.unpack_from(">HH", data, p)
            sub, p = _attrs(data, p + 4, pool)
            sig = pool.utf(struct.unpack_from(">H", data, sub["Signature"][0])[0]) if "Signature" in sub else None
            c.record.append((pool.utf(name), pool.utf(desc), sig))
    c.inner = {}
    if "InnerClasses" in attrs:
        p = attrs["InnerClasses"][0]
        for k in range(struct.unpack_from(">H", data, p)[0]):
            inner, outer, name, flags = struct.unpack_from(">HHHH", data, p + 2 + 8 * k)
            c.inner[pool.cls(inner)] = (pool.cls(outer), pool.utf(name), flags)
    if c.name in c.inner:
        c.access = c.inner[c.name][2] | (c.access & DEPRECATED)
    c.fields, c.methods, c.inits = {}, {}, {}
    for kind, access, name, desc, at in spots:
        m = Member()
        m.name, m.desc, m.access = name, desc, access | (DEPRECATED if "Deprecated" in at else 0)
        m.sig = pool.utf(struct.unpack_from(">H", data, at["Signature"][0])[0]) if "Signature" in at else None
        m.const = pool.value(struct.unpack_from(">H", data, at["ConstantValue"][0])[0]) if "ConstantValue" in at else None
        m.refs, m.strings, m.own, m.lambdas, m.size, m.code = (), (), None, (), 0, None
        if kind and bodies and "Code" in at:
            items, flow, handlers, refs, strings = _code(data, at["Code"][0], pool, boots)
            m.size, m.refs, m.strings = len(items), refs, strings
            m.lambdas = [r for r in refs if r.startswith(c.name + ".lambda$")]
            if name == "<clinit>":
                c.inits = _inits(items, c.name)
            text = repr((items, flow, handlers))
            m.code = ANON.sub("$#", LAMBDA.sub(r"lambda$\1$#", text)) if "$" in text else text
        (c.methods if kind else c.fields)[name + (desc if kind else ":" + desc)] = m
    if bodies:
        for m in c.methods.values():
            m.own = _digest(c, m, ())
        for m in c.methods.values():
            m.code = None
    return c


def _digest(c, m, seen):
    """Fingerprint of a method with the lambdas it uses folded in, so renumbered lambdas don't count as a change."""
    if m.code is None:
        return None
    h = hashlib.blake2b(m.code.encode("utf-8", "surrogatepass"), digest_size=8)
    for ref in m.lambdas:
        key = ref.partition(".")[2].replace(":(", "(", 1)
        if key in c.methods and key not in seen:
            h.update((_digest(c, c.methods[key], (*seen, key)) or "").encode())
    return h.hexdigest()


NAMES = re.compile(rb"(?:net|com)/[\w/]+")


def read_jar(path, prefixes, cache=None, moves=None, reparse=None):
    """{internal name: ClassFile} for the classes under the prefixes.

    cache     shares classes that are byte-identical between jars, and is filled with every class read without renames
    moves     (rename function, names it renames): classes that mention none of those names come from the cache
    reparse   (rename_ref function, set of class file names to read again)
    """
    cache = {} if cache is None else cache
    rename, touched = moves or (None, ())
    touched = {n.partition("$")[0].encode() for n in touched}
    out = {}
    with zipfile.ZipFile(path) as z:
        for info in z.infolist():
            if not info.filename.endswith(".class") or not info.filename.startswith(prefixes) or info.filename.endswith("-info.class"):
                continue
            key = (info.filename, info.CRC, info.file_size)
            data = None
            if rename or reparse and info.filename in reparse[1]:
                data = z.read(info)
                if rename and touched.isdisjoint(NAMES.findall(data)) and not (reparse and info.filename in reparse[1]):
                    data = None
            if data:
                c = parse(data, True, rename, reparse and reparse[0])
            else:
                if key not in cache:
                    cache[key] = parse(z.read(info))
                c = cache[key]
            out[c.name] = c
    return out


# ---- signatures as text

PRIM = {"V": "void", "Z": "boolean", "B": "byte", "C": "char", "S": "short", "I": "int", "J": "long", "F": "float", "D": "double"}


class Sig:
    """Turns a descriptor or generic signature into Java-like text with simple class names."""

    def __init__(self, text, full=False):
        self.t, self.i, self.full = text, 0, full

    def name(self, internal):
        if self.full:
            return internal.replace("/", ".").replace("$", ".")
        short = internal.rsplit("/", 1)[-1]
        return ".".join(p for p in short.split("$")) if "$" in short else short

    def type(self):
        t, ch = self.t, self.t[self.i]
        self.i += 1
        if ch in PRIM:
            return PRIM[ch]
        if ch == "[":
            return self.type() + "[]"
        if ch == "T":
            end = t.index(";", self.i)
            name, self.i = t[self.i:end], end + 1
            return name
        start = self.i  # L
        while t[self.i] not in ";<":
            self.i += 1
        out = self.name(t[start:self.i])
        while True:
            if t[self.i] == "<":
                out += self.args()
            if t[self.i] == ";":
                self.i += 1
                return out
            start = self.i + 1  # ".Inner" of a generic outer class
            self.i += 1
            while t[self.i] not in ";<":
                self.i += 1
            out += "." + t[start:self.i]

    def args(self):
        self.i += 1
        out = []
        while self.t[self.i] != ">":
            ch = self.t[self.i]
            if ch == "*":
                self.i += 1
                out.append("?")
            elif ch in "+-":
                self.i += 1
                out.append(("? extends " if ch == "+" else "? super ") + self.type())
            else:
                out.append(self.type())
        self.i += 1
        return "<" + ", ".join(out) + ">"

    def params(self):
        """Declared type parameters: <T extends Foo>"""
        if self.t[self.i] != "<":
            return ""
        self.i += 1
        out = []
        while self.t[self.i] != ">":
            end = self.t.index(":", self.i)
            name, self.i = self.t[self.i:end], end
            bounds = []
            while self.t[self.i] == ":":
                self.i += 1
                if self.t[self.i] != ":":
                    bounds.append(self.type())
            bounds = [b for b in bounds if b not in ("Object", "java.lang.Object")]
            out.append(name + (" extends " + " & ".join(bounds) if bounds else ""))
        self.i += 1
        return "<" + ", ".join(out) + "> "

    def method(self):
        head = self.params()
        self.i += 1
        args = []
        while self.t[self.i] != ")":
            args.append(self.type())
        self.i += 1
        return head, args, self.type()


def modifiers(access, member=True, in_interface=False):
    words = [w for bit, w in ((PUBLIC, "public"), (PROTECTED, "protected"), (PRIVATE, "private")) if access & bit]
    if in_interface and words == ["public"]:
        words = []
    words += [w for bit, w in ((STATIC, "static"), (ABSTRACT, "abstract"), (FINAL, "final")) if access & bit]
    if in_interface and "abstract" in words:
        words.remove("abstract")
    return " ".join(words) + (" " if words else "")


def canonical(m, owner):
    """The generic signature with type parameters numbered, so that renaming a type parameter isn't a change."""
    sig = m.sig or m.desc
    names = {}
    for source in (owner.sig or "", sig):
        if source[:1] == "<":
            for name in re.findall(r"(?<=[<;:])([A-Za-z_]\w*):", source.partition("(")[0]):
                names.setdefault(name, f"{len(names)}")
    return re.sub(r"(?<![\w/$])T(\w+);", lambda x: f"T{names.get(x[1], x[1])};", re.sub(r"(?<=[<;:])([A-Za-z_]\w*):", lambda x: names.get(x[1], x[1]) + ":", sig, count=0) if sig[:1] == "<" else sig)


def show_field(m):
    return f"{modifiers(m.access)}{Sig(m.sig or m.desc).type()} {m.name}"


def show_method(m, owner, in_interface=False):
    head, args, ret = Sig(m.sig or m.desc).method()
    if m.sig and len(args) != len(Sig(m.desc).method()[1]):  # generic signatures leave out synthetic parameters
        head, args, ret = Sig(m.desc).method()
    if m.access & VARARGS and args and args[-1].endswith("[]"):
        args[-1] = args[-1][:-2] + "..."
    if m.name == "<init>":
        return f"{modifiers(m.access)}{owner.rsplit('/', 1)[-1].rsplit('$', 1)[-1]}({', '.join(args)})"
    return f"{modifiers(m.access, in_interface=in_interface)}{head}{ret} {m.name}({', '.join(args)})"


def kind_of(c):
    if c.access & ANNOTATION:
        return "@interface"
    if c.access & INTERFACE:
        return "interface"
    if c.access & ENUM or c.super == "java/lang/Enum":
        return "enum"
    return "record" if c.record is not None else "class"


def show_class(c):
    """`final class Foo<T> extends Bar<T> implements Baz` with simple names."""
    kind = kind_of(c)
    if c.sig:
        s = Sig(c.sig)
        params, sup, faces = s.params().strip(), s.type(), []
        while s.i < len(s.t):
            faces.append(s.type())
    else:
        params, sup, faces = "", Sig("L" + (c.super or "java/lang/Object") + ";").type(), [Sig(f"L{i};").type() for i in c.interfaces]
    if sup in ("Object", "Record") or sup.startswith("Enum<") or kind == "enum":
        sup = ""
    words = modifiers(c.access & ~(ABSTRACT if kind in ("interface", "@interface") else 0) & ~(FINAL if kind in ("record", "enum") else 0)
                      & ~(STATIC if "$" in c.name else 0))
    name = c.name.rsplit("/", 1)[-1].replace("$", ".")
    joined = " extends " if kind in ("interface",) else " implements "
    return f"{words}{kind} {name}{params}{' extends ' + sup if sup else ''}{joined + ', '.join(faces) if faces and kind != '@interface' else ''}"
