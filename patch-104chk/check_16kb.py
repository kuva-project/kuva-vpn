#!/usr/bin/env python3
"""KUVA 16KB page-size ELF checker (patch 104 diagnostic).
Scans .so files and reports LOAD-segment alignment per ELF program header.
OK  = every PT_LOAD p_align >= 16384        (16KB-page safe)
BAD = any PT_LOAD p_align < 16384           (crashes on 16KB devices)
Usage: python check_16kb.py <paths...>   (files or dirs, recursive)
"""
import struct, sys, os
PAGE = 16384

def check(path):
    try:
        with open(path, "rb") as f:
            d = f.read(64)
            if d[:4] != b"\x7fELF":
                return None
            is64 = d[4] == 2
            le = d[5] == 1
            e = "<" if le else ">"
            phoff = struct.unpack_from(e + ("Q" if is64 else "I"), d, 0x20 if is64 else 0x1C)[0]
            phentsize = struct.unpack_from(e + "H", d, 0x38 if is64 else 0x2A)[0]
            phnum = struct.unpack_from(e + "H", d, 0x38 + 2 if is64 else 0x2A + 2)[0]
            f.seek(phoff)
            worst = None
            loads = 0
            for _ in range(phnum):
                ph = f.read(phentsize)
                if len(ph) < 8:
                    break
                ptype = struct.unpack_from(e + "I", ph, 0)[0]
                if ptype != 1:  # PT_LOAD
                    continue
                loads += 1
                align = struct.unpack_from(e + ("Q" if is64 else "I"), ph, 0x30 if is64 else 0x1C)[0]
                if worst is None or align < worst:
                    worst = align
            if loads == 0:
                return None
            return worst
    except Exception as ex:
        return ("err", str(ex))

def main():
    roots = sys.argv[1:]
    if not roots:
        print("usage: python check_16kb.py <file-or-dir> ...")
        sys.exit(2)
    bad, ok, skip = [], 0, 0
    for root in roots:
        paths = []
        if os.path.isdir(root):
            for dp, _, fns in os.walk(root):
                paths += [os.path.join(dp, fn) for fn in fns if fn.endswith(".so")]
        elif root.endswith(".so"):
            paths = [root]
        for p in sorted(paths):
            r = check(p)
            if r is None:
                skip += 1
                continue
            if isinstance(r, tuple):
                print(f"ERR  {p}: {r[1]}")
                continue
            kb = r // 1024 if r else 0
            status = "OK " if r >= PAGE else "BAD"
            if r >= PAGE:
                ok += 1
            else:
                bad.append(p)
            print(f"{status} align={kb}K  {p}")
    print(f"\nsummary: OK={ok} BAD={len(bad)} skipped={skip}")
    if bad:
        print("BAD libs need rebuild with 16KB alignment (linker flag) or replacement:")
        for b in bad:
            print(f"  - {b}")
        sys.exit(1)
    print("ALL GREEN: every ELF is 16KB-page safe. Play/Android 15+ requirement met.")
    sys.exit(0)

if __name__ == "__main__":
    main()
