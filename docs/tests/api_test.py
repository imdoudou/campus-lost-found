# -*- coding: utf-8 -*-
"""
校园失物招领平台 —— 接口与业务规则自动化测试
================================================

覆盖范围：
  1. 服务健康检查
  2. 用户注册 / 登录 / 参数校验
  3. 信息列表与条件筛选（类型、关键词、标签、时间区间）
  4. 隐私保护（联系方式打码、核验特征隐藏）
  5. 发布校验（标签必填等核心业务规则）
  6. 权限控制（401 / 403 / 管理员接口）
  7. 审核通过后的自动匹配、结果持久化与站内通知
  8. 核心匹配算法（分数、共同标签、可解释原因、类型隔离）
  9. 认领与线索的业务规则约束
 10. 文件上传安全（魔数校验、真实图片、未登录拦截）
 11. 数据统计与后台管理接口

用法（需先启动后端服务）：
    python api_test.py

注意：脚本会在数据库中创建少量测试数据（测试账号、测试信息、测试线索），
      如希望恢复到初始状态，重新执行 sql/init.sql 即可。
"""
import json
import os
import struct
import subprocess
import tempfile
import time
import urllib.parse
import zlib

BASE = os.environ.get("BASE_URL", "http://127.0.0.1:8080")
results = []

# ----------------------------------------------------------------------
# 测试素材：在临时目录中生成真实 PNG 与两个伪装文件
# ----------------------------------------------------------------------
AB = os.path.join(tempfile.gettempdir(), "abtest")
os.makedirs(AB, exist_ok=True)
# curl 在 Windows 上使用原生路径，统一转成正斜杠形式
AB = AB.replace("\\", "/")


def _make_png(path, w=64, h=64, color=(80, 140, 220)):
    """生成一个合法的 64x64 纯色 PNG"""
    raw = b""
    for _ in range(h):
        raw += b"\x00" + bytes(color) * w

    def chunk(typ, data):
        c = struct.pack(">I", len(data)) + typ + data
        return c + struct.pack(">I", zlib.crc32(typ + data) & 0xFFFFFFFF)

    ihdr = struct.pack(">IIBBBBB", w, h, 8, 2, 0, 0, 0)
    blob = (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr)
            + chunk(b"IDAT", zlib.compress(raw)) + chunk(b"IEND", b""))
    with open(path, "wb") as fh:
        fh.write(blob)


_make_png(os.path.join(AB, "real.png"))
# 伪装成 .png 的 PHP 脚本：扩展名与 Content-Type 都可以伪造，但文件头魔数不是 PNG
with open(os.path.join(AB, "fake.png"), "wb") as fh:
    fh.write(b"<?php system($_GET['c']); ?>" + b"A" * 200)
# 多格式文件：前 6 字节是合法的 GIF89a 头，后面紧跟 PHP 代码
with open(os.path.join(AB, "evil.jpg"), "wb") as fh:
    fh.write(b"GIF89a" + b"<?php echo 1; ?>" + b"\x00" * 50)


def call(method, path, token=None, body=None, raw=False, filefield=None):
    cmd = ["curl", "-s", "-m", "15", "-X", method, BASE + path]
    if token:
        cmd += ["-H", "Authorization: Bearer " + token]
    if filefield:
        fpath, fname = filefield
        cmd += ["-F", "file=@" + fpath + ";filename=" + fname]
    elif body is not None:
        cmd += ["-H", "Content-Type: application/json",
                "-d", json.dumps(body, ensure_ascii=False)]
    out = subprocess.run(cmd, capture_output=True, text=True,
                         encoding="utf-8", errors="replace").stdout
    if raw:
        return out
    try:
        return json.loads(out)
    except Exception:
        return {"code": -1, "msg": out[:200]}


def check(no, name, got, expect_code, extra_ok=True, detail=""):
    code = got.get("code") if isinstance(got, dict) else -1
    ok = (code == expect_code) and extra_ok
    results.append({"no": no, "name": name, "expect": expect_code, "got": code,
                    "ok": ok, "msg": got.get("msg", ""), "detail": detail})
    print("[%s] %2d. %s  期望=%s 实际=%s  %s" % (
        "PASS" if ok else "FAIL", no, name, expect_code, code,
        (got.get("msg", "") or "")[:48]))
    return ok



# ---------- 1. 健康检查 ----------
r = call("GET", "/api/probe/ping")
dbok = r.get("data", {}).get("dbOk")
check(1, "健康检查 /api/probe/ping（数据库连通）", r, 200, dbok is True,
      "dbVersion=%s java=%s" % (r.get("data", {}).get("dbVersion"), r.get("data", {}).get("java")))

# ---------- 2. 认证 ----------
TS = str(int(time.time()))[-6:]
NEWUSER = "testuser" + TS
PWD = "test123456"

