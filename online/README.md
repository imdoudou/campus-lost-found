# 校园失物招领平台 · 公网在线演示版

本目录是同一套系统的**在线可访问版本**，用于把作业成果以链接形式分享给老师与同学
（本地正式版为 `../backend` + `../frontend`，架构是 Spring Boot 3.5 + MySQL 8 的前后端分离，
两者**接口路径、请求响应结构、业务规则与匹配算法完全一致**）。

## 为什么需要这个版本

正式版的后端是 Java + MySQL：Java 项目需要 JVM 与 Maven 构建、MySQL 是独立服务进程，
而公网部署沙箱只提供「**一个 HTTP 端口**」，既没有 JVM 也没有数据库服务。
因此这里把后端用 Node.js 重写、把存储改为项目内的 JSON 文件，
再把 Vue 前端构建产物一起交给同一个端口，从而实现「一个链接，任何人可打开」。

## 与正式版的一致性如何保证

不是「照着文档重写」，而是**逐文件对照移植 + 交叉验证**：

| 验证项 | 方法 | 结果 |
| --- | --- | --- |
| 匹配算法 | `tests/verify_algorithm.js` 把本版分数与运行中的 Java 服务返回值逐项比对 | 23/23 一致，含分项分、共同标签、**逐条可解释原因的文案**与候选排序 |
| 接口与业务规则 | 直接复用正式版的测试脚本 `../docs/tests/api_test.py` | 49/49 通过 |
| 只读回归 | 直接复用 `../docs/tests/verify_readonly.py` | 12/12 通过 |
| 前端 | 复用的就是 `../frontend/src` 构建产物，未改一行 | 44 处 API 调用全部有对应实现 |

其中核心样例"记录 1 → 记录 10"的匹配结果两版完全相同：

```
总分 91.4 ｜ 类别 100 ｜ 地点 100 ｜ 时间 100 ｜ 描述 56.98 ｜ 属性 100
文字关键词 28.3  标签相似度 100.0
```

## 目录结构

```
online/
├── server.js                  # 单端口服务入口：静态页面 + /api + /uploads
├── package.json
├── public/                    # 前端构建产物（由 ../frontend 构建后复制而来）
├── src/
│   ├── config.js              # 运行配置（端口、上传限制、匹配权重与阈值）
│   ├── store.js               # 轻量存储层：JSON 文件 + 原子落盘
│   ├── util.js                # 统一响应体、业务异常、字段校验
│   ├── auth.js                # BCrypt 密码 + JWT + 权限拦截
│   ├── algorithm.js           # ★ 匹配算法（与 Java 版逐条对齐）
│   ├── routes.js              # 全部 REST 路由
│   ├── seed_data.json         # 种子数据（由 MySQL 版导出，含 11 组人工标注）
│   └── services/              # 业务服务：用户/信息/匹配/认领/线索/通知/统计/文件...
├── tests/verify_algorithm.js  # 算法一致性验证脚本
├── data/db.json               # 运行期数据（首次启动自动生成）
└── uploads/                   # 上传的图片（按 yyyy/MM 分目录）
```

## 本地运行

```bash
cd online
npm install
npm start          # 默认监听 3000，可用 PORT 指定
```

打开 <http://127.0.0.1:3000>，演示账号与正式版相同：

| 账号 | 密码 | 说明 |
| --- | --- | --- |
| `admin` | `admin123` | 管理员：信息审核、数据统计、匹配效果评估 |
| `wuzongyu` | `123456` | 普通用户 |
| `wenwenjie` / `caishenqi` / `xiexinbo` | `123456` | 普通用户 |

所有初始密码均由 BCrypt 哈希后存储，数据库中不保存明文（见 `../sql/init.sql`）。

## 验证脚本

