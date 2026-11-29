# 邻里团 SaaS

面向社区团购、会员积分、预约、表单和自提履约场景的多租户小程序 SaaS。系统包含 Spring Boot 多模块后端、Vue 3 管理台、uni-app 移动端、MySQL、Redis 和 Caddy 自动 HTTPS 入口。

默认开发环境使用 Mock 微信登录和 Mock 支付；完成微信商户配置后，可切换为真实的微信小程序登录、JSAPI 支付、支付回调验签和异步退款。

## 架构

| 目录 | 作用 |
| --- | --- |
| `wcs-admin/` | Spring Boot 启动入口、生产首启、开发种子数据、仪表盘 |
| `wcs-common/` | 统一响应、异常处理和分页模型 |
| `wcs-framework/` | JWT、安全过滤链、租户访问控制和敏感配置加密 |
| `wcs-system/` | 租户、员工账号、会员、审计、租户级微信配置 |
| `wcs-commerce/` | 商品、库存、购物车、订单、优惠券、支付端口、售后 |
| `wcs-engagement/` | 团购、问卷、预约、社区、自提点、配送和佣金 |
| `wcs-wechat/` | 微信登录、订阅消息、JSAPI 支付、退款回调和 Outbox |
| `wcs-ui/` | Vue 3 + Vite + TypeScript 管理台 |
| `wcs-mobile/` | uni-app + Vue 3，支持 H5 和微信小程序 |
| `deploy/Caddyfile` | 域名、自动 TLS、管理台和移动端 H5 反向代理 |

## 服务器部署

### 1. 准备服务器

- 一台可运行 Docker Engine 和 Docker Compose v2 的 Linux 服务器，建议 2 核 4 GB 内存以上。
- 一个已经解析到服务器的域名。
- 防火墙开放 TCP `80`、`443`，以及 UDP `443`。
- 微信小程序正式环境使用 HTTPS 域名，不要直接使用服务器 IP。

### 2. 配置环境变量

```bash
git clone https://github.com/datouy/wechat-saas.git
cd wechat-saas
cp .env.example .env
```

编辑 `.env`，至少修改：

```dotenv
APP_DOMAIN=sass.example.com
APP_CORS_ALLOWED_ORIGINS=https://sass.example.com
APP_DEFAULT_TENANT=t-default

MYSQL_DATABASE=wechat_saas
MYSQL_USER=wechat
MYSQL_PASSWORD=使用长随机密码
MYSQL_ROOT_PASSWORD=另一个长随机密码

APP_JWT_SECRET=至少32字节的随机JWT密钥
APP_SECURITY_SECRET_ENCRYPTION_KEY=至少32字节的另一个随机密钥

APP_BOOTSTRAP_PLATFORM_USERNAME=platform
APP_BOOTSTRAP_PLATFORM_PASSWORD=至少12位初始平台管理员密码
APP_BOOTSTRAP_PLATFORM_DISPLAY_NAME=平台管理员

APP_WECHAT_REAL_PAYMENT_ENABLED=false
```

可用 `openssl rand -base64 48` 分别生成 JWT 密钥和配置加密密钥，数据库密码可独立生成。真实 `.env` 已被 Git 忽略。

### 3. 启动

```bash
docker compose up -d --build
docker compose ps
```

首次启动会依次完成：

1. 启动 MySQL 和 Redis。
2. Flyway 在空库执行全部迁移。
3. 生产模式关闭演示种子数据和 Swagger。
4. 使用 `APP_BOOTSTRAP_PLATFORM_*` 创建首个平台管理员。
5. Caddy 申请 HTTPS 证书并代理管理台、API 和移动端 H5。

访问地址：

- 管理台：`https://你的域名/`
- 移动端 H5：`https://你的域名/mobile/`
- 健康检查：`https://你的域名/api/actuator/health` 不可直接访问；容器内使用 `http://127.0.0.1:8080/actuator/health/readiness`。

