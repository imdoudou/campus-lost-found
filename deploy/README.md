# 部署上线手册

本文档说明如何把这套「校园失物招领平台」部署到一台真实的服务器上。

> 一句话总结：**上线时只改变量，不改代码**。
> 数据库地址、账号口令、JWT 密钥、上传目录、端口、日志位置全部由环境变量注入，
> 代码里没有任何硬编码的服务器信息。

---

## 一、部署前必须知道的 5 个接口

部署完成后，这几个地址用于自检与运维监控：

| 接口 | 用途 | 返回 |
| --- | --- | --- |
| `GET /api/probe/health` | 存活探针（liveness），不查数据库 | 恒 `200`，含环境名、版本、运行时长、堆内存 |
| `GET /api/probe/ready` | 就绪探针（readiness），实际连一次数据库 | 正常 `200`，数据库不通 `503` |
| `GET /api/probe/ping` | 环境自检，人工核对用 | 数据库产品/版本、连接串（已隐去口令） |
| `GET /uploads/**` | 上传图片访问 | 图片二进制 |
| `POST /api/auth/login` | 登录（用于部署后冒烟测试） | 令牌 |

三个探针都不需要登录，且**不返回任何口令、密钥**，可以安全地对公网开放。

健康检查怎么配：

- Nginx：`location = /api/probe/health { proxy_pass http://campus_api; access_log off; }`（示例配置里已包含）
- Docker：镜像内已内置 `HEALTHCHECK`，`docker ps` 能看到 `healthy`
- 云平台 / K8s：liveness 用 `/api/probe/health`，readiness 用 `/api/probe/ready`
- 外部监控（UptimeRobot 等）：监控 `/api/probe/ready`，能同时覆盖"进程挂了"和"数据库挂了"

---

## 二、部署前准备

1. **数据库**：MySQL 8.x（本地或云数据库均可）
2. **后端**：JDK 17 或以上（本项目按 17 编译，21/25 都能跑）
3. **前端**：Node.js 18+（仅构建时需要，运行时只要静态文件）
4. **初始化数据库**：

```bash
mysql -h <数据库地址> -u root -p < sql/init.sql
```

`sql/init.sql` 会创建 `campus_lost_found` 库、13 张表、索引、初始账号与演示数据。
脚本开头有 `DROP TABLE IF EXISTS`，**重复执行会清空数据**，生产环境请只跑一次。

5. **建一个专用数据库账号**（不要用 root 跑业务）：

```sql
CREATE USER 'clf_app'@'%' IDENTIFIED BY '你的强口令';
GRANT SELECT, INSERT, UPDATE, DELETE ON campus_lost_found.* TO 'clf_app'@'%';
FLUSH PRIVILEGES;
```

6. **生成 JWT 密钥**：

```bash
openssl rand -base64 48
```

---

## 三、方式一：物理机直接跑 jar（最简单，适合课程展示）

### Windows 服务器

```bat
cd backend
mvn clean package -DskipTests

copy deploy\.env.example deploy\.env
notepad deploy\.env          :: 改完所有 change-me
double-click deploy\start-prod.bat
```

### Linux 服务器

```bash
cd backend && mvn clean package -DskipTests

cp deploy/.env.example deploy/.env
vi deploy/.env               # 改完所有 change-me

export $(grep -v '^#' deploy/.env | xargs)
java -jar backend/target/campus-lost-found.jar
```

前端：

```bash
cd frontend
npm ci
npm run build                # 产物在 frontend/dist
```

把 `frontend/dist` 丢给 Nginx 的 `root` 目录，并用 `deploy/nginx.conf.example` 做反向代理。

**常驻运行**建议用 systemd（Linux）或 nssm/WinSW（Windows），不要用 `nohup` 裸跑：

```ini
# /etc/systemd/system/campus-lost-found.service
[Unit]
Description=Campus Lost and Found
After=network.target

[Service]
User=clf
WorkingDirectory=/opt/campus-lost-found
EnvironmentFile=/opt/campus-lost-found/deploy/.env
ExecStart=/usr/bin/java -XX:MaxRAMPercentage=75 -jar /opt/campus-lost-found/backend/target/campus-lost-found.jar
Restart=always
RestartSec=5

[Install]
WantedBy=multi-user.target
```

