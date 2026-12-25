#!/usr/bin/env python3
"""check-screen.py NAME DENSITY < uiautomator.xml: every control needs a name that can be read aloud, and room for a finger."""
import re
import sys
import xml.etree.ElementTree as ET

name, scale = sys.argv[1], int(sys.argv[2]) / 160
raw = sys.stdin.read()
root = ET.fromstring(raw[raw.index("<?xml"):raw.rindex("</hierarchy>") + len("</hierarchy>")])
bounds = lambda n: list(map(int, re.findall(r"-?\d+", n.get("bounds"))))
_, _, wide, high = bounds(root[0])
problems, controls = [], 0
for node in root.iter("node"):
    if node.get("clickable") != "true" and node.get("checkable") != "true":
        continue
    controls += 1
    said = " ".join(filter(None, (n.get("text") or n.get("content-desc") for n in node.iter("node"))))
    x1, y1, x2, y2 = bounds(node)
    sliver = y2 >= high and y2 - y1 < 44 * scale  # its name is still below the edge; the scrolled picture checks it
    if not said and not sliver and node.get("class") != "android.widget.EditText":
        problems.append(f"no name at {node.get('bounds')}")
    cut = x1 <= 0 or y1 <= 0 or x2 >= wide or y2 >= high  # a scrolled row can be partly outside
    if not cut and min(x2 - x1, y2 - y1) < 44 * scale:
        problems.append(f"small: {said or node.get('class')} {round((x2 - x1) / scale)} x {round((y2 - y1) / scale)} dp")
print(f"{name}: {controls} controls" + "".join(f"\n  PROBLEM {p}" for p in problems))
sys.exit(bool(problems))