平台管理员首次登录后应进入“账号安全”修改密码。确认修改成功后，可以从 `.env` 删除 `APP_BOOTSTRAP_PLATFORM_PASSWORD`；系统检测到已有启用中的平台管理员后不会再次执行初始化。

不要在已上线的空库上保持默认初始化密码，也不要重新删除平台管理员后继续使用公开密码启动。

### 4. 创建商户

1. 使用平台管理员登录管理台。
2. 打开“租户管理”，创建商户并填写负责人账号和密码。
3. 商户负责人使用租户标识、用户名和密码登录。
4. 负责人在“员工账号”中创建 `MANAGER` 或 `FULFILLMENT` 账号。
5. 每个员工使用独立账号，不共享负责人密码。

平台管理员可以停用或关闭租户，商户负责人可以停用员工账号并重置员工密码。系统会阻止负责人停用自己，并阻止租户失去最后一名启用中的负责人。

## 商品运营与增长

### 商品中心

- 多级商品分类支持上下级、排序、图片、启用状态和循环层级校验。
- 商品支持主图、轮播图、图文详情、单位、简介和上下架状态。
- 每个商品拥有独立规格和 SKU；SKU 分别维护编码、售价、原价、库存、销量、图片和启用状态。
- 购物车和订单行都会记录 SKU，同商品不同规格可以同时在购物车中。
- 旧商品通过 Flyway 自动生成默认 SKU，不需要手工补数据。
- 管理台支持服务端关键词搜索、分类筛选、在售/低库存筛选、销量和价格排序、服务端分页。
- 移动端支持搜索、分类切换、销量/价格/最新排序和分页加载。

分类管理入口：`/categories`。商品中心入口：`/products`。

### 搜索索引

- H2 和开发环境使用 `search_text` 模糊搜索。
- MySQL 生产环境通过 Flyway Java 迁移自动创建中文 `ngram` FULLTEXT 索引。
- 商品列表同时建立了租户、分类、上下架、价格、销量和创建时间组合索引。

### 拼团团次

- 拼团活动绑定商品和具体 SKU。
- 每个团长可以开启独立团次，生成唯一邀请码。
- 好友通过邀请码或团次 ID 参团，同一活动每人限参与一个团次、限购一单。
- 团次只统计已支付订单；达到成团人数后才变为 `SUCCESS`。
- 团次超时仍未成团时自动标记 `FAILED`，未支付订单自动取消，已支付订单自动发起退款。
- 团次支付、退款与订单生命周期使用同一幂等状态机。

### 行为、热榜与推荐

- 记录 `VIEW`、`CART_ADD`、`PURCHASE`、`REPURCHASE` 行为事件。
- 行为按租户、商品、日期聚合为浏览量、加购量、购买量、复购量和成交额。
- 热度分数综合浏览量、加购量、购买量和复购量。
- 移动端“今日热榜”使用热度分数；“为你推荐”优先选择会员近期浏览分类中的在售商品，并排除已经购买的商品。

会员接口：

- `GET /api/member/discovery/hot?days=7&limit=10`
- `GET /api/member/discovery/recommendations?limit=10`

### 榜单

支持四类榜单：

- `PRODUCT`：商品成交榜。
- `LEADER`：团长佣金榜。
- `MEMBER`：会员消费榜。
- `COMMUNITY`：社区成交榜。

榜单支持 1–3650 天时间窗口、标题、展示数量和开放/关闭状态。管理台入口为 `/rankings`，可实时预览。会员通过 `GET /api/member/rankings?type=PRODUCT&days=7` 查看。

## 真实微信支付

### 全局开关

在服务器 `.env` 中设置：

```dotenv
APP_WECHAT_REAL_PAYMENT_ENABLED=true
```

重新创建后端容器：

```bash
docker compose up -d --force-recreate wcs-admin
```

### 租户配置

商户负责人进入“微信能力”，填写：

