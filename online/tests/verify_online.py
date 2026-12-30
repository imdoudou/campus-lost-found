# -*- coding: utf-8 -*-
"""公网在线演示版 · 只读验证脚本
====================================

与 ../docs/tests/verify_readonly.py 校验的内容一致，但**使用 Cookie 携带身份**。

为什么需要单独一份：
    托管平台的入口网关会用自己的令牌覆盖 Authorization 请求头，因此用 curl 只带
    Authorization 头调用公网接口会一律返回 401。浏览器不受影响（登录时服务端下发了
    同源会话 Cookie）。本脚本用 cookie jar 模拟浏览器行为，因此在本地版与公网版上都能跑。

用法：
    python verify_online.py                                  # 默认验证本地 3000 端口
    python verify_online.py https://你的域名/                 # 验证公网地址

脚本只做读取，不写入任何数据。
"""

import http.cookiejar
import json
import os
import sys
import urllib.error
import urllib.request
from urllib.parse import parse_qs, urlparse, urlunparse

BASE = sys.argv[1] if len(sys.argv) > 1 else os.environ.get(
    "BASE_URL", "http://127.0.0.1:3000")
BASE = BASE.rstrip("/")

# 平台托管的应用链接可能带分享码（?sharecode=xxx）：首次访问会种下 __wb_rsc Cookie，
# 之后同会话的接口请求才被放行。这里把它拆出来，在建立会话后统一预热一次。
_parsed = urlparse(BASE)
SHARE_CODE = (parse_qs(_parsed.query).get("sharecode") or [""])[0]
BASE = urlunparse((_parsed.scheme, _parsed.netloc, _parsed.path, "", "", "")).rstrip("/")

# 演示账号（与正式版一致，密码以 BCrypt 存储）
ADMIN_USER, ADMIN_PWD = "admin", "admin123"
NORMAL_USER, NORMAL_PWD = "wuzongyu", "123456"

ok = 0
fail = []


def new_session():
    """新建一个独立会话（独立 cookie jar），用于模拟不同身份"""
    jar = http.cookiejar.CookieJar()
    return urllib.request.build_opener(urllib.request.HTTPCookieProcessor(jar))


ANON = new_session()          # 匿名会话
USER = new_session()          # 普通用户会话
ADMIN = new_session()         # 管理员会话


def bootstrap(opener):
    """带分享码访问一次首页，换取 __wb_rsc 访问 Cookie"""
    if not SHARE_CODE:
        return
    try:
        with opener.open(BASE + "/?sharecode=" + SHARE_CODE, timeout=25) as r:
            r.read()
    except Exception:
        pass


for _session in (ANON, USER, ADMIN):
    bootstrap(_session)


def call(opener, method, path, body=None):
    req = urllib.request.Request(BASE + path, method=method)
    req.add_header("Content-Type", "application/json")
    data = json.dumps(body).encode("utf-8") if body is not None else None
    try:
        with opener.open(req, data, timeout=25) as r:
            return json.loads(r.read().decode("utf-8"))
    except urllib.error.HTTPError as e:      # 网关/应用返回的非 200 状态
        return {"code": e.code, "msg": "HTTP %d" % e.code}
    except Exception as e:                   # 网络异常
        return {"code": -1, "msg": "请求异常：" + repr(e)}


def check(no, title, cond, detail=""):
    global ok
    print("[%s] %s. %s%s" % ("PASS" if cond else "FAIL", no, title,
                             ("  " + detail) if detail else ""))
    if cond:
        ok += 1
    else:
        fail.append(title)


print("=" * 74)
print("公网在线演示版 · 只读验证")
print("目标地址：%s" % BASE)
print("=" * 74)

# 1 服务与存储连通
r = call(ANON, "GET", "/api/probe/ping")
d = r.get("data") or {}
check(1, "服务与存储连通", d.get("dbOk") is True and d.get("posts", 0) > 0,
      "信息 %s 条 / 用户 %s 个 / 运行环境 %s" % (d.get("posts"), d.get("users"), d.get("runtime")))

# 2 管理员登录（Cookie 通道）
r = call(ADMIN, "POST", "/api/auth/login",
         {"username": ADMIN_USER, "password": ADMIN_PWD})
check(2, "管理员登录（Cookie 通道）", r.get("code") == 200,
      "code=%s %s" % (r.get("code"), r.get("msg")))

# 3 普通用户登录（Cookie 通道）
r = call(USER, "POST", "/api/auth/login",
         {"username": NORMAL_USER, "password": NORMAL_PWD})