```bash
# 算法与 Java 版逐项比对（需本地正式版运行在 8080）
node tests/verify_algorithm.js

# 接口与业务规则（复用正式版测试脚本）
BASE_URL=http://127.0.0.1:3000 python ../docs/tests/api_test.py
BASE_URL=http://127.0.0.1:3000 python ../docs/tests/verify_readonly.py
BASE_URL=http://127.0.0.1:3000 python ../docs/tests/verify_new_features.py

# 公网/本机均可用的 Cookie 通道验证（22 项，含自填标签与公告广告图）
python tests/verify_online.py https://campus-lost-found-90701.app.workbuddy.host
```

> 公网环境下不要用只带 `Authorization` 头的 curl 调接口，网关会覆盖该请求头；
> 用浏览器或 `verify_online.py`（Cookie 通道）才可靠。

## 与正式版的差异（如实说明）

| 项目 | 正式版 | 在线演示版 |
| --- | --- | --- |
| 后端 | Spring Boot 3.5（Java 17+） | Node.js + Express |
| 存储 | MySQL 8（13 张表，InnoDB、事务、外键约束） | 项目内 JSON 文件（单进程内存 + 整文件落盘） |
| 事务 | Spring `@Transactional` | 顺序写入 + 原子重命名；不含跨行回滚 |
| 并发 | 数据库连接池 + 行级锁 | 单进程单线程 |
| 分页/筛选 | SQL 完成（`LIMIT`、`EXISTS`、`LIKE`） | 内存筛选 |
| 接口契约 | — | **完全一致** |
| 匹配算法 | — | **完全一致（含文案）** |

也就是说：**在线版是为了"能被别人打开"而做的部署形态，功能与算法与正式版等价；
课程要求的 B/S 架构、MySQL 数据库设计、事务与约束等实现，仍以正式版为准。**

在线版的数据在服务重启后会回到初始状态（种子数据），上传的图片同样不保证长期保留——
这是演示环境的定位使然，不影响功能演示。

## 在线部署时遇到的一个平台限制（已解决，值得记录）

把服务部署到公网沙箱后发现一个隐蔽问题：**能登录成功，但登录之后的每个请求都返回 401**。

排查过程与结论如下（`/api/probe/echo` 这个诊断接口就是为排查它而保留的）：

1. 用本地默认密钥给线上的令牌重新验签 → **通过**，说明令牌本身合法、密钥一致；
2. 查看应用实际收到的请求 → `Authorization` 头**确实存在**，但内容是 **380 字符的另一个令牌**，
   而客户端发出的是 184 字符。解码后可见载荷里写着 `iss: cloudstudio.net`、
   `space: <本应用沙箱 ID>`——即**平台入口网关会用自己的令牌覆盖掉 `Authorization` 头**。
3. 由于应用原本"只取第一个令牌"，这个无法校验的网关令牌会把真实令牌遮蔽，
   于是所有需要登录的接口都被判为未登录。

解决办法有两点，都在 `src/auth.js` 内：

- **登录时同时下发同源会话 Cookie**（`clf_token`，HttpOnly + SameSite=Lax）。
  浏览器对同源请求会自动携带，这条通道不受网关影响。
- **不再只取一个令牌，而是把所有可能来源逐个尝试验签**，任一通过即认定身份
  （顺序：`Authorization` → `token`/`x-auth-token` 请求头 → Cookie → 查询参数 `_t`）。
  即使某个来源被网关覆盖成无效值，其余来源仍能让身份识别成功。

由此带来一个使用上的注意点：**在这个公网环境里，用 `curl` 之类的工具只带
`Authorization` 头调用接口会失败**，必须像浏览器一样使用 Cookie。
因此上面两个回归脚本（`api_test.py`、`verify_readonly.py`）在**本地版本**上跑才是完整有效的；
在公网地址上验证请用浏览器直接操作。

## 演示数据重置

在线环境是多人共用的，演示前若想恢复到初始状态，管理员可调用：

```
POST /api/admin/reset      # 需管理员身份（浏览器登录后调用即可）
```

它会把存储恢复成 `src/seed_data.json` 的初始内容（用户、信息、标签、人工标注、统计全部复位）。
