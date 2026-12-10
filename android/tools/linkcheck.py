#!/usr/bin/env python3
"""Bytecode-level link checker for the Android port.

Parses class-file constant pools (mechanical symbol data only) and verifies
that every class/member reference made by REACHABLE game code resolves
against: the game jar, the compiled shim classes, or android.jar.

Usage:
  linkcheck.py --game game.jar --shims shimclasses/ --glue gameclasses/ \
               --android android.jar --allow android-allowlist.txt

Exit code 0 = fully linked; 1 = missing symbols (listed on stdout).
"""
import argparse
import os
import re
import struct
import sys
import zipfile

CONST_Utf8 = 1
CONST_Integer = 3
CONST_Float = 4
CONST_Long = 5
CONST_Double = 6
CONST_Class = 7
CONST_String = 8
CONST_Fieldref = 9
CONST_Methodref = 10
CONST_InterfaceMethodref = 11
CONST_NameAndType = 12
CONST_MethodHandle = 15
CONST_MethodType = 16
CONST_Dynamic = 17
CONST_InvokeDynamic = 18
CONST_Module = 19
CONST_Package = 20


class ClassFile:
    __slots__ = ("name", "super", "interfaces", "methods", "fields", "class_refs",
                 "member_refs")

    def __init__(self):
        self.name = None
        self.super = None
        self.interfaces = []
        self.methods = set()
        self.fields = set()
        self.class_refs = set()
        self.member_refs = set()  # (kind, owner, name, desc); kind in {'f','m'}


def u1(b, o):
    return b[o], o + 1


def u2(b, o):
    return struct.unpack_from(">H", b, o)[0], o + 2


def u4(b, o):
    return struct.unpack_from(">I", b, o)[0], o + 4