- 小程序 `AppID` 和 `AppSecret`。
- 微信支付商户号 `MchID`。
- 32 字节 APIv3 密钥。
- PKCS#8 商户私钥 PEM。
- 商户证书序列号。
- 微信支付公钥 PEM 和公钥 ID。
- 支付回调地址：`https://你的域名/api/wx/pay/notify`。

关闭租户的“Mock 支付”，打开“允许支付”并保存。任一必填凭据缺失时，真实支付接口会返回配置错误，不会把订单直接标记为已支付。

支付链路：

1. 会员创建订单，订单支付模式按租户配置记录为 `WECHAT` 或 `WECHAT_MOCK`。
2. 小程序调用 `uni.requestPayment` 完成 JSAPI 支付。
3. 客户端主动查询支付结果，微信支付回调还会进行幂等确认。
4. 服务端校验订单金额后才赠送积分、占用优惠券并触发订阅消息。

退款链路：

1. 管理端发起退款后，订单进入“退款处理中”额度。
2. 微信退款接口返回 `PROCESSING` 时，系统等待异步退款回调。
3. 回调成功后，系统才恢复库存、回滚销量、扣回积分并返还优惠券。
4. 退款编号由订单和退款额度确定，外部请求和回调都可安全重试。

退款回调默认由支付回调地址自动替换为 `/api/wx/refund/notify`。如需单独配置，可使用 `APP_WECHAT_REFUND_NOTIFY_URL`。

没有微信商户号和证书时，可以保持租户 Mock 模式用于内部验收。真实支付必须在微信商户平台配置小程序 AppID、支付授权目录、回调域名和 APIv3 公钥，并完成小额实付与退款验收。

## 微信小程序

管理台和 H5 已由 Docker Compose 部署。微信小程序代码仍需在本地构建后通过微信开发者工具上传：

```bash
cd wcs-mobile
cp .env.production.example .env.production
```

修改 `.env.production`：

```dotenv
VITE_API_BASE=https://你的域名/api
VITE_BASE=/
VITE_DEFAULT_TENANT=你的商户租户标识
VITE_ALLOW_MOCK_LOGIN=false
```

构建并上传：

```bash
npm ci
npm run build:mp-weixin
```

产物目录：`wcs-mobile/dist/build/mp-weixin`。在微信公众平台把 `https://你的域名` 配置为合法 request 域名，并完成小程序登录与支付权限配置。

## 本地开发

### MySQL 与 Redis

```bash
cp .env.example .env
docker compose -f docker-compose.yml -f docker-compose.dev.yml up -d --build mysql redis wcs-admin
```

开发环境默认数据库连接为：

```text
jdbc:mysql://127.0.0.1:3306/wechat_saas
```

开发覆盖文件只把 MySQL、Redis 和后端端口绑定到 `127.0.0.1`，并开启演示种子数据。生产 Compose 不暴露数据库端口。

### 后端

开发后端随上面的 Compose 命令启动。需要直接在 IDE 或本机运行 Java 时，先确保 `3306` 和 `6379` 可用，再执行：

```bash
mvn -DskipTests package
java -jar wcs-admin/target/wcs-admin.jar
```

开发种子数据只在非生产模式且 `APP_SEED_ENABLED=true` 时创建：

- 商户：`t-default`
- 商户管理员：`admin / admin123`
- 平台：`t-platform`
- 平台管理员：`platform / platform123`

生产 Profile 会关闭这些账号、Swagger 和默认密钥。

### 管理台

```bash
cd wcs-ui
npm ci
npm run dev
```

地址：`http://127.0.0.1:5173`。开发环境 Vite 将 `/api` 代理到 `http://127.0.0.1:8080`。

### 移动端 H5

```bash
cd wcs-mobile
npm ci
npm run dev:h5
```

地址：`http://127.0.0.1:5174`。移动端依赖要求 Node.js 22.12 以上。

## 账号与安全

