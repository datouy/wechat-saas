# 生产部署指南

本项目使用 Docker Compose 部署后端、管理台、会员 H5、MySQL、Redis、MinIO 和 Caddy。Caddy 负责域名、自动 HTTPS 和反向代理。

## 服务器要求

- Linux 服务器，可运行 Docker Engine 和 Docker Compose v2。
- 建议至少 2 核 CPU、4 GB 内存。
- 一个已经解析到服务器的域名。
- 防火墙开放 TCP 80、TCP 443 和 UDP 443。
- 微信小程序正式环境必须使用 HTTPS 域名。

## 1. 获取代码

~~~bash
git clone https://github.com/datouy/wechat-saas.git
cd wechat-saas
cp .env.example .env
~~~

Windows 服务器使用：

~~~powershell
Copy-Item .env.example .env
~~~

真实 <code>.env</code> 已被 Git 忽略，不要提交到仓库。

## 2. 配置域名和数据库

~~~dotenv
APP_DOMAIN=sass.example.com
APP_CORS_ALLOWED_ORIGINS=https://sass.example.com
APP_DEFAULT_TENANT=t-default

MYSQL_DATABASE=wechat_saas
MYSQL_USER=wechat
MYSQL_PASSWORD=使用长随机密码
MYSQL_ROOT_PASSWORD=使用另一组长随机密码
~~~

<code>APP_DOMAIN</code> 只填写域名，不要带 <code>https://</code>。

## 3. 配置应用密钥

~~~dotenv
APP_JWT_SECRET=至少32字节随机JWT密钥
APP_SECURITY_SECRET_ENCRYPTION_KEY=至少32字节随机配置加密密钥
~~~

两项密钥必须独立生成。可以使用：

~~~bash
openssl rand -base64 48
~~~

<code>APP_SECURITY_SECRET_ENCRYPTION_KEY</code> 仍用于读取历史 <code>enc:v1:</code> 数据，当前版本必须保留。新数据使用带 key id 的 <code>enc:v2:</code> 格式。需要轮换时先配置新密钥，保留旧密钥，再按第 15 节迁移数据，不能直接覆盖旧值。

## 4. 配置平台管理员

空库首次启动需要：

~~~dotenv
APP_BOOTSTRAP_PLATFORM_USERNAME=platform
APP_BOOTSTRAP_PLATFORM_PASSWORD=至少12位初始平台管理员密码
APP_BOOTSTRAP_PLATFORM_DISPLAY_NAME=平台管理员
~~~

首次启动后会创建平台管理员。登录并修改密码后，可以从环境变量中删除初始化密码；系统发现已有启用中的平台管理员后会跳过初始化。

## 5. 配置对象存储

生产默认使用 MinIO：

~~~dotenv
APP_STORAGE_PROVIDER=minio
MINIO_ROOT_USER=独立MinIO用户名
MINIO_ROOT_PASSWORD=长随机MinIO密码
MINIO_BUCKET=wechat-saas-assets
~~~

管理台素材、商品图片、售后凭证、评价图片和电子发票文件都会使用该存储。

Compose 不再引用浮动的 <code>minio/minio:latest</code>。本地镜像从固定提交 <code>9e49d5e7a648f00e26f2246f4dc28e6b07f8c84a</code> 构建，并在 Dockerfile 中校验源码包 SHA256。升级 MinIO 时必须同时更新提交、校验和与镜像标签，并重新执行备份恢复演练。

## 6. 配置物流和短信

生产严格模式要求真实物流与短信服务：

~~~dotenv
APP_LOGISTICS_PROVIDER=kuaidi100
APP_LOGISTICS_KUAIDI100_CUSTOMER=快递100客户号
APP_LOGISTICS_KUAIDI100_KEY=快递100查询密钥
APP_LOGISTICS_WAYBILL_PARTNER_ID=电子面单合作方ID
APP_LOGISTICS_WAYBILL_PARTNER_KEY=电子面单密钥
APP_LOGISTICS_WAYBILL_TEMPLATE_ID=电子面单模板ID

APP_SMS_PROVIDER=http
APP_SMS_HTTP_ENDPOINT=https://短信网关地址
APP_SMS_HTTP_TOKEN=短信网关令牌
APP_SMS_HTTP_SIGN_NAME=短信签名
~~~

演示环境的 Mock 适配器不能用于生产。

## 7. 配置微信支付

只配置微信小程序 AppID 和 AppSecret 时，真实支付仍保持关闭。需要真实支付时：

~~~dotenv
APP_WECHAT_REAL_PAYMENT_ENABLED=true
~~~