```bash
systemctl daemon-reload && systemctl enable --now campus-lost-found
journalctl -u campus-lost-found -f
```

---

## 四、方式二：Docker Compose（推荐，一条命令起全套）

```bash
cp deploy/.env.example deploy/.env
vi deploy/.env                       # 必改：DB_PASSWORD / MYSQL_ROOT_PASSWORD / JWT_SECRET

cd frontend && npm ci && npm run build && cd ..

docker compose -f deploy/docker-compose.yml up -d --build
docker compose -f deploy/docker-compose.yml ps      # 等 backend 变成 healthy
```

访问 `http://服务器IP/`，自检 `http://服务器IP/api/probe/health`。

编排里已经处理好的几件事：

- MySQL 首次启动自动执行 `sql/init.sql`（数据卷为空时才执行）
- 后端等 MySQL healthy 后才启动，避免启动即报连接失败
- 图片目录 `uploads` 与日志目录 `logs` 挂在具名卷上，**重新部署不丢图**
- 数据库端口默认不对公网暴露，需要外部连接时再打开 compose 里的注释
- 后端容器以非 root 用户运行，时区固定 `Asia/Shanghai`

常用运维命令：

```bash
docker compose -f deploy/docker-compose.yml logs -f backend
docker compose -f deploy/docker-compose.yml restart backend
docker compose -f deploy/docker-compose.yml down          # 停止（数据保留在卷里）
docker compose -f deploy/docker-compose.yml down -v       # 连数据一起删，慎用
```

---

## 五、方式三：前后端分域部署（前端 CDN / 后端独立域名）

默认按同域部署设计（前端 `/api` 由 Nginx 反代），此时**不用改任何前端代码**。

如果前端和后端不同域名（例如前端 `www.example.com`、后端 `api.example.com`），
构建前端时注入接口地址即可：

```bash
cd frontend
echo "VITE_API_BASE_URL=https://api.example.com/api" > .env.production
npm run build
```

后端已经允许跨域（`WebMvcConfig` 中 `allowedOriginPatterns("*")` + `allowCredentials`），
另外 `server.forward-headers-strategy: native` 保证后端能拿到真实客户端 IP。

> 图片地址也会自动跟随接口域名（`frontend/src/utils/file.js` 的 `resolveFileUrl`），
> 不会出现"接口通了但图片 404"。

上 HTTPS 时，在 Nginx 里加证书、把 80 端口 301 到 443，并在 443 server 块里重复
`/api/` 与 `/uploads/` 的 `location` 即可。

---

## 六、环境变量总表

| 变量 | 必填 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `SPRING_PROFILES_ACTIVE` | 是 | `dev` | 服务器上必须为 `prod` |
| `DB_HOST` | **是**(prod) | `127.0.0.1` | 数据库地址 |
| `DB_PORT` | 否 | `3306` | 数据库端口 |
| `DB_NAME` | **是**(prod) | `campus_lost_found` | 库名 |
| `DB_USERNAME` | **是**(prod) | `root` | 数据库账号 |
| `DB_PASSWORD` | **是**(prod) | 本地开发值 | 数据库口令 |
| `DB_USE_SSL` | 否 | `false` | 云数据库强制 SSL 时设 `true` |
| `DB_POOL_MAX` / `DB_POOL_MIN` | 否 | `20` / `5` | 连接池上限/下限 |
| `JWT_SECRET` | **是**(prod) | 无 | 签名密钥，缺失则启动失败 |
| `JWT_EXPIRE` | 否 | `604800000` | 令牌有效期（毫秒） |
| `SERVER_PORT` | 否 | `8080` | 后端端口 |
| `UPLOAD_DIR` | 否 | `./uploads`（prod 为 `/data/...`） | 图片存储目录 |
| `UPLOAD_MAX_FILE` / `UPLOAD_MAX_REQUEST` | 否 | `5MB` / `20MB` | 上传大小限制 |
| `LOG_FILE` | 否 | `./logs/...log` | 日志文件路径 |
| `DEPLOY_ENV` | 否 | `local` | 环境标识，仅用于探针回显 |
| `APP_VERSION` | 否 | `1.0.0` | 版本号，仅用于探针回显 |

