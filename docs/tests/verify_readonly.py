# -*- coding: utf-8 -*-
"""只读回归验证：不写入任何数据，用于确认数据重置后系统状态正常

默认校验本地正式版（Spring Boot + MySQL，8080）；
可用环境变量 BASE_URL 指向其它实现，例如在线演示版：
    BASE_URL=http://127.0.0.1:3000 python verify_readonly.py
"""
import json
import os
import subprocess

BASE = os.environ.get("BASE_URL", "http://127.0.0.1:8080")


def get(path, token=None):
    cmd = ["curl", "-s", "-m", "15", BASE + path]
    if token:
        cmd += ["-H", "Authorization: Bearer " + token]
    out = subprocess.run(cmd, capture_output=True, text=True,
                         encoding="utf-8", errors="replace").stdout
    try:
        return json.loads(out)
    except Exception:
        return {"code": -1, "msg": out[:200]}


def post(path, body):
    out = subprocess.run(["curl", "-s", "-m", "15", "-X", "POST", BASE + path,
                          "-H", "Content-Type: application/json",
                          "-d", json.dumps(body, ensure_ascii=False)],
                         capture_output=True, text=True, encoding="utf-8").stdout
    return json.loads(out)


ok = 0
fail = []
print("=" * 72)
print("只读回归验证（数据库重置后）")
print("=" * 72)

# 1 健康
r = get("/api/probe/ping")
cond = r.get("data", {}).get("dbOk") is True
print("[%s] 1. 服务与数据库连通" % ("PASS" if cond else "FAIL"))
ok += cond
if not cond:
    fail.append("健康检查")

# 2 登录
r = post("/api/auth/login", {"username": "admin", "password": "admin123"})
ADMIN = r.get("data", {}).get("token", "")
cond = bool(ADMIN)
print("[%s] 2. 管理员登录" % ("PASS" if cond else "FAIL"))
ok += cond

r = post("/api/auth/login", {"username": "wuzongyu", "password": "123456"})
USER = r.get("data", {}).get("token", "")

# 3 公开列表（种子数据共 20 条记录，其中 16 条为已审核状态，对外可见）
r = get("/api/post/list?page=1&size=50")
tot = r.get("data", {}).get("total")
cond = tot == 16
print("[%s] 3. 公开信息列表（预期 16 条已审核记录，实际 %s）" % ("PASS" if cond else "FAIL", tot))
ok += cond
if not cond:
    fail.append("公开列表 total=%s" % tot)

# 4 隐私
r = get("/api/post/detail/1")
d = r.get("data", {})
cond = d.get("secretFeature") is None and d.get("ownerView") is False and "*" in (d.get("contact") or "")
print("[%s] 4. 匿名详情：联系方式打码=%s，核验特征隐藏=%s" % (
    "PASS" if cond else "FAIL", d.get("contact"), d.get("secretFeature") is None))
ok += cond
if not cond:
    fail.append("隐私保护")

r = get("/api/post/detail/1", USER)
d = r.get("data", {})
cond = d.get("ownerView") is True and "*" not in (d.get("contact") or "")
print("[%s] 5. 归属者详情：可见明文联系方式=%s" % ("PASS" if cond else "FAIL", d.get("contact")))
ok += cond

# 6 核心匹配
r = get("/api/post/candidates/1")
c = r.get("data") or []
top = c[0] if c else {}
cond = bool(top) and top.get("candidate", {}).get("id") == 10 and top.get("score") == 91.4
print("[%s] 6. 核心匹配：记录1 -> 记录10，总分 %s，标签分 %s，文字分 %s" % (
    "PASS" if cond else "FAIL", top.get("score"), top.get("tagScore"), top.get("textScore")))
ok += cond
if not cond:
    fail.append("核心匹配")

# 7 历史匹配（种子数据）
r = get("/api/post/match-history/1")
h = r.get("data") or []
cond = len(h) > 0
print("[%s] 7. 历史匹配记录（种子数据已生效，共 %d 条）" % ("PASS" if cond else "FAIL", len(h)))
ok += cond
if not cond:
    fail.append("历史匹配种子数据")

# 8 评估
r = get("/api/match/evaluate", ADMIN)
ev = r.get("data", {})
cond = ev.get("accuracy") == 100.0 and ev.get("totalPairs") == 11
print("[%s] 8. 匹配效果评估：样本 %s 对，准确率 %s%%，精确率 %s%%，召回率 %s%%，F1 %s%%" % (
    "PASS" if cond else "FAIL", ev.get("totalPairs"), ev.get("accuracy"),
    ev.get("precision"), ev.get("recall"), ev.get("f1")))
ok += cond
if not cond:
    fail.append("匹配评估")

# 9 统计
r = get("/api/admin/statistics/overview", ADMIN)
ov = r.get("data", {})
cond = ov.get("matchCount", 0) > 0 and ov.get("totalPosts") == 20
print("[%s] 9. 统计总览：用户 %s，信息总数 %s，已审核 %s，待审 %s，匹配记录 %s" % (
    "PASS" if cond else "FAIL", ov.get("userCount"), ov.get("totalPosts"),
    ov.get("approvedCount"), ov.get("pendingCount"), ov.get("matchCount")))
ok += cond
if not cond:
    fail.append("统计总览")

r = get("/api/admin/statistics/charts", ADMIN)
ch = r.get("data", {}) or {}
cond = len(ch) >= 6
print("[%s] 10. 统计图表：%d 组（%s）" % ("PASS" if cond else "FAIL", len(ch), "、".join(ch.keys())))
ok += cond
if not cond:
    fail.append("统计图表")

# 11 权限
r = get("/api/admin/users")
c1 = r.get("code") == 401
r = get("/api/admin/users", USER)
c2 = r.get("code") == 403
print("[%s] 11. 权限控制：未登录=%s，普通用户越权=%s" % (
    "PASS" if (c1 and c2) else "FAIL", r.get("code") if False else (401 if c1 else "?"),
    403 if c2 else "?"))
ok += (c1 and c2)

# 12 标签与类别
r = get("/api/tag/list")
cond = len(r.get("data") or []) >= 4
print("[%s] 12. 标签词表分组数 %d" % ("PASS" if cond else "FAIL", len(r.get("data") or [])))
ok += cond

print()
print("-" * 72)
print("只读回归验证：%d/12 通过" % ok)
if fail:
    print("未通过项：" + "、".join(fail))
