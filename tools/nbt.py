"""Reads and writes Minecraft's NBT files. A tag is a pair (type, value), so numbers keep their exact type.

Compounds are {name: tag} and lists are (type of the elements, [values]).
"""
import gzip, struct

INT, STRING, LIST, COMPOUND = 3, 8, 9, 10
NUMBERS = {1: "b", 2: "h", INT: "i", 4: "q", 5: "f", 6: "d"}
ARRAYS = {7: "b", 11: "i", 12: "q"}


class _Reader:
    def __init__(self, data):
        self.data, self.at = data, 0

    def take(self, form, count=1):
        form = f">{count}{form}"
        values = struct.unpack_from(form, self.data, self.at)
        self.at += struct.calcsize(form)
        return values

    def one(self, form):
        return self.take(form)[0]

    def text(self):
        return self.take("s", self.one("H"))[0].decode("utf-8", "surrogatepass")

    def value(self, kind):
        if kind in NUMBERS:
            return self.one(NUMBERS[kind])
        if kind == STRING:
            return self.text()
        if kind in ARRAYS:
            return list(self.take(ARRAYS[kind], self.one("i")))
        if kind == LIST:
            element, size = self.take("b")[0], self.one("i")
            return element, [self.value(element) for _ in range(size)]
        if kind == COMPOUND:
            out = {}
            while child := self.one("b"):
                name = self.text()
                out[name] = (child, self.value(child))
            return out
        raise ValueError(f"unknown NBT type {kind}")


def _text(value):
    data = value.encode("utf-8", "surrogatepass")
    return struct.pack(">H", len(data)) + data


def _bytes(kind, value):
    if kind in NUMBERS:
        return struct.pack(">" + NUMBERS[kind], value)
    if kind == STRING:
        return _text(value)
    if kind in ARRAYS:
        return struct.pack(f">i{len(value)}{ARRAYS[kind]}", len(value), *value)
    if kind == LIST:
        element, values = value
        return struct.pack(">bi", element, len(values)) + b"".join(_bytes(element, v) for v in values)
    return b"".join(struct.pack(">b", k) + _text(name) + _bytes(k, v) for name, (k, v) in value.items()) + b"\0"


def load(path):
    """The root compound of a gzipped file."""
    reader = _Reader(gzip.decompress(path.read_bytes()))
    kind, name = reader.one("b"), reader.text()
    assert kind == COMPOUND and name == "", path
    root = reader.value(kind)
    assert reader.at == len(reader.data), path
    return root


def save(path, root):
    path.parent.mkdir(parents=True, exist_ok=True)
    # No time stamp, so that importing twice gives the same files.
    path.write_bytes(gzip.compress(struct.pack(">b", COMPOUND) + _text("") + _bytes(COMPOUND, root), mtime=0))