r = call("POST", "/api/auth/register", body={
    "username": NEWUSER, "password": PWD, "confirmPassword": PWD,
    "realName": "测试用户", "phone": "13800138000", "email": "test@example.com"})
check(2, "注册新用户", r, 200, detail="username=%s" % NEWUSER)

r = call("POST", "/api/auth/register", body={
    "username": NEWUSER, "password": PWD, "confirmPassword": PWD, "realName": "重复"})
check(3, "重复用户名注册被拒绝", r, 400)

r = call("POST", "/api/auth/register", body={
    "username": "ab", "password": "123", "confirmPassword": "123", "realName": "x"})
check(4, "注册参数校验（用户名/密码过短）", r, 400)

r = call("POST", "/api/auth/login", body={"username": "admin", "password": "wrongpass"})
check(5, "错误密码登录被拒绝", r, 400)

r = call("POST", "/api/auth/login", body={"username": "admin", "password": "admin123"})
ADMIN = r.get("data", {}).get("token", "")
check(6, "管理员登录", r, 200, bool(ADMIN), "token长度=%d" % len(ADMIN))

r = call("POST", "/api/auth/login", body={"username": "wuzongyu", "password": "123456"})
USER = r.get("data", {}).get("token", "")
check(7, "普通用户登录", r, 200, bool(USER))

r = call("POST", "/api/auth/login", body={"username": NEWUSER, "password": PWD})
NEW = r.get("data", {}).get("token", "")
check(8, "新注册用户登录", r, 200, bool(NEW))

# ---------- 3. 列表与筛选 ----------
r = call("GET", "/api/post/list?page=1&size=5")
tot = r.get("data", {}).get("total")
check(9, "公开信息列表", r, 200, tot and tot >= 15, "total=%s" % tot)

r = call("GET", "/api/post/list?postType=LOST&page=1&size=50")
losts = r.get("data", {}).get("records", [])
alllost = all(x["postType"] == "LOST" for x in losts)
check(10, "按类型筛选（LOST）", r, 200, alllost and len(losts) > 0,
      "返回%d条, 全部为LOST=%s" % (len(losts), alllost))

r = call("GET", "/api/post/list?keyword=" + urllib.parse.quote("耳机") + "&page=1&size=20")
check(11, "按关键词搜索（耳机）", r, 200, True,
      "命中%d条" % len(r.get("data", {}).get("records", [])))

r = call("GET", "/api/post/list?tagId=1&page=1&size=20")
check(12, "按标签筛选（tagId=1 黑色）", r, 200, True,
      "命中%d条" % len(r.get("data", {}).get("records", [])))

r = call("GET", "/api/post/list?startTime=2026-10-01%2000:00:00&endTime=2026-10-09%2023:59:59&page=1&size=50")
check(13, "按时间区间筛选", r, 200, True,
      "命中%d条" % len(r.get("data", {}).get("records", [])))

# ---------- 4. 隐私保护 ----------
r = call("GET", "/api/post/detail/1")
d = r.get("data", {}) or {}
check(14, "匿名查看详情：隐私字段被隐藏或打码", r, 200,
      d.get("secretFeature") is None and d.get("ownerView") is False
      and (d.get("contact") is None or "*" in d.get("contact", "")),
      "contact=%s secretFeature=%s ownerView=%s" % (d.get("contact"), d.get("secretFeature"), d.get("ownerView")))

r = call("GET", "/api/post/detail/1", token=USER)
d = r.get("data", {}) or {}
check(15, "归属者查看详情：可见联系人与核验特征", r, 200,
      d.get("ownerView") is True and bool(d.get("contact")),
      "contact=%s ownerView=%s" % (d.get("contact"), d.get("ownerView")))

r = call("GET", "/api/post/list?page=1&size=3")
recs = r.get("data", {}).get("records", [])
masked = all(("*" in (x.get("contact") or "*")) or x.get("contact") is None for x in recs)
check(16, "列表中联系方式一律打码", r, 200, masked,
      "样例contact=%s" % [x.get("contact") for x in recs])

# ---------- 5. 发布校验 ----------
r = call("POST", "/api/post", token=NEW, body={
    "postType": "LOST", "categoryId": 2, "title": "测试物品",
    "description": "用于测试的描述内容", "place": "图书馆",
    "occurTime": "2026-10-10 10:00:00", "tagIds": []})
check(17, "发布时未选标签被拒绝（核心校验）", r, 400)

r = call("POST", "/api/post", token=NEW, body={
    "postType": "LOST", "categoryId": 2,
    "title": "自动化测试-黑色小米蓝牙耳机",
    "description": "这是一条自动化测试数据，在图书馆丢失黑色小米蓝牙耳机，充电盒有划痕并贴了贴纸。",
    "color": "黑色", "brand": "小米", "modelNo": "Redmi Buds",
    "place": "图书馆三楼自习区", "occurTime": "2026-10-08 16:00:00",
    "contact": "13800138000", "secretFeature": "充电盒内有测试标记",
    "tagIds": [1, 9, 15, 26, 27]})