然后在管理台“微信能力”中为每个租户配置商户号、APIv3 密钥、证书和回调地址。完整步骤见 [微信与小程序接入](wechat.md)。

## 8. 启动服务

~~~bash
docker compose up -d --build
docker compose ps
~~~

首次启动会：

1. 启动 MySQL、Redis、MinIO、后端、管理台和会员 H5。
2. 执行 Flyway 数据库迁移。
3. 运行生产配置门禁。
4. 创建首个平台管理员。
5. 由 Caddy 申请 HTTPS 证书并建立反向代理。

访问地址：

| 入口 | 地址 |
| --- | --- |
| 管理台 | <code>https://你的域名/</code> |
| 会员 H5 | <code>https://你的域名/mobile/</code> |
| API | <code>https://你的域名/api</code> |

## 9. 创建第一个商户

1. 使用平台管理员登录管理台。
2. 打开“平台租户”。
3. 创建商户并填写负责人账号、显示名称和密码。
4. 将租户标识、负责人用户名和密码交给商户。
5. 商户负责人登录后创建员工账号、门店和商品。
6. 按需配置该租户的微信能力。

负责人账号拥有当前租户全部权限。其他员工可以按角色、权限和门店数据范围限制。

## 10. 健康检查

~~~bash
docker compose exec wcs-admin curl -fsS http://127.0.0.1:8080/actuator/health/readiness
~~~

也可以检查：

~~~bash
docker compose ps
docker compose logs -f --tail=200 wcs-admin
docker compose logs -f --tail=200 gateway
~~~

管理台前端和后端都通过 Compose 健康检查后，Caddy 才会正常转发流量。

## 11. 可观测性

后端在 Docker 内网提供 Prometheus 指标，不映射公网端口。指标端点不再匿名开放，需要在 <code>.env</code> 设置至少 24 位随机字符的 <code>APP_OBSERVABILITY_METRICS_TOKEN</code>，抓取时携带 <code>X-Metrics-Token</code> 请求头：

~~~bash
docker compose exec wcs-admin sh -c 'curl -fsS -H "X-Metrics-Token: $APP_OBSERVABILITY_METRICS_TOKEN" http://127.0.0.1:8080/actuator/prometheus'
~~~

未配置令牌时，仅携带平台管理员 JWT 的请求可以读取指标。直接匿名访问会返回 401。

生产日志输出为 JSON，并通过 <code>X-Request-Id</code> 关联单次请求。反向代理或调用方可以提供合法请求 ID；缺失或格式不正确时，后端会生成新的 ID 并回传。

Prometheus 应部署在可访问 Compose <code>backend</code> 网络的受控环境，以相同请求头抓取 <code>wcs-admin:8080/actuator/prometheus</code>。不要把该指标端口直接发布到公网。

管理台和会员 H5 的 Nginx 已统一启用 gzip、带哈希静态资源的长期缓存、CSP、点击劫持防护、MIME 类型保护与权限策略；Caddy 在 HTTPS 入口补充 HSTS。业务 API 返回 <code>Cache-Control: no-store</code>，避免账号、订单和退款数据被共享终端或中间缓存留存。

## 12. 备份

备份脚本会停止后端写入、导出 MySQL、镜像 MinIO Bucket，并生成 manifest 和逐文件 SHA256 校验：

~~~bash
./scripts/backup.sh
~~~

默认目录为 <code>backups/&lt;UTC时间&gt;/</code>。主要文件包括：

- <code>database.sql.gz</code>：MySQL 数据。
- <code>objects/</code>：MinIO 对象。
- <code>manifest.json</code>：备份 ID、版本、数据库、Bucket、Git 提交和对象数量。
- <code>checksums.sha256</code>：数据库、manifest 和每个对象的校验和。

可配置项：

~~~dotenv
BACKUP_RETENTION_DAYS=30
BACKUP_STOP_APP=true
BACKUP_SKIP_OBJECTS=false
APP_SERVICE=wcs-admin
~~~

<code>BACKUP_STOP_APP=true</code> 会在备份期间暂停后端，保证数据库快照和对象镜像处于相近时间点。脚本退出或失败后会尝试恢复后端。备份包含业务数据和凭据，目录权限默认为仅服务账号可读，不要提交到 Git 或放入公开目录。

## 13. 恢复

恢复前必须明确目标备份，并设置确认变量：

~~~bash
CONFIRM_RESTORE=YES ./scripts/restore.sh backups/20261204T120000Z
~~~

