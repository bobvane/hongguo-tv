#!/usr/bin/env python3
"""从 docs/PLAN.md 当前版本行生成 TV 升级弹窗用的分条 Release Notes。"""
import pathlib
import re
import sys

tag = sys.argv[1] if len(sys.argv) > 1 else ""
out_path = pathlib.Path(sys.argv[2] if len(sys.argv) > 2 else "release-notes.md")
ver = tag.lstrip("vV")
plan = pathlib.Path("docs/PLAN.md").read_text(encoding="utf-8")

pat = re.compile(r"^\|\s*S\d+\s*\|\s*\*\*v" + re.escape(ver) + r"\*\*[：:](.*?)\s*\|", re.M)
m = pat.search(plan)
desc = m.group(1).strip() if m else ""

items = []
for part in re.split(r"(?=[①②③④⑤⑥⑦⑧⑨⑩])", desc):
    part = re.sub(r"^[①②③④⑤⑥⑦⑧⑨⑩]\s*", "", part).strip().rstrip("；;。")
    if not part:
        continue
    part = re.sub(r"`([^`]+)`", r"\1", part)
    part = re.sub(r"\*\*([^*]+)\*\*", r"\1", part)
    items.append("- " + part)

body = "## v" + ver + " 更新内容\n\n" + ("\n".join(items) if items else "- 修复与优化，详见 GitHub Release 页面。") + "\n"
out_path.write_text(body, encoding="utf-8")
print(body)