NEWPOST = r.get("data")
check(18, "发布信息（携带标签）", r, 200, bool(NEWPOST), "新记录ID=%s" % NEWPOST)

r = call("GET", "/api/post/detail/%s" % NEWPOST, token=ADMIN)
st = (r.get("data") or {}).get("status")
check(19, "新发布记录初始状态为 PENDING", r, 200, st == "PENDING", "status=%s" % st)

r = call("GET", "/api/post/list?page=1&size=50")
vis = [x["id"] for x in r.get("data", {}).get("records", [])]
check(20, "待审核记录不出现在公开列表", r, 200, NEWPOST not in vis,
      "公开列表不含 %s" % NEWPOST)

# ---------- 6. 权限控制 ----------
r = call("GET", "/api/admin/users")
check(21, "未登录访问管理接口 → 401", r, 401)

r = call("GET", "/api/admin/users", token=USER)
check(22, "普通用户访问管理接口 → 403", r, 403)

r = call("GET", "/api/admin/users?page=1&size=5", token=ADMIN)
check(23, "管理员访问管理接口 → 200", r, 200, r.get("data", {}).get("total", 0) > 0)

r = call("GET", "/api/match/evaluate", token=USER)
check(24, "普通用户访问评估接口 → 403", r, 403)

r = call("GET", "/api/user/profile")
check(25, "未登录访问个人接口 → 401", r, 401)

# ---------- 7. 审核与自动匹配 ----------
r = call("PUT", "/api/post/audit", token=ADMIN, body={
    "id": NEWPOST, "status": "APPROVED", "auditOpinion": "自动化测试审核通过"})
check(26, "管理员审核通过", r, 200)

r = call("GET", "/api/post/candidates/%s" % NEWPOST)
cands = r.get("data", []) or []
check(27, "审核后该记录获得候选匹配", r, 200, len(cands) > 0,
      "候选数=%d 最高分=%s" % (len(cands), cands[0]["score"] if cands else "N/A"))

r = call("GET", "/api/post/match-history/%s" % NEWPOST)
check(28, "匹配结果已持久化到 match_record", r, 200, len(r.get("data", []) or []) > 0,
      "历史匹配%d条" % len(r.get("data", []) or []))

r = call("GET", "/api/notification/unread-count", token=NEW)
check(29, "发布者收到站内通知", r, 200, r.get("data", 0) > 0, "未读数=%s" % r.get("data"))

# ---------- 8. 匹配算法 ----------
r = call("GET", "/api/post/candidates/1")
c1 = r.get("data", []) or []
top = c1[0] if c1 else {}
check(30, "核心匹配：记录1 命中 记录10", r, 200,
      bool(top) and top.get("candidate", {}).get("id") == 10,
      "最高分记录=%s score=%s tagScore=%s textScore=%s" % (
          top.get("candidate", {}).get("id"), top.get("score"), top.get("tagScore"), top.get("textScore")))

check(31, "匹配结果含共同标签与可解释原因", r, 200,
      bool(top.get("commonTags")) and bool(top.get("reasons")),
      "commonTags=%s" % top.get("commonTags"))

same_type = [c for c in c1 if c.get("candidate", {}).get("postType") == "LOST"]
check(32, "匹配仅在 LOST 与 FOUND 之间进行", r, 200, len(same_type) == 0,
      "候选全部为FOUND=%s" % (len(same_type) == 0))

r = call("GET", "/api/match/evaluate", token=ADMIN)
ev = r.get("data", {}) or {}
check(33, "匹配效果评估运行成功", r, 200, ev.get("accuracy") == 100.0,
      "准确率=%s 精确率=%s 召回率=%s F1=%s Top3=%s" % (
          ev.get("accuracy"), ev.get("precision"), ev.get("recall"), ev.get("f1"), ev.get("top3HitRate")))

# ---------- 9. 认领业务规则 ----------
r = call("POST", "/api/claim", token=NEW, body={
    "postId": 10, "verifyDesc": "这条认领的核验描述需要超过十个字才算合法内容哦",
    "contact": "13800138000"})
print("      (普通认领尝试: code=%s msg=%s)" % (r.get("code"), r.get("msg")))

r = call("POST", "/api/claim", token=USER, body={
    "postId": 1, "verifyDesc": "试图对失物记录发起认领申请这是不合法的操作内容"})
check(34, "对失物记录（LOST）发起认领被拒绝", r, 400)

r = call("POST", "/api/claim", token=ADMIN, body={
    "postId": 20, "verifyDesc": "简短的核验"})
check(35, "认领核验描述过短被拒绝", r, 400)

