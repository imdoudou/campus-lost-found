# -*- coding: utf-8 -*-
"""静态校验：前端各页面引用的 API 方法是否都已在 api/index.js 中定义

用法（在 docs/tests 目录下）：
    python check_frontend_api.py
"""
import os
import re
import sys

# 从脚本位置推导前端源码目录：docs/tests -> docs -> 项目根 -> frontend/src
HERE = os.path.dirname(os.path.abspath(__file__))
SRC = os.path.normpath(os.path.join(HERE, "..", "..", "frontend", "src"))

if not os.path.isdir(SRC):
    print("未找到前端源码目录：%s" % SRC)
    sys.exit(1)

api_file = os.path.join(SRC, "api", "index.js")
api_src = open(api_file, encoding="utf-8").read()

# 解析 export const xxxApi = { ... } 中的方法名
exported = {}
for m in re.finditer(r"export const (\w+)\s*=\s*\{(.*?)\n\}", api_src, re.S):
    name, body = m.group(1), m.group(2)
    methods = set(re.findall(r"^\s*(\w+)\s*[:(]", body, re.M))
    exported[name] = methods

print("api/index.js 中定义的模块与方法：")
for k, v in exported.items():
    print("  %-16s %s" % (k, ", ".join(sorted(v))))

# 找出所有 .vue 文件中的 xxxApi.method( 调用
problems = []
used = set()
for root, _, files in os.walk(SRC):
    for f in files:
        if not f.endswith(".vue"):
            continue
        path = os.path.join(root, f)
        text = open(path, encoding="utf-8").read()
        for m in re.finditer(r"\b(\w+Api)\.(\w+)\s*\(", text):
            mod, meth = m.group(1), m.group(2)
            used.add((mod, meth))
            if mod not in exported:
                problems.append("%s: 使用了未定义的模块 %s" % (os.path.relpath(path, SRC), mod))
            elif meth not in exported[mod]:
                problems.append("%s: 模块 %s 中不存在方法 %s" % (os.path.relpath(path, SRC), mod, meth))

print()
print("页面实际调用的模块方法组合：%d 个" % len(used))
print()
if problems:
    print("发现问题：")
    for p in problems:
        print("  [X] " + p)
    sys.exit(1)
else:
    print("[OK] 所有页面调用的 API 方法均已定义，无拼写或方法名不匹配问题")