def parse_class(data):
    cf = ClassFile()
    o = 0
    magic, o = u4(data, o)
    if magic != 0xCAFEBABE:
        raise ValueError("bad magic")
    minor, o = u2(data, o)
    major, o = u2(data, o)
    cp_count, o = u2(data, o)
    cp = [None] * cp_count
    i = 1
    while i < cp_count:
        tag, o = u1(data, o)
        if tag == CONST_Utf8:
            ln, o = u2(data, o)
            cp[i] = ("Utf8", data[o:o + ln].decode("utf-8", "replace"))
            o += ln
        elif tag in (CONST_Integer, CONST_Float):
            cp[i] = ("num", None)
            o += 4
        elif tag in (CONST_Long, CONST_Double):
            cp[i] = ("num", None)
            o += 8
            i += 1  # long/double take two slots
        elif tag == CONST_Class:
            idx, o = u2(data, o)
            cp[i] = ("Class", idx)
        elif tag == CONST_String:
            idx, o = u2(data, o)
            cp[i] = ("str", idx)
        elif tag in (CONST_Fieldref, CONST_Methodref, CONST_InterfaceMethodref,
                     CONST_NameAndType, CONST_Dynamic, CONST_InvokeDynamic):
            a, o = u2(data, o)
            b, o = u2(data, o)
            cp[i] = ("ref2", a, b)
        elif tag in (CONST_MethodHandle,):
            o += 1
            idx, o = u2(data, o)
            cp[i] = ("mh", idx)
        elif tag in (CONST_MethodType, CONST_Module, CONST_Package):
            idx, o = u2(data, o)
            cp[i] = ("u2", idx)
        else:
            raise ValueError("unknown cp tag %d at %d" % (tag, o))
        i += 1

    def utf8(idx):
        e = cp[idx]
        if e is None or e[0] != "Utf8":
            raise ValueError("bad utf8 idx")
        return e[1]

    def class_name(idx):
        e = cp[idx]
        if e is None or e[0] != "Class":
            raise ValueError("bad class idx")
        return utf8(e[1])

    # collect refs first (need cp intact)
    for e in cp:
        if e is None:
            continue
        if e[0] == "Class":
            cf.class_refs.add(class_name(cp.index(e)) if False else None)  # placeholder
    # proper pass by index
    cf.class_refs = set()
    cf.member_refs = set()
    for idx in range(1, cp_count):
        e = cp[idx]
        if e is None:
            continue
        if e[0] == "Class":
            name = utf8(e[1])
            if not name.startswith("["):
                cf.class_refs.add(name)
        elif e[0] == "ref2":
            kind_tag = None
            # determine if Fieldref/Methodref by original tag: store again
            pass
    # we lost tags on refs; re-parse refs with tags
    o2 = 10  # after magic/minor/major/cp_count
    # simpler: re-walk cp storing tags
    # (re-walk below)
    cf.member_refs = set()
    # re-scan cp entries with tags: redo parse into tagged list
    o = 8
    cp_count2, o = u2(data, o)
    tagged = [None] * cp_count2
    i = 1
    while i < cp_count2:
        tag, o = u1(data, o)
        if tag == CONST_Utf8:
            ln, o = u2(data, o)
            tagged[i] = ("Utf8", data[o:o + ln].decode("utf-8", "replace"))
            o += ln
        elif tag in (CONST_Integer, CONST_Float):
            tagged[i] = ("num",)
            o += 4
        elif tag in (CONST_Long, CONST_Double):
            tagged[i] = ("num",)
            o += 8
            i += 1
        elif tag == CONST_Class:
            idx, o = u2(data, o)
            tagged[i] = ("Class", utf8(idx))
        elif tag == CONST_String:
            idx, o = u2(data, o)
            tagged[i] = ("str",)
        elif tag in (CONST_Fieldref, CONST_Methodref, CONST_InterfaceMethodref,
                     CONST_NameAndType, CONST_Dynamic, CONST_InvokeDynamic):
            a, o = u2(data, o)
            b, o = u2(data, o)
            tagged[i] = ("ref", tag, a, b)
        elif tag == CONST_MethodHandle:
            o += 1
            idx, o = u2(data, o)
            tagged[i] = ("mh",)
        elif tag in (CONST_MethodType, CONST_Module, CONST_Package):
            idx, o = u2(data, o)
            tagged[i] = ("u2",)
        else:
            raise ValueError("unknown cp tag %d" % tag)
        i += 1

    def utf8b(idx):
        return tagged[idx][1]

    def nat(idx):
        e = tagged[idx]
        return utf8b(e[2]), utf8b(e[3])  # (name, desc)

    for idx in range(1, cp_count2):
        e = tagged[idx]
        if e is None:
            continue
        if e[0] == "Class":
            if not e[1].startswith("["):
                cf.class_refs.add(e[1])
        elif e[0] == "ref":
            _, tag, a, b = e
            if tag not in (CONST_Fieldref, CONST_Methodref,
                           CONST_InterfaceMethodref):
                continue  # NameAndType / Dynamic entries
            owner = utf8b(a)
            if owner.startswith("["):
                continue
            name, desc = nat(b)
            if tag == CONST_Fieldref:
                cf.member_refs.add(("f", owner, name, desc))
            else:
                cf.member_refs.add(("m", owner, name, desc))

    access, o = u2(data, o)
    this_class, o = u2(data, o)
    super_class, o = u2(data, o)
    cf.name = class_name(this_class) if this_class else None
    if super_class:
        cf.super = class_name(super_class)
        if not cf.super.startswith("["):
            cf.class_refs.add(cf.super)
    ifaces, o = u2(data, o)
    for _ in range(ifaces):
        idx, o = u2(data, o)
        iname = class_name(idx)
        cf.interfaces.append(iname)
        cf.class_refs.add(iname)

    def skip_members(o, is_iface):
        count, o = u2(data, o)
        for _ in range(count):
            acc, o = u2(data, o)
            n, o = u2(data, o)
            d, o = u2(data, o)
            name = utf8b(n)
            desc = utf8b(d)
            attrs, o = u2(data, o)
            for _ in range(attrs):
                an, o = u2(data, o)
                al, o = u4(data, o)
                o += al
            yield (name, desc)
        # generator ends

    # fields
    fc, o = u2(data, o)
    for _ in range(fc):
        acc, o = u2(data, o)
        n, o = u2(data, o)
        d, o = u2(data, o)
        cf.fields.add((utf8b(n), utf8b(d)))
        ac, o = u2(data, o)
        for _ in range(ac):
            an, o = u2(data, o)
            al, o = u4(data, o)
            o += al
    mc, o = u2(data, o)
    for _ in range(mc):
        acc, o = u2(data, o)
        n, o = u2(data, o)
        d, o = u2(data, o)
        cf.methods.add((utf8b(n), utf8b(d)))
        ac, o = u2(data, o)
        for _ in range(ac):
            an, o = u2(data, o)
            al, o = u4(data, o)
            o += al
    return cf