# ---------- 10. 线索 ----------
r = call("POST", "/api/clue", token=NEW, body={
    "postId": 1, "content": "自动化测试：我在图书馆三楼值班室好像见过类似物品",
    "contact": "13800138000"})
CLUE = r.get("data")
check(36, "对失物记录提供线索", r, 200, bool(CLUE), "线索ID=%s" % CLUE)

r = call("GET", "/api/post/clues/1")
check(37, "线索列表可查询", r, 200, len(r.get("data", []) or []) > 0)

r = call("POST", "/api/clue", token=NEW, body={
    "postId": 10, "content": "试图对招领记录提交线索这应该被拒绝掉"})
check(38, "对招领记录（FOUND）提交线索被拒绝", r, 400)

# ---------- 11. 文件上传安全 ----------
r = call("POST", "/api/file/upload", token=NEW, filefield=(AB + "/real.png", "real.png"))
URL = (r.get("data") or {}).get("url")
check(39, "上传真实 PNG 图片成功", r, 200, bool(URL), "url=%s" % URL)

r = call("POST", "/api/file/upload", token=NEW, filefield=(AB + "/fake.png", "fake.png"))
check(40, "伪装成 PNG 的脚本被魔数校验拦截", r, 400)

r = call("POST", "/api/file/upload", token=NEW, filefield=(AB + "/evil.jpg", "evil.jpg"))
print("      (多格式文件 evil.jpg: code=%s msg=%s url=%s)" % (
    r.get("code"), r.get("msg"), (r.get("data") or {}).get("url")))

r = call("POST", "/api/file/upload", filefield=(AB + "/real.png", "real.png"))
check(41, "未登录上传被拒绝 → 401", r, 401)

if URL:
    # 静态资源为二进制内容，不能用文本方式读取，改用 HTTP 状态码与字节数校验
    # 注意：curl 为 Windows 原生版本，空设备应写 NUL 而不是 /dev/null
    stat = subprocess.run(
        ["curl", "-s", "-m", "15", "-o", "NUL",
         "-w", "%{http_code} %{size_download}", BASE + URL],
        capture_output=True, text=True, encoding="utf-8", errors="replace").stdout.split()
    http_code = int(stat[0]) if stat else 0
    size = int(stat[1]) if len(stat) > 1 else 0
    check(42, "上传后的静态资源可访问", {"code": http_code, "msg": ""}, 200, size > 0,
          "HTTP %d，返回 %d 字节" % (http_code, size))

# ---------- 12. 统计与后台 ----------
r = call("GET", "/api/admin/statistics/overview", token=ADMIN)
ov = r.get("data", {}) or {}
check(43, "统计总览", r, 200, "userCount" in ov,
      "用户=%s 信息=%s 待审=%s 匹配=%s" % (ov.get("userCount"), ov.get("postCount"),
                                        ov.get("pendingCount"), ov.get("matchCount")))

r = call("GET", "/api/admin/statistics/charts", token=ADMIN)
ch = r.get("data", {}) or {}
check(44, "统计图表数据", r, 200, len(ch) >= 5, "图表组=%s" % list(ch.keys()))

r = call("GET", "/api/tag/list?onlyEnabled=true")
check(45, "标签词表按组返回", r, 200, len(r.get("data", []) or []) >= 4,
      "分组数=%d" % len(r.get("data", []) or []))

r = call("GET", "/api/category/list")
check(46, "类别列表", r, 200, len(r.get("data", []) or []) >= 10,
      "类别数=%d" % len(r.get("data", []) or []))

r = call("GET", "/api/announcement/list?limit=5")
check(47, "公告列表", r, 200, len(r.get("data", []) or []) > 0)

r = call("GET", "/api/admin/logs?page=1&size=5", token=ADMIN)
check(48, "操作日志查询", r, 200, r.get("data", {}).get("total", 0) > 0,
      "日志数=%s" % r.get("data", {}).get("total"))

r = call("PUT", "/api/admin/users/1/status?status=0", token=ADMIN)
check(49, "管理员不能禁用自己（自我保护）", r, 400)

# ---------- 汇总 ----------
passed = sum(1 for x in results if x["ok"])
total = len(results)
print()
print("=" * 72)
print("测试汇总: %d/%d 通过" % (passed, total))
if passed < total:
    print("失败项:")
    for x in results:
        if not x["ok"]:
            print("  #%d %s  期望=%s 实际=%s msg=%s" % (x["no"], x["name"], x["expect"], x["got"], x["msg"]))

report_path = os.path.join(AB, "report.json")
json.dump({"results": results, "passed": passed, "total": total,
           "newuser": NEWUSER, "newpost": NEWPOST, "clue": CLUE},
          open(report_path, "w", encoding="utf-8"),
          ensure_ascii=False, indent=2)
print("报告已写入 %s" % report_path)
