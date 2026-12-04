#!/usr/bin/env python3
"""Tiny helper to query a `uiautomator dump` XML file.

usage: ui.py <center|bounds|value|has|texts> <dump.xml> [target] [exact|contains|prefix|regex|class]
"""
import re
import sys
import xml.etree.ElementTree as ET


def load(path):
    try:
        return ET.parse(path).getroot()
    except Exception:
        return None


def matches(value, target, mode):
    if mode == "exact":
        return value == target
    if mode == "contains":
        return target in value
    if mode == "prefix":
        return value.startswith(target)
    if mode == "regex":
        return re.fullmatch(target, value) is not None
    return False


def find(root, target, mode):
    found = []
    for node in root.iter("node"):
        values = [node.get("class", "")] if mode == "class" else [node.get("text", ""), node.get("content-desc", "")]
        for value in values:
            ok = (value == target) if mode == "class" else (bool(value) and matches(value, target, mode))
            if not ok:
                continue
            m = re.match(r"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", node.get("bounds", ""))
            if m:
                x1, y1, x2, y2 = map(int, m.groups())
                if x2 > x1 and y2 > y1:
                    found.append((x1, y1, x2, y2, value))
                    break
    return found


def main():
    cmd, path = sys.argv[1], sys.argv[2]
    target = sys.argv[3] if len(sys.argv) > 3 else ""
    mode = sys.argv[4] if len(sys.argv) > 4 else "exact"
    root = load(path)
    if root is None:
        sys.exit(1)
    if cmd == "texts":
        for node in root.iter("node"):
            t = node.get("text") or node.get("content-desc")
            if t:
                print(t)
        return
    res = find(root, target, mode)
    if cmd == "has":
        sys.exit(0 if res else 1)
    if not res:
        sys.exit(1)
    x1, y1, x2, y2, value = res[0]
    if cmd == "center":
        print((x1 + x2) // 2, (y1 + y2) // 2)
    elif cmd == "bounds":
        print(x1, y1, x2, y2)
    elif cmd == "value":
        print(value)


if __name__ == "__main__":
    main()
