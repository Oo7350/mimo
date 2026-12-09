#!/usr/bin/env python
"""图标自检：结构 / 颜色 / 命名的规矩，能机器判的全判掉。

判据（就是 `frontend/src/assets/icons/README.md` 里写的规格）：
  1. 合法 XML，根节点 `viewBox="0 0 24 24"`
  2. `stroke` 只能是 `currentColor`（写死颜色换主题就瞎）
  3. 不许有 `<style>` / `<text>` / `<filter>` / `id=` / `url(` —— 多份内联会互相污染，
     而且写死的填充色会绕过主题变量
  4. `stroke-width="2"`、`stroke-linecap/linejoin="round"`
  5. 命名只允许 `nav-` / `state-` / `action-` + kebab-case

墨迹是否出界**不在这里判**：路径 `d` 里的数字既可能是绝对坐标也可能是相对偏移，
自己解析会给出假警报（第一版就这么误报过 14 条）。那件事交给 `tools/icon-bbox.mjs`
用浏览器 `getBBox()` 真量。

跑法：
    python tools/check-icons.py
    python tools/check-icons.py --dir frontend/src/assets/icons
"""

import argparse
import glob
import os
import re
import sys
import xml.etree.ElementTree as ET

DEFAULT_DIR = os.path.join("frontend", "src", "assets", "icons")
NAME_RE = re.compile(r"^(nav|state|action)-[a-z0-9]+(-[a-z0-9]+)*$")
FORBIDDEN = ("<style", "<text", "<filter", " id=", "url(", "@font", 'fill="#', 'stroke="#')


def check_one(path):
    name = os.path.basename(path)[:-4]
    errors = []
    raw = open(path, encoding="utf-8").read()
    try:
        root = ET.fromstring(raw)
    except ET.ParseError as exc:
        return [f"{name}: XML 解析失败（{exc}）"]

    if root.get("viewBox") != "0 0 24 24":
        errors.append(f'{name}: viewBox 不是 "0 0 24 24"（{root.get("viewBox")}）')
    if root.get("stroke") != "currentColor":
        errors.append(f'{name}: stroke 不是 currentColor（{root.get("stroke")}）')
    if root.get("stroke-width") != "2":
        errors.append(f'{name}: stroke-width 不是 2（{root.get("stroke-width")}）')
    if root.get("stroke-linecap") != "round" or root.get("stroke-linejoin") != "round":
        errors.append(f"{name}: 端点/转角不是 round")
    for bad in FORBIDDEN:
        if bad in raw:
            errors.append(f"{name}: 出现禁用内容 {bad}")
    if not NAME_RE.match(name):
        errors.append(f"{name}: 命名不符合 nav-/state-/action- + kebab-case")
    if not root:
        errors.append(f"{name}: 里面没有任何图形")
    return errors


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--dir", default=DEFAULT_DIR)
    args = ap.parse_args()

    files = sorted(glob.glob(os.path.join(args.dir, "*.svg")))
    if not files:
        print(f"✗ {args.dir} 下没有 .svg —— 路径错了？")
        return 1

    errors = []
    for f in files:
        errors.extend(check_one(f))

    print(f"检查 {len(files)} 个图标：", end=" ")
    if errors:
        print(f"✗ {len(errors)} 条不合规")
        for e in errors:
            print("   ", e)
        return 1
    print("✓ 结构 / currentColor / 描边 / 命名 全部合规")
    print("   （墨迹范围请再跑 node tools/icon-bbox.mjs）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