> **prod 配置故意不给数据库账号和 JWT 密钥设默认值。**
> 少配一个就会启动失败并报错，这样能避免"拿开发密码上线"这种事故。

`VITE_API_BASE_URL` 是前端构建期变量，不属于上表（见第五节）。

---

## 七、上线检查清单

按顺序打勾，能挡住 90% 的部署问题：

- [ ] `sql/init.sql` 已在目标库执行，13 张表都在
- [ ] 业务账号 `clf_app` 已建，且只有增删改查权限（不含 `DROP`）
- [ ] `deploy/.env` 里所有 `change-me` 都改成真实值
- [ ] `JWT_SECRET` 是随机串，不是示例值
- [ ] `frontend/dist` 已重新构建（改了 `VITE_API_BASE_URL` 必须重构建）
- [ ] Nginx `client_max_body_size` ≥ 后端 `UPLOAD_MAX_REQUEST`（否则上传报 413）
- [ ] `GET /api/probe/health` 返回 `200 UP`
- [ ] `GET /api/probe/ready` 返回 `200` 且 `db=UP`
- [ ] 用管理员账号登录一次，后台「数据统计」图表能出数
- [ ] 上传一张图片，能在详情页正常显示
- [ ] **改掉演示账号的默认口令**（`admin/admin123`、普通用户 `123456`）
- [ ] `uploads` 目录有备份策略（图片不在数据库里，丢了不可恢复）
- [ ] 日志目录有磁盘水位告警（按 20MB×14 份滚动，上限约 500MB）

---

## 八、常见故障

| 现象 | 原因 | 处理 |
| --- | --- | --- |
| 启动即退出，日志报 `Could not resolve placeholder 'DB_PASSWORD'` | prod 下缺环境变量 | 补 `deploy/.env` 或 export |
| `/api/probe/ready` 返回 503 | 数据库连不上/账号权限不足 | 用同参数 `mysql -h -u -p` 手动验证 |
| 页面能打开但接口全 404 | Nginx 没配 `/api/` 反代，或 `proxy_pass` 多了斜杠 | 用 `deploy/nginx.conf.example` 对照 |
| 上传报 413 | Nginx `client_max_body_size` 太小 | 调到与 `UPLOAD_MAX_REQUEST` 一致 |
| 上传成功但图片 404 | `UPLOAD_DIR` 与 Nginx/卷挂载路径不一致 | 统一为同一路径，检查容器卷 |
| 登录成功但之后请求 401 | 令牌没带上（跨域丢 Cookie / 反向代理丢了 `Authorization`） | 保持同域部署；或用 `VITE_API_BASE_URL` 指向真实后端域名 |
| 操作日志里 IP 全是 127.0.0.1 | 没启用 forwarded headers | prod 配置已开 `forward-headers-strategy: native`，确认 Nginx 传了 `X-Forwarded-For` |
| 时间差 8 小时 | 容器时区是 UTC | 镜像已设 `TZ=Asia/Shanghai`；自建环境检查 JVM `-Duser.timezone` |
| 图表没数据 | 库里只有未审核记录（图表只统计 `APPROVED`） | 用管理员审核几条，或确认 `init.sql` 的演示数据已导入 |

---

## 九、安全建议（课程项目也值得做）

1. 业务账号不用 root，权限只给 `SELECT/INSERT/UPDATE/DELETE`
2. 数据库端口不对公网开放（用内网或安全组白名单）
3. 全站 HTTPS，登录接口限流（Nginx `limit_req`）
4. `JWT_SECRET` 定期轮换；轮换后用户需重新登录
5. 演示账号上线前改口令，或直接删除
6. 日志里不要打印 SQL 与请求体（prod 配置已关闭 SQL 打印）