def load_zip_classes(path):
    out = {}
    with zipfile.ZipFile(path) as z:
        for n in z.namelist():
            if n.endswith(".class") and not n.startswith("META-INF"):
                out[n[:-6]] = z.read(n)
    return out


def load_dir_classes(root):
    out = {}
    for single in [r for r in root.split(":") if r and os.path.isdir(r)]:
        for base, _dirs, files in os.walk(single):
            for f in files:
                if f.endswith(".class"):
                    p = os.path.join(base, f)
                    rel = os.path.relpath(p, single)[:-6].replace(os.sep, "/")
                    out[rel] = open(p, "rb").read()
    return out


# ---------------------------------------------------------------------------
# Java source loader (local development: shims exist as .java before CI
# compiles them). Parses package/class/interface declarations, extends/
# implements, and member signatures into the same shape parse_class yields.
# ---------------------------------------------------------------------------
PRIM_DESC = {"void": "V", "boolean": "Z", "byte": "B", "char": "C",
             "short": "S", "int": "I", "float": "F", "long": "J",
             "double": "D"}
_PKG_ROOTS = ("java", "javax", "org", "android", "infdev", "dalvik", "com",
              "sun", "jdk")
_JAVA_LANG = set("""
String Object Integer Long Float Double Boolean Character Byte Short Void
Math System Thread Runnable Class Exception Error Throwable RuntimeException
IllegalStateException IllegalArgumentException InterruptedException
IllegalAccessException InstantiationException NoSuchMethodException
NoSuchFieldException CloneNotSupportedException UnsupportedOperationException
SecurityException StackTraceElement StringBuilder StringBuffer Comparable
Iterable Enum Number Runtime ClassLoader Deprecated Override SafeVarargs
""".split())


def _resolve_type_name(name, ctx):
    """Resolve a source type name to a binary name (slashes)."""
    if not ctx:
        return name.replace(".", "/")
    imports = ctx.get("imports") or {}
    if "." in name:
        first, rest = name.split(".", 1)
        if first in _PKG_ROOTS:
            return name.replace(".", "/")
        base = _resolve_type_name(first, ctx)
        return base + "$" + rest.replace(".", "$")
    if name in imports:
        return imports[name]
    if name in _JAVA_LANG:
        return "java/lang/" + name
    pkg = ctx.get("pkg") or ""
    if pkg:
        return pkg.replace(".", "/") + "/" + name
    return name


def _jtype_desc(t, ctx=None):
    t = t.strip()
    if not t:
        return "V"
    arr = 0
    while t.endswith("[]"):
        arr += 1
        t = t[:-2].strip()
    t = re.sub(r"<.*>", "", t).strip()
    if t in PRIM_DESC:
        d = PRIM_DESC[t]
    else:
        d = "L" + _resolve_type_name(t, ctx) + ";"
    return "[" * arr + d


class _SrcClass(object):
    def __init__(self, name):
        self.name = name
        self.super = None
        self.interfaces = []
        self.fields = set()
        self.methods = set()
        self.class_refs = []
        self.member_refs = []


_MODS = (r"(?:(?:public|protected|private|static|final|abstract|synchronized|"
         r"native|transient|volatile|strictfp|default)\s+)*")
_METHOD_RE = re.compile(
    r"^\s*" + _MODS
    + r"(?!(?:public|protected|private|static|final|abstract|synchronized|"
    r"native|transient|volatile|strictfp|default)\b)"
    + r"(?:<[^>]*>\s*)?([\w\[\]$.<>?,\s]+?)\s+(\w+)\s*"
    r"\(([^)]*)\)\s*(?:throws\s+[\w.,\s]+)?\s*$")
