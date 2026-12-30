# -*- coding: utf-8 -*-
"""
新增功能接口验证（Java 版与 Node 在线版通用）

覆盖本次迭代的四处改动：
    1. 用户自填标签        POST /api/tag/custom
    2. 后台待办数量         GET  /api/admin/todo-count
    3. 公告配图与跳转链接   POST /api/announcement
    4. 相应的参数校验与权限控制

用法：
    python verify_new_features.py                     # 默认 http://127.0.0.1:8080
    BASE_URL=http://127.0.0.1:3000 python verify_new_features.py

说明：脚本会自动清理自己产生的标签与公告，不污染演示数据。
"""
import json
import os
import sys
import urllib.error
import urllib.request

BASE_URL = (os.environ.get("BASE_URL") or (sys.argv[1] if len(sys.argv) > 1 else "http://127.0.0.1:8080")).rstrip("/")

PASS = 0
FAIL = 0


def call(method, path, token=None, body=None):
    data = json.dumps(body).encode("utf-8") if body is not None else None
    req = urllib.request.Request(BASE_URL + path, data=data, method=method)
    req.add_header("Content-Type", "application/json")
    if token:
        req.add_header("Authorization", "Bearer " + token)
    try:
        with urllib.request.urlopen(req, timeout=25) as resp:
            return json.loads(resp.read().decode("utf-8"))
    except urllib.error.HTTPError as e:
        return {"code": e.code, "msg": "HTTP " + str(e.code)}


def check(name, ok, detail=""):
    global PASS, FAIL
    if ok:
        PASS += 1
        print("  [PASS] %s" % name)
    else:
        FAIL += 1
        print("  [FAIL] %s  %s" % (name, detail))


def login(username, password):
    r = call("POST", "/api/auth/login", body={"username": username, "password": password})
    return (r.get("data") or {}).get("token")


print("目标服务：%s" % BASE_URL)

admin = login("admin", "admin123")
user = login("wuzongyu", "123456")
check("管理员登录", bool(admin))
check("普通用户登录", bool(user))

# ---------------------------------------------------------------- 1. 自填标签
print("\n[1] 用户自填标签")
tag_name = "藏青色"
created = call("POST", "/api/tag/custom", token=user, body={"name": tag_name, "tagGroup": "COLOR"})
check("普通用户可以新增标签", created.get("code") == 200, json.dumps(created, ensure_ascii=False)[:160])
tag_id = (created.get("data") or {}).get("id")
check("返回标签 ID 与分组", bool(tag_id) and (created.get("data") or {}).get("tagGroup") == "COLOR",
      json.dumps(created, ensure_ascii=False)[:160])

again = call("POST", "/api/tag/custom", token=user, body={"name": tag_name, "tagGroup": "COLOR"})
check("同名标签复用（幂等，不重复建档）", (again.get("data") or {}).get("id") == tag_id,
      json.dumps(again, ensure_ascii=False)[:160])

tag_list = call("GET", "/api/tag/list?onlyEnabled=true")
names = [t.get("name") for t in (tag_list.get("data") or [])]
check("新标签已进入标签库", tag_name in names)

check("空名称被拒绝", call("POST", "/api/tag/custom", token=user,
                          body={"name": "   ", "tagGroup": "COLOR"}).get("code") == 400)
check("超长名称被拒绝", call("POST", "/api/tag/custom", token=user,
                          body={"name": "长" * 21, "tagGroup": "COLOR"}).get("code") == 400)
check("非法分组被拒绝", call("POST", "/api/tag/custom", token=user,
                          body={"name": "测试分组", "tagGroup": "UNKNOWN"}).get("code") == 400)
check("未登录不能新增标签", call("POST", "/api/tag/custom",
                              body={"name": "匿名标签", "tagGroup": "COLOR"}).get("code") == 401)

# ---------------------------------------------------------------- 2. 待办数量
print("\n[2] 后台待办数量")
todo = call("GET", "/api/admin/todo-count", token=admin)
data = todo.get("data") or {}
check("管理员可读取待办数量", todo.get("code") == 200, json.dumps(todo, ensure_ascii=False)[:160])
check("字段完整（待审信息 / 待审认领 / 合计）",
      isinstance(data.get("pendingPosts"), int)
      and isinstance(data.get("pendingClaims"), int)
      and data.get("total") == data.get("pendingPosts") + data.get("pendingClaims"),
      json.dumps(data, ensure_ascii=False))
check("普通用户访问返回 403", call("GET", "/api/admin/todo-count", token=user).get("code") == 403)

# ---------------------------------------------------------------- 3. 公告配图
print("\n[3] 公告配图与跳转链接")
ann = call("POST", "/api/announcement", token=admin, body={
    "title": "__自动化测试公告__",
    "content": "用于验证公告配图与跳转链接字段，脚本结束会自动删除。",
    "imageUrl": "/uploads/demo/ad-banner.png",
    "linkUrl": "https://example.com/promo",
    "status": 1
})
check("公告可保存配图与链接", ann.get("code") == 200, json.dumps(ann, ensure_ascii=False)[:160])

page = call("GET", "/api/announcement/page?page=1&size=20", token=admin)
rows = (page.get("data") or {}).get("records") or []
mine = next((r for r in rows if r.get("title") == "__自动化测试公告__"), None)
check("列表返回 imageUrl / linkUrl", bool(mine)
      and mine.get("imageUrl") == "/uploads/demo/ad-banner.png"
      and mine.get("linkUrl") == "https://example.com/promo",
      json.dumps(mine, ensure_ascii=False)[:200] if mine else "未找到公告")

pub = call("GET", "/api/announcement/list?limit=20")
pub_rows = pub.get("data") or []
pub_mine = next((r for r in pub_rows if r.get("title") == "__自动化测试公告__"), None)
check("前台公告列表同样带配图", bool(pub_mine) and pub_mine.get("imageUrl") == "/uploads/demo/ad-banner.png")

check("非 http(s) 链接被拒绝", call("POST", "/api/announcement", token=admin, body={
    "title": "__非法链接__", "content": "x", "linkUrl": "javascript:alert(1)"
}).get("code") == 400)

if mine:
    ann_id = mine.get("id")
    # 清空配图：验证空串会写成 NULL，而不是被 updateById 忽略
    call("POST", "/api/announcement", token=admin, body={
        "id": ann_id, "title": "__自动化测试公告__", "content": "清空配图", "imageUrl": "", "linkUrl": "", "status": 1
    })
    page2 = call("GET", "/api/announcement/page?page=1&size=20", token=admin)
    rows2 = (page2.get("data") or {}).get("records") or []
    mine2 = next((r for r in rows2 if r.get("id") == ann_id), None)
    check("清空配图能真正生效", bool(mine2) and not mine2.get("imageUrl") and not mine2.get("linkUrl"),
          json.dumps(mine2, ensure_ascii=False)[:160] if mine2 else "未找到公告")
    call("DELETE", "/api/announcement/%s" % ann_id, token=admin)

# ---------------------------------------------------------------- 4. 清理
print("\n[4] 清理测试数据")
if tag_id:
    call("DELETE", "/api/tag/%s" % tag_id, token=admin)
    names2 = [t.get("name") for t in (call("GET", "/api/tag/list?onlyEnabled=true").get("data") or [])]
    check("测试标签已删除", tag_name not in names2)

print("\n测试汇总: %d/%d 通过" % (PASS, PASS + FAIL))
sys.exit(0 if FAIL == 0 else 1)