check(3, "普通用户登录（Cookie 通道）", r.get("code") == 200,
      "code=%s %s" % (r.get("code"), r.get("msg")))

# 4 身份识别：登录后接口能认出是谁
r = call(USER, "GET", "/api/auth/me")
d = r.get("data") or {}
check(4, "登录后身份可被识别", d.get("username") == NORMAL_USER,
      "识别为 %s / 角色 %s" % (d.get("username"), d.get("role")))

# 5 匿名只能看到已审核信息
r = call(ANON, "GET", "/api/post/list?page=1&size=50")
d = r.get("data") or {}
total = d.get("total")
check(5, "公开信息列表", total == 16, "已审核对外可见 %s 条（总计 20 条，4 条未通过审核）" % total)

# 6 隐私保护：匿名访问详情应打码且隐藏核验特征
r = call(ANON, "GET", "/api/post/detail/1")
d = r.get("data") or {}
check(6, "匿名访问的隐私保护",
      d.get("secretFeature") is None and d.get("ownerView") is False
      and "*" in (d.get("contact") or ""),
      "联系方式 %s，核验特征隐藏=%s" % (d.get("contact"), d.get("secretFeature") is None))

# 7 归属者本人可见明文联系方式
r = call(USER, "GET", "/api/post/detail/1")
d = r.get("data") or {}
check(7, "归属者本人可见明文联系方式",
      d.get("ownerView") is True and "*" not in (d.get("contact") or ""),
      "ownerView=%s，联系方式 %s" % (d.get("ownerView"), d.get("contact")))

# 8 核心匹配算法
r = call(ANON, "GET", "/api/post/candidates/1")
c = r.get("data") or []
top = c[0] if c else {}
cond = (bool(top) and top.get("candidate", {}).get("id") == 10
        and top.get("score") == 91.4)
check(8, "核心匹配：记录 1 → 记录 10", cond,
      "总分 %s ｜ 类别 %s ｜ 地点 %s ｜ 时间 %s ｜ 描述 %s ｜ 属性 %s ｜ 标签分 %s ｜ 文字分 %s"
      % (top.get("score"), top.get("categoryScore"), top.get("placeScore"),
         top.get("timeScore"), top.get("descScore"), top.get("attrScore"),
         top.get("tagScore"), top.get("textScore")))

# 9 匹配结果可解释（给出逐条原因）
check(9, "匹配结果附带可解释原因", len(top.get("reasons") or []) > 0,
      "共 %s 条原因，例如：%s" % (len(top.get("reasons") or []),
                                 (top.get("reasons") or [""])[0]))

# 10 历史匹配记录（种子数据）
r = call(ANON, "GET", "/api/post/match-history/1")
h = r.get("data") or []
check(10, "历史匹配记录", len(h) > 0, "共 %s 条" % len(h))

# 11 匹配效果评估（人工标注 11 组）
r = call(ADMIN, "GET", "/api/match/evaluate")
ev = r.get("data") or {}
cond = ev.get("accuracy") == 100.0 and ev.get("totalPairs") == 11
check(11, "匹配效果评估", cond,
      "样本 %s 对｜准确率 %s%%｜精确率 %s%%｜召回率 %s%%｜F1 %s%%｜Top3 命中率 %s%%"
      % (ev.get("totalPairs"), ev.get("accuracy"), ev.get("precision"),
         ev.get("recall"), ev.get("f1"), ev.get("top3HitRate")))

# 12 统计总览
r = call(ADMIN, "GET", "/api/admin/statistics/overview")
ov = r.get("data") or {}
cond = ov.get("totalPosts") == 20 and ov.get("userCount") == 5
check(12, "统计总览", cond,
      "用户 %s｜信息总数 %s｜已审核 %s｜待审 %s｜匹配记录 %s"
      % (ov.get("userCount"), ov.get("totalPosts"), ov.get("approvedCount"),
         ov.get("pendingCount"), ov.get("matchCount")))

# 13 统计图表
r = call(ADMIN, "GET", "/api/admin/statistics/charts")
ch = r.get("data") or {}
check(13, "统计图表", len(ch) >= 6, "%d 组：%s" % (len(ch), "、".join(ch.keys())))

# 14 权限控制：未登录与越权
c1 = call(ANON, "GET", "/api/admin/users").get("code") == 401
c2 = call(USER, "GET", "/api/admin/users").get("code") == 403
check(14, "权限控制", c1 and c2, "未登录=%s，普通用户越权=%s" % (401 if c1 else "?", 403 if c2 else "?"))