_CTOR_RE = re.compile(r"^\s*" + _MODS + r"(\w+)\s*\(([^)]*)\)"
                      r"\s*(?:throws\s+[\w.,\s]+)?\s*$")
_FIELD_RE = re.compile(
    r"^\s*" + _MODS + r"([\w\[\]$.<>?,\s]+?)\s+(\w+)\s*(?:=[^=]*)?;?\s*$")
_CLASS_RE = re.compile(
    r"\b(class|interface|enum|record)\s+(\w+)"
    r"(?:\s+extends\s+([\w.$]+))?"
    r"(?:\s+implements\s+([\w.,\s$]+))?")


def _strip_java_comments(text):
    out = []
    i = 0
    n = len(text)
    while i < n:
        c = text[i]
        if c == "/" and i + 1 < n and text[i + 1] == "/":
            while i < n and text[i] != "\n":
                i += 1
        elif c == "/" and i + 1 < n and text[i + 1] == "*":
            i += 2
            while i + 1 < n and not (text[i] == "*" and text[i + 1] == "/"):
                if text[i] == "\n":
                    out.append("\n")
                i += 1
            i += 2
        elif c == '"':
            out.append(c)
            i += 1
            while i < n and text[i] != '"':
                if text[i] == "\\":
                    i += 1
                if i < n and text[i] == "\n":
                    out.append("\n")
                i += 1
            if i < n:
                out.append('"')
                i += 1
        elif c == "'":
            out.append(c)
            i += 1
            while i < n and text[i] != "'":
                if text[i] == "\\":
                    i += 1
                i += 1
            if i < n:
                out.append("'")
                i += 1
        else:
            out.append(c)
            i += 1
    return "".join(out)


def parse_java_source(text, path):
    """Parse one compilation unit -> list of (binary_name, _SrcClass)."""
    text = _strip_java_comments(text)
    m = re.search(r"\bpackage\s+([\w.]+)\s*;", text)
    pkg = m.group(1) if m else ""

    stack = []          # [(simple_name, body_depth, binary_name, obj)]
    objs = []           # every class recorded, append-only (return value)
    imports = {}        # simple name -> binary name (single-type imports)
    buf = ""
    depth = 0

    def binary_of(simple):
        parts = [s[0] for s in stack] + [simple]
        base = "$".join(parts)
        return pkg + "." + base if pkg else base

    def record(stmt, obj, simple):
        stmt = re.sub(r"@\w+\s*", "", stmt).strip()
        if not stmt:
            return
        paren = stmt.find("(")
        eq = stmt.find("=")
        is_call = paren >= 0 and (eq < 0 or paren < eq)
        ctx = {"pkg": getattr(obj, "_pkg", ""),
               "imports": getattr(obj, "_imports", {})}
        if is_call:
            mm = _METHOD_RE.match(stmt)
            if mm:
                name = mm.group(2)
                if name in ("if", "for", "while", "switch", "catch", "return",
                            "new", "else", "synchronized", "do", "throw",
                            "case", "assert", "super", "this", "try"):
                    return
                params = mm.group(3)
                pdesc = []
                if params.strip():
                    for p in params.split(","):
                        p = p.strip()
                        toks = p.split()
                        if not toks:
                            continue
                        ptype = " ".join(toks[:-1]) if len(toks) >= 2 else toks[0]
                        pdesc.append(_jtype_desc(ptype, ctx))
                desc = "(" + "".join(pdesc) + ")" + _jtype_desc(mm.group(1), ctx)
                obj.methods.add((name, desc))
                return
            cm = _CTOR_RE.match(stmt)
            if cm and cm.group(1) == simple:
                params = cm.group(2)
                pdesc = []
                if params.strip():
                    for p in params.split(","):
                        p = p.strip()
                        toks = p.split()
                        if not toks:
                            continue
                        ptype = " ".join(toks[:-1]) if len(toks) >= 2 else toks[0]
                        pdesc.append(_jtype_desc(ptype, ctx))
                obj.methods.add(("<init>", "(" + "".join(pdesc) + ")V"))
            return
        fm = _FIELD_RE.match(stmt)
        if fm:
            fname = fm.group(2)
            if fname in ("return", "new", "else", "case", "throw", "break",
                         "continue", "package", "import", "else"):
                return
            obj.fields.add((fname, _jtype_desc(fm.group(1).strip(), ctx)))

    i = 0
    n = len(text)
    while i < n:
        ch = text[i]
        if ch in " \t\r\n":
            if buf and not buf.endswith(" "):
                buf += " "
            i += 1
            continue
        if ch == "{":
            stmt = " ".join(buf.split())
            buf = ""
            cm = _CLASS_RE.search(stmt) if stmt else None
            if cm and "(" not in stmt[:cm.start()]:
                simple = cm.group(2)
                ext, impl = cm.group(3), cm.group(4)
                obj = _SrcClass(binary_of(simple))
                ctx0 = {"pkg": pkg, "imports": imports}
                obj._pkg = pkg
                obj._imports = dict(imports)
                obj.super = (_resolve_type_name(ext, ctx0) if ext
                             else "java/lang/Object")
                if impl:
                    obj.interfaces = [
                        _resolve_type_name(q.strip(), ctx0)
                        for q in impl.split(",") if q.strip()]
                binary = binary_of(simple)
                stack.append((simple, depth + 1, binary, obj))
                objs.append((binary, obj))
            elif stack and depth == stack[-1][1] and "(" in stmt:
                record(stmt, stack[-1][3], stack[-1][0])
            depth += 1
            i += 1
            continue
        if ch == "}":
            buf = ""
            depth -= 1
            if stack and depth < stack[-1][1]:
                stack.pop()
            i += 1
            continue
        if ch == ";":
            stmt = " ".join(buf.split())
            buf = ""
            if depth == 0 and re.match(r"^import\s+", stmt):
                im = re.match(r"^import\s+(?:static\s+)?([\w.]+)(\.\*)?\s*$",
                              stmt)
                if im:
                    full = im.group(1)
                    if im.group(2):
                        pass  # star import: not tracked (rare in shims)
                    else:
                        imports[full.rsplit(".", 1)[-1]] = full.replace(".", "/")
                continue
            if stack and depth == stack[-1][1] and stmt:
                if not re.match(r"^(package|import)\b", stmt):
                    record(stmt, stack[-1][3], stack[-1][0])
            i += 1
            continue
        buf += ch
        i += 1
    return objs


