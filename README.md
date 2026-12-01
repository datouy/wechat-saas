# 邻里团

[![CI](https://github.com/datouy/wechat-saas/actions/workflows/ci.yml/badge.svg)](https://github.com/datouy/wechat-saas/actions/workflows/ci.yml)
![Java](https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.3-6DB33F?logo=springboot&logoColor=white)
![Vue](https://img.shields.io/badge/Vue-3-42B883?logo=vuedotjs&logoColor=white)
![uni-app](https://img.shields.io/badge/uni--app-微信小程序-07C160)
![MySQL](https://img.shields.io/badge/MySQL-8.4-4479A1?logo=mysql&logoColor=white)
![License](https://img.shields.io/badge/License-Apache_2.0-blue)

**面向社区团购、门店自提和小程序会员经营的 Spring Boot + Vue 3 多租户 SaaS。**<br>
商品、订单、微信支付、核销履约、会员营销和经营分析，一套系统完成。

![邻里团经营台演示](docs/demo.gif)

## 一键体验

只需要 Docker 和 Docker Compose v2。演示环境不依赖 MinIO、Caddy、公网域名或外部账号，启动后自动执行数据库迁移并生成商品、会员、订单和营销样例数据。演示密码由脚本随机生成并写入已被 Git 忽略的 `.env.demo`。

~~~bash
git clone https://github.com/datouy/wechat-saas.git
cd wechat-saas
chmod +x scripts/start-demo.sh
./scripts/start-demo.sh
~~~

PowerShell 使用 `./scripts/start-demo.ps1`。脚本只在首次运行时生成密码；再次执行会复用 `.env.demo`，避免演示数据与登录密码不一致。

首次构建完成并等待健康检查通过后，访问：

| 入口 | 地址 | 登录说明 |
| --- | --- | --- |
| 管理台 | <http://127.0.0.1:15173> | 租户 `t-default`，用户名 `admin`，密码由启动脚本输出 |
| 移动端 H5 | <http://127.0.0.1:15174> | 与本地演示后台共用会员数据 |
| 平台管理 | <http://127.0.0.1:15173> | 租户 `t-platform`，用户名 `platform`，密码由启动脚本输出 |
| 后端 API | <http://127.0.0.1:18080> | 健康检查 <http://127.0.0.1:18080/actuator/health/readiness> |

演示环境默认使用 Mock 微信登录、Mock 支付、本地素材存储和 Mock 物流/短信，服务只绑定 `127.0.0.1`。停止环境使用 `docker compose --env-file .env.demo -f docker-compose.demo.yml down`；恢复初始数据时再加 `-v` 并删除 `.env.demo`。

> 当前不提供公网在线 Demo。上述 Docker 演示环境与仓库源码一致，可在本机完整复现下单、支付、核销和经营分析流程。

## 核心页面

| 经营总览 | 商品与 SKU |
| --- | --- |
| ![经营总览](docs/screenshots/01-dashboard.png) | ![商品与 SKU](docs/screenshots/02-products.png) |
| **订单履约** | **履约与售后** |
| ![订单履约](docs/screenshots/03-orders.png) | ![履约与售后](docs/screenshots/04-operations.png) |
| **会员与营销** | **经营分析** |
| ![会员与营销](docs/screenshots/05-membership.png) | ![经营分析](docs/screenshots/06-analytics.png) |

## 适合谁使用

- **社区团购和本地生活商户**：管理商品、订单、自提、配送、会员复购和售后。
- **微信小程序开发团队**：复用多租户、登录、支付、退款、订阅消息和移动端能力。
- **SaaS 软件商与交付团队**：以模块化后端、管理台和小程序代码作为客户项目底座。
- **独立开发者**：学习完整的 Spring Boot + Vue 3 + uni-app 多租户交易系统。

## 核心场景

- **商品与库存**：多级分类、SKU、仓库库存、上下架、搜索、库存调整和低库存筛选。
- **交易与履约**：购物车、订单、优惠券、Mock/真实微信支付、退款、发货、自提核销和售后。
- **会员与增长**：会员等级、积分、标签、精准营销、拼团、榜单、推荐和秒杀。
- **经营与治理**：多门店 RBAC、租户套餐、审计、风控、隐私授权、通知中心、对账和经营分析。

## 技术架构

| 目录 | 作用 |
| --- | --- |
| wcs-admin/ | Spring Boot 启动入口、生产首启、开发种子数据、仪表盘 |
| wcs-common/ | 统一响应、异常处理和分页模型 |
| wcs-framework/ | JWT、安全过滤链、租户访问控制和敏感配置加密 |
| wcs-system/ | 租户、员工账号、会员、审计、租户级微信配置 |
| wcs-commerce/ | 商品、库存、购物车、订单、优惠券、支付端口、售后 |
| wcs-engagement/ | 团购、问卷、预约、社区、自提点、配送和佣金 |
| wcs-wechat/ | 微信登录、订阅消息、JSAPI 支付、退款回调和 Outbox |
| wcs-ui/ | Vue 3 + Vite + TypeScript 管理台 |
| wcs-mobile/ | uni-app + Vue 3，支持 H5 和微信小程序 |
| deploy/Caddyfile | 域名、自动 TLS、管理台和移动端 H5 反向代理 |

后端使用 Java 21、Spring Boot 3.3、MySQL 8、Redis、Flyway 和 Hibernate；前端使用 Vue 3、Vite、Element Plus 与 uni-app。生产部署使用 Docker Compose 和 Caddy，敏感租户配置使用 AES-GCM 加密，交易与外部回调使用幂等状态机和 Outbox。

## 文档导航

- [生产部署](#生产部署)
- [真实微信支付](#真实微信支付)
- [微信小程序](#微信小程序)
- [本地开发](#本地开发)
- [账号与安全](#账号与安全)
- [运维](#运维)
- [验证与测试](#验证)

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

### 履约、售后与发票

- 运费模板支持默认运费、包邮门槛、省/市区域计价、默认模板和启停；送货上门订单下单时自动计算运费，自提订单免运费。
- 发货会写入物流轨迹，管理员可继续补录节点；会员可在订单页查看完整轨迹。
- 自提订单支付后生成核销码和二维码，管理员核销后订单直接完成，重复核销会被拦截。
- 订单支持选择多笔待发货订单批量录入物流单号，并按当前筛选条件导出 UTF-8 CSV。
- 售后支持仅退款、退货退款和投诉建议，默认 48 小时 SLA；超时申请会标记预警。
- 退货退款审核通过后，会员可填写退货物流，商家确认收货后再执行退款。
- 会员可申请电子发票，负责人录入发票号码与下载地址后，会员可获取下载链接。
- 在线客服保存会员与商家的完整会话，管理台可按会话回复，移动端每 8 秒自动刷新。
- 商品评价只允许已完成订单的对应订单行提交，支持评分、内容、图片、商家审核和回复。
- 会员可收藏商品；商品详情支持生成并保存分享海报。

### 会员与精准营销

- 会员等级按累计消费与订单数自动升级，可配置结算折扣、积分倍率、包邮和权益文案。
- 等级折扣在活动价、优惠券和满减之后进入结算，订单会保存会员等级、折扣金额和包邮结果快照。
- 会员标签支持创建、批量替换和按标签圈选。
- 积分商城支持商品上下架、库存、积分扣减、库存扣减和兑换流水；会员端可直接兑换。
- 精准营销支持全部会员、会员等级、会员标签和复购会员四类人群，可发送站内消息并附带优惠券。

### 店铺装修与内容

- 首页 Banner 支持图片、跳转、排序和启停；移动端首页自动轮播展示。
- 专题页使用稳定 slug 和 JSON 区块，支持草稿、发布与下线；移动端可按 slug 访问。
- 内容种草支持封面、摘要、安全清洗后的富文本和关联商品，会员可从内容页直接进入商品详情。

### 营销活动

- 限时活动支持秒杀、预售和砍价，绑定具体商品与 SKU，配置活动价、库存、每人限购、起止时间和营销成本。
- 活动库存和每人限购由服务端校验；订单取消或全额退款后自动释放已占用的活动库存。
- 砍价活动支持发起和邀请邻居帮砍，当前价格受最低价配置约束。
- 满减规则支持时间窗、门槛和优惠金额；下单时自动选择当前命中规则中优惠最大的一条。
- 活动类型、商品 SKU、时间窗和金额均执行服务端校验。

### 财务与经营分析

- 支付流水按订单支付与退款事件记账，按日期和渠道汇总收款、退款与净入账。
- 对账汇总会对比订单应计和本地支付流水，输出收款、退款和净额差异。
- 团长佣金支持待结算、可提现、冻结和已提现余额；提现申请经过负责人审核后才能标记打款。
- 经营分析支持浏览、加购、下单、支付四段漏斗，以及复购率、成交会员和净成交额。
- 活动 ROI 同时覆盖秒杀、预售、砍价和满减；满减成本按实际优惠金额统计。
- 未支付订单不会计入成交额或 ROI。

### 管理台与移动端入口

管理台新增页面：

- `/operations`：运费模板、物流轨迹、自提核销、售后、客服、评价和电子发票。
- `/membership`：会员等级、标签、积分商城和精准营销。
- `/storefront`：首页 Banner、专题页和内容种草。
- `/marketing`：秒杀、预售、砍价和满减。
- `/finance`：支付对账、团长佣金和提现审核。
- `/analytics`：转化漏斗、复购率和活动 ROI。

移动端新增会员中心、积分商城、限时活动、收藏、评价、在线客服、电子发票、团长钱包、专题页、内容详情、分享海报和售后退货物流页面。

## 生产增强能力

### 秒杀与消息队列

- 秒杀活动库存和会员限购通过 Redis Lua 原子预扣，请求写入 Redis Stream，同时持久化到数据库队列。
- 订单消费者使用数据库幂等键创建订单；Redis 消息丢失、应用重启或消费失败时，后台任务会从数据库队列恢复。
- 普通 `/api/member/orders` 下单不能绕过秒杀队列享受秒杀价，必须通过 `/api/member/seckill/{activityId}/orders` 排队。
- 取消和全额退款会同步回补活动库存和会员限购额度。

### 对象存储与可视化装修

- 素材支持本地目录或 MinIO 对象存储，默认生产 Compose 使用 MinIO，开发测试使用本地目录。
- 图片和 PDF 上传后记录租户、MIME、大小、提供方和访问地址，租户素材总量受套餐配额限制。
- 专题页提供首屏、图片、商品、图文和公告区块的可视化编辑、排序、删除和手机端实时预览。

### 物流与扫码核销

- 开发演示可使用 `mock` 物流适配器；生产严格门禁要求切换 `kuaidi100` 并配置实时轨迹查询和电子面单凭据。
- 电子面单创建成功会直接写入订单物流公司和单号并进入配送中；轨迹同步按节点时间去重。
- 管理台新增 `/staff-verify` 扫码工作台，支持手机后置相机识别二维码和手工输入自提码。

### 多门店、RBAC 与套餐配额

- 管理台新增 `/stores`，维护门店、仓库和仓库 SKU 库存；订单会记录默认门店和仓库。
- 员工可绑定数据门店，绑定后订单列表、导出和订单操作只允许访问本门店数据。
- 权限目录覆盖商品、订单、履约、核销、会员、营销、装修、社区、财务、分析、员工、审计、设置、微信和门店。
- 员工可覆盖角色默认权限；负责人始终拥有全部权限。
- 租户套餐支持会员、商品、员工、门店和素材空间配额，平台可单独调整每个租户的上限。

### 统一消息中心

- 站内信、微信订阅消息和短信统一写入消息记录，每个渠道独立记录待发送、成功、失败或终止状态。
- 投递任务支持失败重试；微信使用租户订阅模板，短信通过可配置 HTTP 网关发送，默认提供 Mock。
- 营销群发和订单支付/退款会自动写入站内消息；会员端新增消息中心和未读状态。

### 隐私、风控、换货与官方账单

- 会员隐私授权记录政策版本、授权范围、授权/撤回时间、IP 和终端信息，管理台可审计。
- 优惠券领取、砍价助力、积分兑换、退款和秒杀请求具备 Redis 频率风控，命中规则会写入风险事件。
- 售后支持换货：会员寄回商品、商家确认收货、商家重新寄出换货物流并展示新物流单号。
- 支付对账支持下载微信支付官方交易账单 CSV、解析交易状态和金额，并与本地支付时间窗逐单比较，输出缺失订单和金额差异。

### 新增管理台入口

- `/stores`：门店、仓库、仓库库存和租户套餐用量。
- `/notifications`：站内信、微信和短信消息及投递队列。
- `/governance`：风控事件、风控规则和隐私授权记录。
- `/staff-verify`：店员扫码核销端。

### 生产配置补充

`docker-compose.yml` 已加入 MinIO 服务。生产 `.env` 至少补充：

```dotenv
APP_PUBLIC_URL=https://你的域名
APP_STORAGE_PROVIDER=minio
MINIO_ROOT_USER=使用独立用户名
MINIO_ROOT_PASSWORD=使用长随机密码
MINIO_BUCKET=wechat-saas-assets

APP_LOGISTICS_PROVIDER=kuaidi100
APP_LOGISTICS_KUAIDI100_CUSTOMER=真实客户号
APP_LOGISTICS_KUAIDI100_KEY=真实查询密钥
APP_LOGISTICS_WAYBILL_PARTNER_ID=真实电子面单合作方ID
APP_LOGISTICS_WAYBILL_PARTNER_KEY=真实电子面单密钥
APP_LOGISTICS_WAYBILL_TEMPLATE_ID=真实面单模板ID

APP_SMS_PROVIDER=http
APP_SMS_HTTP_ENDPOINT=https://真实短信网关地址
APP_SMS_HTTP_TOKEN=真实短信网关令牌
APP_SMS_HTTP_SIGN_NAME=邻里团
```

生产环境不再默认使用 Mock。物流、电子面单和短信凭据缺失时，严格门禁会阻止生产启动。

## 生产上线门禁

仓库把“可演示”和“可生产”拆成两条路径。`prod` Profile 默认启用严格门禁，出现以下任一情况会拒绝启动：

- 演示种子数据仍被启用，或 JWT、配置加密、数据库仍使用短密钥、示例值或默认密码。
- CORS 使用通配符，对象存储公开地址不是 HTTPS。
- 微信登录仍是 Mock，或真实微信支付总开关未启用。
- 短信、快递查询或电子面单仍使用 Mock，或生产凭据缺失。

严格门禁只能证明配置没有明显降级，不能代替真实商户联调。正式上线前必须在目标网络完成并留存以下验收记录：

- 真实小程序登录，以及商户号、AppID、APIv3 密钥、商户证书、支付公钥的联调。
- 支付成功回调从公网进入，重复通知和乱序通知不会重复加积分、扣库存或释放优惠券。
- 支付成功、关闭、部分退款、全额退款和异常退款的状态查询与通知闭环。
- 订阅消息模板审核与发送结果、短信签名与模板审核、快递查询与电子面单回传。
- 退款后库存、积分、优惠券、营销占用和财务台账的核对结果。

运营主体还需在上线前完成隐私政策与授权清单、营销用语和价格展示复核、发票与售后规则、消费者权益说明和小程序类目审核。这些事项需要由实际经营主体确认，代码无法替代。

### 容量与高可用

仓库提供可重复执行的容量测试入口，但不会伪造服务器承载数字。`docker-compose.yml` 是单机试点基线；需要高可用时应把 MySQL、Redis 和对象存储迁到托管或多副本服务，在负载均衡后运行多个无状态 API 实例，并用目标规格机器完成容量测试后再对外承诺 SLA。

- `tests/load/k6-smoke.js`：登录、看板、商品和订单查询的阶梯压测。
- `tests/load/k6-payment-notify.js`：使用 5 分钟内捕获的真实签名回调做重复通知吞吐测试。
- 默认阈值要求 HTTP 失败率低于 1%，普通查询 P95 小于 800 ms、P99 小于 1500 ms，回调 P95 小于 500 ms、P99 小于 1000 ms。

只有压测报告记录机器规格、数据库规格、数据集、持续时长、VU 数、订单量、回调 TPS、错误率和延迟后，才能把结果作为容量结论。

## 生产部署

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

APP_PRODUCTION_STRICT=true
APP_WECHAT_REAL_PAYMENT_ENABLED=true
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
3. 生产模式关闭演示种子数据和 Swagger，并执行安全门禁。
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

本地若要验证真实微信开发者工具中的登录与订单页，可先启动演示栈，再使用官方 `miniprogram-automator` 冒烟脚本。该脚本需要已登录的微信开发者工具，因此不适合在无界面的 CI Runner 中伪造通过：

```bash
cd wcs-mobile
VITE_API_BASE=http://127.0.0.1:18080/api VITE_ALLOW_MOCK_LOGIN=true npm run build:mp-weixin
WECHAT_DEVTOOLS_CLI="/Applications/wechatwebdevtools.app/Contents/MacOS/cli" npm run e2e:mp-weixin
```

Windows 将 `WECHAT_DEVTOOLS_CLI` 指向 `cli.bat` 的绝对路径。真实商户联调时还必须关闭 `VITE_ALLOW_MOCK_LOGIN`，使用微信 `uni.login` 返回的 code 完成同一流程。

## 本地开发

### MySQL 与 Redis

```bash
cp .env.example .env
export APP_SEED_ADMIN_PASSWORD="$(openssl rand -hex 24)"
export APP_SEED_PLATFORM_PASSWORD="$(openssl rand -hex 24)"
docker compose -f docker-compose.yml -f docker-compose.dev.yml up -d --build mysql redis wcs-admin
```

开发环境默认数据库连接为：

```text
jdbc:mysql://127.0.0.1:3308/wechat_saas
```

`application.yml` 默认连接本机 MySQL 8 的 `3308` 端口。开发覆盖文件只把容器 MySQL、Redis 和后端端口绑定到 `127.0.0.1`，并开启演示种子数据；容器内后端仍通过 Compose 服务名连接 MySQL。生产 Compose 不暴露数据库端口。

### 后端

开发后端随上面的 Compose 命令启动。需要直接在 IDE 或本机运行 Java 时，先确保 MySQL 8 的 `3308` 和 Redis 的 `6379` 可用，再执行：

```bash
mvn -DskipTests package
java -jar wcs-admin/target/wcs-admin.jar
```

开发种子数据只在非生产模式且 `APP_SEED_ENABLED=true` 时创建。必须显式提供随机演示密码：

- 商户：`t-default`
- 商户管理员：`admin`，密码来自 `APP_SEED_ADMIN_PASSWORD`
- 平台：`t-platform`
- 平台管理员：`platform`，密码来自 `APP_SEED_PLATFORM_PASSWORD`

两项密码都不得少于 12 位。生产 Compose 将种子数据关闭，且严格门禁会再次拒绝演示种子。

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

浏览器 E2E 使用真实管理台和真实后端，需先启动演示栈：

```bash
cd wcs-ui
npm ci
npx playwright install chromium
E2E_BASE_URL=http://127.0.0.1:15173 E2E_PASSWORD="$DEMO_ADMIN_PASSWORD" npm run e2e
```

容量测试需要安装 k6：

```bash
k6 run -e BASE_URL=http://127.0.0.1:18080 -e ADMIN_PASSWORD="$DEMO_ADMIN_PASSWORD" tests/load/k6-smoke.js
```

重复支付回调测试必须使用刚捕获且签名仍有效的通知，`WECHAT_*` 请求头和原始请求体均来自同一次真实请求：

```bash
k6 run -e BASE_URL=https://你的域名 \
  -e NOTIFY_BODY="$NOTIFY_BODY" \
  -e WECHAT_TIMESTAMP="$WECHAT_TIMESTAMP" \
  -e WECHAT_NONCE="$WECHAT_NONCE" \
  -e WECHAT_SIGNATURE="$WECHAT_SIGNATURE" \
  -e WECHAT_SERIAL="$WECHAT_SERIAL" \
  tests/load/k6-payment-notify.js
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
- 管理端不能人工确认真实微信支付订单。
- 支付和退款通知按验签租户与商户号绑定订单。
- 重复支付/退款回调不会重复累计积分或恢复库存。
- 并发下单争抢最后一件库存时只允许一单成功。
- 异步退款在成功回调后才恢复库存和积分。
- 多级分类、SKU、图文详情、同商品多 SKU 购物车和服务端搜索。
- 拼团按已支付人数成团、邀请/参团限制、重复购买拦截和超时自动退款。
- 浏览、加购、购买、复购行为以及热榜、推荐和商品榜。
- 会员折扣与包邮结算、收藏、评价、活动库存释放、成交口径和支付对账差异。
- 秒杀队列、门店数据范围、跨门店仓库迁移拦截、通知中心、隐私授权、换货流程和微信官方账单比对。

GitHub Actions 还会执行 Compose 配置校验、镜像构建、空库首启、健康检查、平台管理员登录冒烟测试和 Playwright 浏览器 E2E。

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