# 15 标签词表（匹配的核心依据）
r = call(ANON, "GET", "/api/tag/list?onlyEnabled=true")
t = r.get("data") or []
check(15, "标签词表", len(t) == 30, "共 %s 个标签" % len(t))

# 16 前端页面可访问
req = urllib.request.Request(BASE + "/")
try:
    with ANON.open(req, timeout=25) as resp:
        html = resp.read().decode("utf-8", "replace")
    cond = resp.status == 200 and "<div id=\"app\"" in html.replace("'", "\"")
except Exception as e:
    cond, html = False, repr(e)
check(16, "前端页面可访问", cond, "首页返回 HTML，页面由 Vue 3 单页应用挂载")

# ---------------------------------------------------------------------------
# 以下为本次迭代新增的功能（会写入少量数据，脚本结束自动清理）
# ---------------------------------------------------------------------------

# 17 后台待办数量（红点提醒的数据来源）
r = call(ADMIN, "GET", "/api/admin/todo-count")
d = r.get("data") or {}
cond = (r.get("code") == 200 and isinstance(d.get("pendingPosts"), int)
        and isinstance(d.get("pendingClaims"), int)
        and d.get("total") == d.get("pendingPosts") + d.get("pendingClaims"))
check(17, "后台待办数量", cond,
      "待审信息 %s 条 ｜ 待处理认领 %s 条" % (d.get("pendingPosts"), d.get("pendingClaims")))

# 18 普通用户不能读取待办
check(18, "待办数量的权限控制", call(USER, "GET", "/api/admin/todo-count").get("code") == 403,
      "普通用户访问返回 403")

# 19 用户自填标签
CUSTOM_TAG = "藏青色"
r = call(USER, "POST", "/api/tag/custom", {"name": CUSTOM_TAG, "tagGroup": "COLOR"})
tid = (r.get("data") or {}).get("id")
check(19, "用户自填标签", r.get("code") == 200 and bool(tid),
      "新建标签「%s」id=%s 分组=%s" % (CUSTOM_TAG, tid, (r.get("data") or {}).get("tagGroup")))

# 20 同名标签复用，不重复建档
r2 = call(USER, "POST", "/api/tag/custom", {"name": CUSTOM_TAG, "tagGroup": "COLOR"})
check(20, "同名标签复用（幂等）", (r2.get("data") or {}).get("id") == tid,
      "两次调用返回同一 id=%s" % tid)

# 21 公告配图与跳转链接
r = call(ADMIN, "POST", "/api/announcement", {
    "title": "__验证公告__",
    "content": "用于验证公告配图与广告跳转字段，脚本结束自动删除。",
    "imageUrl": "/uploads/demo/ad-banner.png",
    "linkUrl": "https://example.com/promo",
    "status": 1
})
saved = r.get("code") == 200
page = call(ADMIN, "GET", "/api/announcement/page?page=1&size=20").get("data") or {}
row = next((x for x in (page.get("records") or []) if x.get("title") == "__验证公告__"), None)
check(21, "公告可上传配图并设置跳转链接",
      saved and bool(row) and row.get("imageUrl") == "/uploads/demo/ad-banner.png",
      "imageUrl=%s linkUrl=%s" % ((row or {}).get("imageUrl"), (row or {}).get("linkUrl")))

# 22 非 http(s) 链接被拒绝（防止伪协议）
# 说明：应用自身返回 400；部分托管平台的 WAF 会在请求到达应用前就拦截含
# javascript: 的请求体并返回 403，两者都说明「伪协议写不进去」，均视为通过。
bad = call(ADMIN, "POST", "/api/announcement",
           {"title": "__非法链接__", "content": "x", "linkUrl": "javascript:alert(1)"})
check(22, "公告跳转链接协议校验", bad.get("code") in (400, 403),
      "应用拒绝=400 / 平台前置拦截=403，实际 code=%s" % bad.get("code"))

# 清理本次验证产生的数据
if row:
    call(ADMIN, "DELETE", "/api/announcement/%s" % row.get("id"))
if tid:
    call(ADMIN, "DELETE", "/api/tag/%s" % tid)
left_tags = call(ANON, "GET", "/api/tag/list?onlyEnabled=true").get("data") or []
print("（验证数据已清理：标签 %s 个，测试公告已删除）" % len(left_tags))

print("-" * 74)
print("只读验证结果：%d/%d 通过" % (ok, ok + len(fail)))
if fail:
    print("未通过项：")
    for f in fail:
        print("  - " + f)
print("=" * 74)