def load_shim_sources(roots):
    """Parse .java files under the given (colon-separated) roots."""
    out = {}
    for root in roots.split(":"):
        if not root or not os.path.isdir(root):
            continue
        for base, _dirs, files in os.walk(root):
            for f in files:
                if not f.endswith(".java"):
                    continue
                p = os.path.join(base, f)
                try:
                    text = open(p, encoding="utf-8", errors="replace").read()
                except Exception as e:
                    print("WARN: cannot read %s: %s" % (p, e))
                    continue
                try:
                    for binary, obj in parse_java_source(text, p):
                        out[binary.replace(".", "/")] = obj
                except Exception as e:
                    print("WARN: cannot parse %s: %s" % (p, e))
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--game", required=True)
    ap.add_argument("--shims", default=None)
    ap.add_argument("--shim-src", default=None,
                    help="colon-separated dirs of .java shim sources "
                         "(parsed directly when shims are not compiled yet)")
    ap.add_argument("--glue", default=None)
    ap.add_argument("--android", required=True)
    ap.add_argument("--allow", default=None)
    ap.add_argument("--start-from", default=None,
                    help="comma-separated game classes to seed BFS from "
                         "(local worklist discovery when no glue exists)")
    args = ap.parse_args()

    game = load_zip_classes(args.game)
    shims = load_dir_classes(args.shims) if args.shims and os.path.isdir(args.shims) else {}
    glue = load_dir_classes(args.glue) if args.glue and os.path.isdir(args.glue) else {}
    android = load_zip_classes(args.android)
    shim_src = load_shim_sources(args.shim_src) if args.shim_src else {}

    allow = []
    if args.allow and os.path.exists(args.allow):
        for line in open(args.allow):
            line = line.strip()
            if line and not line.startswith("#"):
                allow.append(line)

    def allowed(name):
        n = name.replace(".", "/")
        for a in allow:
            a2 = a.replace(".", "/")
            if n == a2 or n.startswith(a2):
                return True
        return False

    pool = {}
    pool.update(game)
    pool.update(shims)
    pool.update(glue)

    cache = {}

    def get_cf(name):
        if name in cache:
            return cache[name]
        if name in shim_src:
            cache[name] = shim_src[name]
            return shim_src[name]
        data = pool.get(name)
        if data is None:
            data = android.get(name)
        if data is None:
            cache[name] = None
            return None
        try:
            cf = parse_class(data)
        except Exception as e:
            cf = None
            print("WARN: cannot parse %s: %s" % (name, e))
        cache[name] = cf
        return cf

    roots = list(glue.keys())
    if args.start_from:
        roots = roots + [s.strip() for s in args.start_from.split(",") if s.strip()]
    if not roots:
        print("ERROR: no glue classes given as roots", file=sys.stderr)
        return 2

    missing_classes = {}
    missing_members = {}
    pending_members = {}  # refs targeting classes that do not exist yet
    seen = set()
    queue = list(roots)

    member_cache = {}

    def hierarchy_tables(owner):
        """(fields, methods) reachable via JVM field/method resolution:
        own + superclasses + superinterfaces."""
        key = owner
        if key in member_cache:
            return member_cache[key]
        fields = set()
        methods = set()
        visit = [owner]
        done = set()
        while visit:
            n = visit.pop()
            if n in done:
                continue
            done.add(n)
            ocf = get_cf(n)
            if ocf is None:
                continue
            fields |= ocf.fields
            methods |= ocf.methods
            if ocf.super:
                visit.append(ocf.super)
            visit.extend(ocf.interfaces)
        member_cache[key] = (fields, methods)
        return fields, methods

    while queue:
        name = queue.pop()
        if name in seen:
            continue
        seen.add(name)
        cf = get_cf(name)
        if cf is None:
            if not allowed(name) and not name.startswith("["):
                missing_classes.setdefault(name, set()).add("<root/entry>")
            continue
        for ref in cf.class_refs:
            if ref in seen:
                continue
            if allowed(ref):
                continue
            if ref in pool or ref in android or ref in shim_src:
                queue.append(ref)
            else:
                missing_classes.setdefault(ref, set()).add(cf.name or name)
        for kind, owner, mname, mdesc in cf.member_refs:
            if allowed(owner):
                continue
            ocf = get_cf(owner)
            if ocf is None:
                missing_classes.setdefault(owner, set()).add(cf.name or name)
                pending_members.setdefault((kind, owner, mname, mdesc),
                                            set()).add(cf.name or name)
                continue
            fields, methods = hierarchy_tables(owner)
            table = fields if kind == "f" else methods
            if (mname, mdesc) not in table:
                missing_members.setdefault(
                    (kind, owner, mname, mdesc), set()).add(cf.name or name)

    ok = not missing_classes and not missing_members
    print("linkcheck: %d classes reachable from glue roots" % len(seen))
    if pending_members:
        print("\nSHIM API SURFACE (refs into missing classes) (%d):"
              % len(pending_members))
        grouped = {}
        for (kind, owner, mname, mdesc) in pending_members:
            grouped.setdefault(owner, []).append((kind, mname, mdesc))
        for owner in sorted(grouped):
            print("  %s:" % owner.replace("/", "."))
            for kind, mname, mdesc in sorted(grouped[owner]):
                print("      %s %s%s" % (kind, mname, mdesc))
    if missing_classes:
        print("\nMISSING CLASSES (%d):" % len(missing_classes))
        for ref in sorted(missing_classes):
            users = sorted(missing_classes[ref])[:3]
            print("  %s   <- used by: %s" % (ref.replace("/", "."), ", ".join(users)))
    if missing_members:
        print("\nMISSING MEMBERS (%d):" % len(missing_members))
        for (kind, owner, mname, mdesc) in sorted(missing_members):
            users = sorted(missing_members[(kind, owner, mname, mdesc)])[:3]
            print("  %s.%s%s (%s)  <- used by: %s" % (
                owner.replace("/", "."), mname, mdesc, kind,
                ", ".join(users)))
    if ok:
        print("linkcheck: OK")
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