- 租户接口从 JWT 获取租户身份，不信任前端传入的 `tenantId`。
- 每次请求都会检查租户是否启用、是否到期以及账号是否仍有效。
- 租户微信 AppSecret、APIv3 密钥、商户私钥和支付公钥使用 AES-GCM 加密存储。
- 密码使用 BCrypt 哈希。
- 生产环境必须提供独立的 JWT 密钥和配置加密密钥。
- 修改配置加密密钥前必须保留旧密钥迁移数据，直接更换会导致租户敏感配置无法解密。
- MySQL 和 Redis 不向公网暴露，外部流量只进入 Caddy 的 `80/443`。

## 运维

### 健康检查

```bash
docker compose exec wcs-admin curl -fsS http://127.0.0.1:8080/actuator/health/readiness
```

`/actuator/health/liveness` 和 `/actuator/health/readiness` 无需登录。未启用 Redis 的本地模式不会因为可选 Redis 不存在而返回 `DOWN`。

### 日志

```bash
docker compose logs -f --tail=200 wcs-admin
docker compose logs -f --tail=200 gateway
```

### 备份

```bash
set -a
. ./.env
set +a
mkdir -p backups
docker compose exec -T mysql mysqldump \
  -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" \
  --single-transaction --routines --triggers "$MYSQL_DATABASE" \
  > "backups/wechat-saas-$(date +%Y%m%d-%H%M%S).sql"
```

### 恢复

先停止写入并备份当前库，再执行：

```bash
docker compose stop wcs-admin
docker compose exec -T mysql mysql \
  -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" "$MYSQL_DATABASE" \
  < backups/要恢复的文件.sql
docker compose start wcs-admin
```

### 升级

```bash
git pull
docker compose build
docker compose up -d
docker compose exec wcs-admin curl -fsS http://127.0.0.1:8080/actuator/health/readiness
```

升级前先备份数据库。Flyway 会在新后端启动时执行增量迁移。不要修改已经在生产执行过的旧迁移文件，应新增 `V10__...sql` 等版本。

## 验证

```bash
mvn test
cd wcs-ui && npm ci && npm run check
cd ../wcs-mobile && npm ci && npm run build:h5 && npm run build:mp-weixin
cd .. && cp .env.example .env && docker compose config
```

后端集成测试覆盖：

- 管理端、会员端和平台端角色越权。
- 停用租户和停用账号拦截。
- 生产空库首启平台管理员。
- 员工创建、密码修改和自己停用拦截。
- MySQL/H2 迁移、健康探针公开访问。
- 下单幂等、优惠券、库存、积分、团购和预约容量。
- 租户微信密钥加密和 Outbox 消费。
- 真实支付未配置时拒绝直接确认订单。
- 异步退款在成功回调后才恢复库存和积分。
- 多级分类、SKU、图文详情、同商品多 SKU 购物车和服务端搜索。
- 拼团按已支付人数成团、邀请/参团限制、重复购买拦截和超时自动退款。
- 浏览、加购、购买、复购行为以及热榜、推荐和商品榜。

GitHub Actions 还会执行 Compose 配置校验、镜像构建、空库首启、健康检查和平台管理员登录冒烟测试。

## 常见问题

### 后端启动提示缺少首个平台管理员

空库首次启动必须设置至少 12 位的 `APP_BOOTSTRAP_PLATFORM_PASSWORD`。如果数据库中已有启用中的 `PLATFORM_ADMIN`，可以删除该变量后重新启动。

### Caddy 没有签发证书

确认域名已经解析到当前服务器，`80/443` 可访问，且 `APP_DOMAIN` 填的是域名而不是 `https://域名`。

### 微信支付返回签名失败

检查 APIv3 密钥是否为 32 字节、商户私钥是否为 PKCS#8、商户证书序列号是否正确，以及微信支付公钥 ID 是否与回调请求头 `Wechatpay-Serial` 一致。

### 支付成功但订单仍待支付

公开回调地址必须能从微信支付访问。可查看后端日志中的支付回调错误；小程序支付完成后的主动查询也会尝试确认订单。

## 许可证

项目采用 [Apache License 2.0](./LICENSE)。