脚本会先校验全部 checksum，再创建 <code>pre-restore-*</code> 安全备份，然后恢复 MySQL 和 MinIO，最后等待后端健康检查。默认合并对象；只有确认需要删除备份中不存在的远端对象时，才使用：

~~~bash
RESTORE_OBJECTS_REMOVE=true CONFIRM_RESTORE=YES \
  ./scripts/restore.sh backups/20261204T120000Z
~~~

不要跳过 <code>manifest.json</code> 和 checksum 校验，也不要在未知目录上手工执行删除式恢复。

## 14. 自动备份

仓库提供 systemd service 和 timer。将项目部署在 <code>/opt/wechat-saas</code>，并让 <code>wechat-saas</code> 服务账号能够执行 Docker Compose、读取 <code>.env</code> 和写入 <code>backups/</code>：

~~~bash
sudo install -m 0644 deploy/systemd/wechat-saas-backup.service /etc/systemd/system/
sudo install -m 0644 deploy/systemd/wechat-saas-backup.timer /etc/systemd/system/
sudo systemctl daemon-reload
sudo systemctl enable --now wechat-saas-backup.timer
sudo systemctl list-timers wechat-saas-backup.timer
~~~

timer 默认每天 03:30 执行并带 15 分钟随机延迟。加入 Docker 用户组等同授予 Docker 守护进程权限，应只用于专用备份主机账号。

## 15. 密钥轮换

当前版本使用 key ring，数据格式为 <code>enc:v2:&lt;key-id&gt;:&lt;ciphertext&gt;</code>。轮换顺序如下：

1. 保留原 <code>APP_SECURITY_SECRET_ENCRYPTION_KEY</code>，用于读取历史 <code>enc:v1:</code> 数据。
2. 新增独立密钥并把 active key 指向它：

~~~dotenv
APP_SECURITY_SECRET_ENCRYPTION_KEY=原有密钥
APP_SECURITY_KEY_RING_PRIMARY=新的独立密钥
APP_SECURITY_ACTIVE_KEY_ID=primary
~~~

3. 重新启动后端，确认服务健康。
4. 使用平台管理员令牌调用迁移接口：

~~~bash
curl -fsS -X POST https://你的域名/api/platform/security/rotate-secrets \
  -H "Authorization: Bearer $PLATFORM_ACCESS_TOKEN"
~~~

5. 检查响应中的 <code>activeKeyId</code>、<code>reencryptedUsers</code> 和 <code>reencryptedWechatConfigs</code>，并再次验证租户微信配置可正常读取。
6. 当前版本仍必须保留原 <code>APP_SECURITY_SECRET_ENCRYPTION_KEY</code>，不能因为迁移接口成功就立即删除。

再次轮换时新增 <code>APP_SECURITY_KEY_RING_2027_01</code> 等 key，并把 <code>APP_SECURITY_ACTIVE_KEY_ID</code> 改成对应 ID；旧 key ring 项在确认所有数据迁移完成前继续保留。

## 16. 升级

~~~bash
git pull
docker compose build
docker compose up -d
docker compose exec wcs-admin curl -fsS http://127.0.0.1:8080/actuator/health/readiness
~~~

升级前先备份数据库。数据库结构脚本位于根目录 <code>sql/</code>，部署过的迁移不要修改。

## 17. 生产门禁

生产 Profile 会拒绝明显降级的配置，包括：

- 示例 JWT 密钥、示例加密密钥或默认数据库密码。
- 演示种子数据。
- Mock 微信登录或 Mock 支付。
- Mock 短信、Mock 物流或缺少电子面单凭据。
- 通配符 CORS 或非 HTTPS 的素材公开地址。

配置门禁只能检查明显错误。正式上线前仍需完成真实商户联调、支付退款、订阅消息、物流、短信、隐私授权和经营数据验收。

## 18. 常见问题

### Caddy 没有签发证书

确认域名已经解析到当前服务器、80/443 端口可用，并且 <code>APP_DOMAIN</code> 只填写域名。

### 空库启动提示缺少平台管理员

检查 <code>APP_BOOTSTRAP_PLATFORM_PASSWORD</code> 是否至少 12 位，用户名是否填写。

### 生产服务直接退出

查看后端日志：

~~~bash
docker compose logs --tail=300 wcs-admin
~~~

生产门禁通常会指出具体是密钥、数据库、微信、物流、短信、存储还是 CORS 配置不符合要求。

### 数据量和访问量增长后如何扩展

当前 Compose 适合单机试点。需要更高并发时，可以将 MySQL、Redis 和对象存储迁移到托管服务，在负载均衡后部署多个无状态后端实例，并在目标机器上完成容量测试。
