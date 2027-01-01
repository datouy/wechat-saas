# 邻里团

[![CI](https://github.com/datouy/wechat-saas/actions/workflows/ci.yml/badge.svg)](https://github.com/datouy/wechat-saas/actions/workflows/ci.yml)
![Java](https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.5-6DB33F?logo=springboot)
![Vue](https://img.shields.io/badge/Vue-3-42B883?logo=vuedotjs&logoColor=white)
![uni-app](https://img.shields.io/badge/uni--app-微信小程序-07C160)
![MySQL](https://img.shields.io/badge/MySQL-8.4-4479A1?logo=mysql&logoColor=white)
![License](https://img.shields.io/badge/License-Apache_2.0-blue)
![Version](https://img.shields.io/badge/Version-2.0.0-blue)

> 面向社区团购、门店零售和本地生活商户的多租户电商 SaaS。

邻里团将平台管理、商户后台、会员端和微信交易能力放在同一套系统里。平台负责开通和治理商户；商户经营商品、订单、会员、营销和履约；顾客通过微信小程序或 H5 浏览商品、下单支付、到店自提、收货和申请售后。

适用场景包括社区团购、社区零售、门店自提、团长分销、会员复购和多租户 SaaS 交付。

## 新版本特性（v2.0.0）

本版本围绕**安全合规、交易可靠、经营提效和开箱运维**完成了一次系统升级，重点变化如下。

### 安全与隐私

- **登录凭证更安全**：管理台刷新令牌改为 `HttpOnly + Secure + SameSite=Strict` Cookie，浏览器脚本无法读取，长期凭证不再写入 `localStorage`。
- **敏感数据落库加密**：手机号、收货人、详细地址、订单备注、售后原因和提现账户采用 AES-GCM 字段级加密，历史明文数据会在启动时自动迁移。
- **更强的密码策略**：创建和修改密码要求至少 10 位且同时包含字母和数字，并拦截常见弱口令。
- **隐私权利可落地**：会员可以分别控制营销消息与个性化推荐授权，导出完整个人信息副本、注销账号，并查看授权历史。
- **售后凭证更安全**：售后支持按订单商品发起，最多上传 6 张私有图片凭证，仅本人和获授权后台人员可访问。

### 交易与资金可靠性

- **退款状态真实一致**：重构售后与退款状态机，修复嵌套事务导致的“钱已退但页面报失败”、退款后库存虚增和重复退款风险。
- **支付模式不漂移**：订单会固化支付与退款模式，切换 Mock/真实支付后历史订单仍按原模式完成退款，避免假退款和死单。
- **对账更准确**：微信支付官方账单导入与本地流水逐单比对，修正差异计算口径，支持明确的平账结果与退款核对。
- **营销与拼团闭环**：拼团只统计已支付订单，超时未成团会自动关单并处理已支付退款；精准营销按渠道发送且严格校验会员授权。
- **导出与查询更实用**：订单支持精准搜索、中文元金额与北京时间格式的 CSV 导出，并补齐售后、发票、客服等经营流程。

### 经营效率与用户体验

- **管理台焕新**：新增分组侧边栏、今日看板与开店清单，按账号权限和门店范围汇总待办、低库存、售后与消息失败。
- **订单工作台**：支持订单全流程操作、一键自提核销和清晰的退款进度，店员履约更顺手。
- **移动端体验升级**：确认订单页提供完整金额预览，支付后展示自提码，售后可查看退款进度与上传凭证，并统一本地时区显示。
- **微信配置更省心**：微信能力页提供配置自检与中文参数指引，首次并发配置只会生成一条唯一配置。

### 部署与运维

- **生产配置更严格**：生产 Redis 强制口令，日志默认滚动保留；生产模式会拒绝示例密钥、默认密码和 Mock 外部服务。
- **备份更可靠**：备份与恢复支持 manifest、逐文件校验和恢复前安全备份，可选 AES-256-CBC/PBKDF2 加密与异地副本。
- **可观测性增强**：提供 Prometheus 告警规则，覆盖服务不可用、5xx 比例、P95 延迟、JVM 堆内存和数据库连接池等待。
- **数据库平滑升级**：内置 `V29`、`V30` Flyway 迁移，自动完成企业治理字段与订单售后对账字段升级。

> 升级前请阅读生产部署指南并先备份数据库；从旧版本升级后首次启动会自动执行 `V29`、`V30` 迁移。

## 项目概览

| 角色 | 使用入口 | 主要工作 |
| --- | --- | --- |
| 平台管理员 | 管理台 | 创建、启停和配置商户，管理租户套餐与配额 |
| 商户负责人 | 管理台 | 经营商品、订单、会员、营销、门店、财务和员工 |
| 店员与履约人员 | 管理台或扫码工作台 | 处理订单、发货、自提核销、售后和客服 |
| 会员与顾客 | 微信小程序、H5 | 浏览商品、下单支付、参与活动、查看订单和售后 |

### 从开店到复购

~~~mermaid
flowchart LR
    A[平台开通商户] --> B[商户配置门店与员工]
    B --> C[发布商品和营销活动]
    C --> D[顾客浏览、加购、下单]
    D --> E[微信支付]
    E --> F[配送或到店自提]
    F --> G[评价、售后、复购]
    G --> H[会员增长与经营分析]
~~~

## 功能总览

| 模块 | 商户可以使用什么 | 会员可以获得什么 |
| --- | --- | --- |
| 平台与租户 | 商户开通、停用、套餐配额、平台账号、租户级微信配置 | 独立品牌与商户数据 |
| 门店与权限 | 多门店、仓库、门店库存、员工账号、角色权限、数据范围、审计 | 门店与自提点选择、配送服务 |
| 商品中心 | 多级分类、SKU、图片、规格、售价、库存、上下架、搜索排序、CSV 批量导入 | 商品详情、多规格选择、收藏、热榜和推荐 |
| 交易订单 | 购物车、优惠券、满减、会员折扣、订单、退款、导出和批量发货 | 下单、微信支付、查看物流和退款进度 |
| 履约售后 | 快递、电子面单、自提核销、扫码工作台、售后、换货、发票和客服 | 快递轨迹、自提码、退货寄回、换货、发票和评价 |
| 会员运营 | 等级、积分、积分商城、标签、人群圈选、站内信、短信和订阅消息 | 成长等级、积分兑换、优惠券、消息和专属权益 |
| 营销增长 | 团购、秒杀、预售、砍价、满减、榜单和精准营销 | 拼团、邀请、限时活动、优惠和分享海报 |
| 店铺与内容 | 首页 Banner、专题页、内容种草、商品关联和可视化装修 | 品牌首页、专题页、种草内容和商品跳转 |
| 社区与服务 | 社区、自提点、团长、佣金、预约、问卷和客服会话 | 预约服务、问卷反馈、团长钱包和在线咨询 |
| 微信能力 | 小程序登录、JSAPI 支付、退款、订阅消息和支付账单 | 微信登录、支付、消息提醒和退款结果 |
| 财务经营 | 支付对账、官方账单比对、佣金提现、转化漏斗和活动 ROI | 清楚查看订单、退款和消费记录 |
| 安全治理 | 风控规则、敏感配置加密、隐私授权、审计日志、登录设备管理与租户隔离 | 隐私授权、撤回、登录设备查看与账户安全 |

## 核心功能

### 1. 多租户平台管理

- 平台管理员可以创建商户，并为商户设置负责人账号。
- 每个租户独立维护商品、订单、会员、员工、门店、微信配置和经营数据。
- 租户套餐可以限制会员数、商品数、员工数、门店数和素材空间。
- 平台可以停用或恢复租户，系统会在请求时校验租户状态和有效期。
- 商户敏感配置加密保存，接口从登录令牌识别租户，不能通过前端参数切换租户。

### 2. 商品、门店与库存

- 商品支持多级分类、主图、轮播图、图文详情、单位、简介和上下架状态。
- 一个商品可以包含多个规格，每个 SKU 独立维护编码、价格、原价、库存、销量和图片。
- 管理台支持关键词、分类、在售状态、低库存、销量和价格筛选。
- 支持下载中文 CSV 模板并批量导入商品；可读取 UTF-8 与 Excel 常见的 GB18030/GBK 编码，先整批校验再原子写入，逐行提示分类、价格、库存、重复 SKU 和套餐配额问题。
- 会员端支持分类浏览、搜索、销量/价格/最新排序和分页加载。
- 支持门店、仓库和仓库 SKU 库存；员工可绑定数据门店，避免跨店查看和操作订单。
- 订单会记录履约门店和仓库，取消、退款和库存调整都会更新库存记录。

### 3. 交易、支付与履约

- 会员可以跨 SKU 加购，选择地址、配送或自提方式后提交订单。
- 结算支持优惠券、满减、活动价、会员等级折扣和包邮规则，并保存订单优惠快照。
- 支持 Mock 支付和真实微信 JSAPI 支付，支付与退款回调具备幂等处理。
- 支付成功后才处理积分、销量、优惠券和消息通知，重复回调不会重复记账。
- 支持订单取消、超时关闭、部分退款、全额退款、批量发货和 CSV 导出。
- 配送订单可以记录物流公司和单号；电子面单可回写物流信息并同步轨迹。
- 自提订单支付后生成核销码和二维码；店员可在扫码工作台完成核销，重复核销会被拦截。

### 4. 售后、发票与客服

- 售后支持仅退款、退货退款、换货和投诉建议。
- 退货退款包含审核、寄回、商家收货和退款处理；换货包含寄回和重新发货。
- 售后默认带 SLA 计时，超时未处理会进入预警。
- 售后可以按订单商品发起；会员可上传最多 6 张私有图片凭证，只有本人和获授权后台人员可以读取。
- 会员可以提交电子发票申请，商户录入发票号码和下载地址后回传。
- 已完成订单可以评价商品，商户可以审核和回复评价。
- 在线客服保存完整会话，商户在管理台集中回复，会员在移动端查看消息。
- 会员还支持收藏商品、查看物流轨迹和生成商品分享海报。

### 5. 会员与精准营销

- 会员等级根据累计消费和订单数升级，可配置折扣、积分倍率、包邮和权益说明。
- 积分支持获得、扣减和流水；积分商城可以配置商品、库存和兑换状态。
- 会员标签支持创建、批量替换和筛选。
- 可以按全部会员、会员等级、会员标签和复购会员圈选营销人群。
- 精准营销活动可以分别选择站内信、微信订阅消息和短信渠道并附带优惠券，只向已单独同意营销消息的会员发送；手工通知同样校验营销授权。
- 订单支付、退款和营销群发会自动生成消息记录，会员端显示未读数。

### 6. 营销活动与社区增长

- 拼团支持活动、SKU、邀请码、团长开团、好友参团和成团人数。
- 团购只统计已支付订单；超时未成团会关闭未支付订单并处理已支付退款。
- 秒杀支持 Redis 原子预扣、限购、请求队列、数据库恢复和库存回补。
- 预售、砍价和满减支持活动时间、活动价或优惠金额、库存和每人限购。
- 榜单支持商品成交、团长佣金、会员消费和社区成交四类排行。
- 移动端提供今日热榜和个性化推荐；会员可单独关闭个性化推荐，关闭后使用通用热销榜且不再保存与该会员关联的行为事件。
- 社区模块可以维护社区、自提点、团长、佣金和提现审核。
- 预约模块可以配置服务时段和名额；问卷模块支持管理端发布和会员提交。

### 7. 店铺装修与内容运营

- 首页 Banner 支持图片、跳转、排序和启停。
- 专题页支持首屏、图片、商品、图文和公告区块，可排序并进行手机端预览。
- 内容种草支持封面、摘要、富文本和关联商品。
- 移动端首页、专题页和内容详情会读取当前租户的装修数据。
- 商品、活动、专题和内容可以互相跳转，形成从浏览到下单的完整链路。

### 8. 微信小程序能力

- 支持微信登录，并可根据租户配置使用 Mock 登录进行本地演示。
- 支持真实微信支付、主动查询支付结果，以及支付和退款回调。
- 支持会员订阅消息、营销消息、站内信和短信统一投递。
- 可以导入微信支付官方交易账单，与本地支付流水逐单比对。
- 微信 AppID、AppSecret、商户号、APIv3 密钥和证书按租户独立配置。
- 详细配置见 [微信与小程序接入](docs/wechat.md)。

### 9. 财务、经营分析与治理

- 支付流水按订单支付和退款事件记账，汇总收款、退款和净入账。
- 对账页面可以查看应收、实收、退款和差异，并比对微信官方账单。
- 团长佣金支持待结算、可提现、冻结和已提现状态，提现需要审核。
- 经营分析展示浏览、加购、下单、支付漏斗，以及复购率、成交会员和净成交额。
- 活动 ROI 覆盖秒杀、预售、砍价和满减。
- 风控规则覆盖优惠券领取、砍价助力、积分兑换、退款和秒杀下单。
- 隐私授权按范围生效，营销和个性化推荐分别可选；会员可以导出完整个人信息副本、注销账号，系统会删除可删除的数据并匿名化依法留存的订单、退款和发票字段。
- 员工账号、角色权限、数据门店和审计日志共同控制后台访问。
- 管理台刷新令牌只通过 `HttpOnly + Secure + SameSite=Strict` Cookie 传递，浏览器脚本无法读取；长期登录凭证不再写入 `localStorage`。
- 手机号、收货人、详细地址、订单备注、售后原因和提现账户使用 AES-GCM 字段级加密，旧明文数据会在启动时自动迁移。
- 密码创建和修改要求至少 10 位并同时包含字母、数字，拒绝常见弱口令片段。
- 账号安全页可查看当前账号的登录设备、登录 IP 和最近活动时间，支持立即下线单个设备或全部其他设备；会话撤销会同时使对应访问令牌失效。
- 今日看板会按账号权限和门店数据范围汇总待履约订单、售后、客服消息、低库存、消息投递失败和提现审核，并根据商户实际配置生成开店清单。

## 管理台功能导览

| 页面 | 地址 | 功能 |
| --- | --- | --- |
| 今日看板 | <code>/dashboard</code> | 经营指标、按权限和门店汇总的待办、开店清单与最近订单 |
| 平台租户 | <code>/platform/tenants</code> | 商户创建、启停、套餐和配额 |
| 商品与分类 | <code>/products</code>、<code>/categories</code> | 商品、SKU、分类、库存和上下架 |
| 订单 | <code>/orders</code> | 订单详情、支付、发货、退款、导出和核销 |
| 履约与售后 | <code>/operations</code> | 运费、物流、售后、客服、评价和发票 |
| 扫码核销 | <code>/staff-verify</code> | 摄像头扫码和手工核销 |
| 会员与营销 | <code>/members</code>、<code>/membership</code> | 会员、等级、积分、标签和定向营销 |
| 活动运营 | <code>/marketing</code>、<code>/group-buys</code> | 秒杀、预售、砍价、满减和拼团 |
| 店铺装修 | <code>/storefront</code> | Banner、专题页和内容种草 |
| 社区服务 | <code>/community</code>、<code>/appointments</code>、<code>/forms</code> | 社区、团长、预约和问卷 |
| 榜单 | <code>/rankings</code> | 四类榜单配置和实时预览 |
| 多门店 | <code>/stores</code> | 门店、仓库、库存和套餐用量 |
| 微信能力 | <code>/wechat</code> | 小程序和微信支付配置 |
| 消息中心 | <code>/notifications</code> | 站内信、微信和短信投递记录 |
| 财务结算 | <code>/finance</code> | 对账、官方账单、佣金和提现 |
| 经营分析 | <code>/analytics</code> | 转化漏斗、复购和活动 ROI |
| 风控隐私 | <code>/governance</code> | 风险事件、规则和授权记录 |
| 员工与审计 | <code>/users</code>、<code>/audit</code> | 员工、权限覆盖和操作日志 |

## 小程序与 H5 功能导览

| 场景 | 页面 |
| --- | --- |
| 逛店 | 首页、社区好物、商品详情、专题页、邻里内容、今日热榜、为你推荐 |
| 下单 | 购物车、确认订单、收货地址、优惠券、微信支付 |
| 履约 | 我的订单、物流轨迹、自提码、电子发票、售后与退货物流 |
| 会员 | 会员中心、积分商城、限时活动、收藏、商品评价、消息中心 |
| 互动 | 社区团购、预约服务、问卷反馈、在线客服、分享海报 |
| 团长 | 团长钱包、佣金记录和提现申请 |

## 技术架构

### 后端模块

| 模块 | 职责 |
| --- | --- |
| <code>wcs-admin</code> | Spring Boot 启动入口、系统配置、迁移、种子数据和看板 |
| <code>wcs-common</code> | 公共响应、异常、分页和校验模型 |
| <code>wcs-framework</code> | JWT、安全过滤链、租户访问控制和敏感配置加密 |
| <code>wcs-system</code> | 租户、员工、会员、权限、审计和微信配置 |
| <code>wcs-commerce</code> | 商品、库存、购物车、订单、支付、营销、财务和售后 |
| <code>wcs-engagement</code> | 团购、社区、团长、预约、问卷和榜单 |
| <code>wcs-wechat</code> | 微信登录、支付、退款、订阅消息、通知和对账 |
| <code>wcs-ui</code> | Vue 3 管理台 |
| <code>wcs-mobile</code> | uni-app 会员端，支持 H5 和微信小程序 |
| <code>sql</code> | 数据库初始化与版本迁移 |
| <code>deploy</code> | Caddy 反向代理和 HTTPS 配置 |

### 技术栈

| 层级 | 技术 |
| --- | --- |
| 后端 | Java 21、Spring Boot 3.5、Spring Security、Spring Data JPA、Flyway |
| 数据 | MySQL 8.4、Redis 7、Hibernate |
| 管理台 | Vue 3、Vite、TypeScript、Element Plus、Pinia |
| 会员端 | uni-app、Vue 3、微信小程序、H5 |
| 文件与部署 | MinIO、Docker Compose、Caddy |
| 外部能力 | 微信登录、微信支付、订阅消息、快递查询与电子面单、HTTP 短信网关 |

### 关键可靠性设计

| 能力 | 实现方式 |
| --- | --- |
| 租户隔离 | 从 JWT 获取租户，服务层按租户查询和写入 |
| 支付幂等 | 状态机、幂等键和微信签名回调统一处理 |
| 库存并发 | 事务、条件更新和库存流水 |
| 秒杀削峰 | Redis Lua、Redis Stream、数据库队列和补偿任务 |
| 异步通知 | Outbox、投递状态和失败重试 |
| 敏感配置 | AES-GCM 加密租户微信密钥和证书 |
| 权限控制 | 角色、权限目录、门店数据范围和负责人保护 |
| 可观测性 | Actuator 健康检查、结构化日志和 Prometheus 指标 |

## 快速体验

### 环境要求

- Docker
- Docker Compose v2

演示环境会自动执行数据库迁移，并生成示例商品、会员、订单和营销数据。

### Linux 与 macOS

~~~bash
git clone https://github.com/datouy/wechat-saas.git
cd wechat-saas
chmod +x scripts/start-demo.sh
./scripts/start-demo.sh
~~~

### Windows PowerShell

~~~powershell
git clone https://github.com/datouy/wechat-saas.git
cd wechat-saas
./scripts/start-demo.ps1
~~~

第一次运行会生成已被 Git 忽略的 <code>.env.demo</code>，其中保存演示管理员和平台管理员密码。再次运行会复用该文件。

### 访问地址

| 入口 | 地址 | 演示账号 |
| --- | --- | --- |
| 商户管理台 | <http://127.0.0.1:15173> | 租户 <code>t-default</code>，账号 <code>admin</code> |
| 会员 H5 | <http://127.0.0.1:15174> | 与商户管理台共用演示会员数据 |
| 商户后台 API | <http://127.0.0.1:18080> | 健康检查 <http://127.0.0.1:18080/actuator/health/readiness> |
| 平台管理 | <http://127.0.0.1:15173> | 租户 <code>t-platform</code>，账号 <code>platform</code> |

两个账号的密码由启动脚本输出，也已写入 <code>.env.demo</code>。演示环境使用 Mock 微信登录、Mock 支付、本地素材存储和 Mock 物流/短信，可以完整体验本地下单和履约流程。

### 停止与重置

~~~bash
docker compose --env-file .env.demo -f docker-compose.demo.yml down
~~~

恢复初始演示数据时，删除数据卷和 <code>.env.demo</code> 后重新启动：

~~~bash
docker compose --env-file .env.demo -f docker-compose.demo.yml down -v
rm .env.demo
./scripts/start-demo.sh
~~~

## 本地开发

| 工具 | 版本要求 |
| --- | --- |
| JDK | 21 |
| Maven | 3.9 或更高 |
| Node.js | 22.12 或更高 |
| Docker | 当前稳定版 |
| Docker Compose | v2 |

### 启动开发依赖和后端

~~~powershell
Copy-Item .env.example .env
$env:APP_SEED_ADMIN_PASSWORD = "请替换为至少12位的随机密码"
$env:APP_SEED_PLATFORM_PASSWORD = "请替换为另一个至少12位的随机密码"
docker compose -f docker-compose.yml -f docker-compose.dev.yml up -d --build mysql redis wcs-admin
~~~

开发模式默认使用本地素材存储、Mock 支付、Mock 物流和 Mock 短信，种子数据只在非生产环境且启用种子时创建。

仓库根目录提供 `.nvmrc` 和 `.node-version`。管理台脚本会先检查 Node.js 版本，版本不满足时给出明确中文提示，避免在旧版 Node.js 上直接落到构建器报错。

### 启动管理台

~~~bash
cd wcs-ui
npm ci
npm run dev
~~~

访问 <http://127.0.0.1:5173>。Vite 会将 <code>/api</code> 代理到本地后端。

### 启动会员 H5

~~~bash
cd wcs-mobile
npm ci
npm run dev:h5
~~~

访问 <http://127.0.0.1:5174>。

更完整的本地开发说明见 [开发指南](docs/development.md)。

## 构建与打包

构建环境：JDK 21、Maven 3.9+、Node.js 22.12+。项目版本为 `2.0.0`。

### 后端可执行 JAR

~~~bash
mvn -B clean package
~~~

产物为 `wcs-admin/target/wcs-admin.jar`。如需跳过测试只打包，可使用 `mvn -B clean package -DskipTests`。

### 管理台

~~~bash
cd wcs-ui
npm ci
npm run check
~~~

`npm run check` 会先执行 TypeScript 类型检查，再生成生产静态资源到 `wcs-ui/dist/`。

### 会员 H5 与微信小程序

~~~bash
cd wcs-mobile
npm ci
npm test
npm run build:h5
npm run build:mp-weixin
~~~

构建产物分别位于 `wcs-mobile/dist/build/h5/` 和 `wcs-mobile/dist/build/mp-weixin/`。微信小程序产物使用微信开发者工具打开，配置合法域名后上传审版。

### 发布包内容

发布压缩包包含后端 JAR、管理台静态资源、移动端 H5、微信小程序构建产物，以及 `deploy/`、`sql/`、`scripts/`、`docker-compose*.yml`、`.env.example`、`README.md` 和 `LICENSE`。生成的本地产物统一放在被 Git 忽略的 `release/` 目录，不进入代码仓库。

## 微信小程序

设置生产接口地址和租户标识：

~~~bash
cd wcs-mobile
cp .env.production.example .env.production
~~~

~~~dotenv
VITE_API_BASE=https://你的域名/api
VITE_BASE=/
VITE_DEFAULT_TENANT=你的商户租户标识
VITE_ALLOW_MOCK_LOGIN=false
~~~

构建微信小程序：

~~~bash
npm ci
npm run build:mp-weixin
~~~

产物目录为 <code>wcs-mobile/dist/build/mp-weixin</code>。使用微信开发者工具打开并上传，同时在微信公众平台配置合法 request 域名、小程序登录和支付权限。

真实微信支付还需要：

- 在服务器环境变量中开启 <code>APP_WECHAT_REAL_PAYMENT_ENABLED=true</code>。
- 在管理台“微信能力”中配置当前租户的 AppID、AppSecret、商户号、APIv3 密钥和证书。
- 配置支付回调 <code>https://你的域名/api/wx/pay/notify</code>。
- 配置或自动生成退款回调 <code>https://你的域名/api/wx/refund/notify</code>。
- 完成小额支付、重复回调、部分退款和全额退款联调。

完整步骤见 [微信与小程序接入](docs/wechat.md)。

## 生产部署

生产环境使用 <code>prod</code> Profile、Docker Compose 和 Caddy。Caddy 负责域名、HTTPS、管理台、移动端 H5 和 API 反向代理。

~~~bash
git clone https://github.com/datouy/wechat-saas.git
cd wechat-saas
cp .env.example .env
docker compose up -d --build
docker compose ps
~~~

部署前至少需要配置：

| 配置 | 说明 |
| --- | --- |
| <code>APP_DOMAIN</code> | 已解析到服务器的域名 |
| <code>APP_CORS_ALLOWED_ORIGINS</code> | 管理台和移动端的 HTTPS 来源 |
| <code>MYSQL_*</code> | 数据库名、普通账号和两组独立强密码 |
| <code>APP_JWT_SECRET</code> | 至少 32 字节的 JWT 签名密钥 |
| <code>APP_SECURITY_SECRET_ENCRYPTION_KEY</code> | 至少 32 字节的租户敏感配置加密密钥 |
| <code>APP_OBSERVABILITY_METRICS_TOKEN</code> | Prometheus 抓取令牌；至少 24 位随机字符。留空时仅平台管理员 JWT 可读取指标 |
| <code>APP_BOOTSTRAP_PLATFORM_*</code> | 空库首启时创建平台管理员 |
| MinIO 配置 | 生产素材存储账号、密码和 Bucket |
| 物流与短信配置 | 生产不允许使用 Mock，需要真实服务凭据 |
| 微信支付开关 | 完成租户支付配置后再开启 |

访问地址：

- 管理台：<code>https://你的域名/</code>
- 会员 H5：<code>https://你的域名/mobile/</code>
- API：<code>https://你的域名/api</code>

首次启动会执行数据库迁移、创建平台管理员并申请 HTTPS 证书。平台管理员登录后进入“平台租户”创建商户，再把租户标识、负责人账号和密码交给商户。

生产模式会拒绝示例密钥、默认密码、演示种子、Mock 登录、Mock 支付、Mock 物流和 Mock 短信等明显不安全的配置。完整环境变量、HTTPS、首启管理员、备份和排障步骤见 [生产部署指南](docs/deployment.md)。

备份和恢复使用 <code>scripts/backup.sh</code>、<code>scripts/restore.sh</code>，会生成 manifest 和逐文件 checksum，并在恢复前自动创建安全备份；配置密钥文件后可使用 AES-256-CBC/PBKDF2 加密，配置异地目录后会复制完整备份。后端在 Compose 内网提供受令牌保护的 Prometheus 指标，生产日志使用 JSON 并支持 <code>X-Request-Id</code> 关联，Compose 日志默认滚动保留。管理台与移动端由 Nginx 提供压缩、静态资源长期缓存、CSP 与安全响应头，API 响应默认禁止浏览器缓存。Prometheus 告警规则见 `deploy/monitoring/prometheus-alerts.yml`。

## 测试与验证

~~~bash
mvn test
cd wcs-ui && npm ci && npm run check
cd ../wcs-mobile && npm ci && npm run build:h5 && npm run build:mp-weixin
~~~

Docker 演示栈运行后，可以进一步验证真实管理台登录、商品与订单查询、自提核销和浏览器流程。本机已有 Chromium 时，可通过 <code>E2E_CHROMIUM_EXECUTABLE</code> 指定浏览器路径，避免测试运行器重复下载。

GitHub Actions 会检查后端测试、前端构建、Shell 脚本、Compose 配置、严格生产模式启动、健康检查、平台管理员登录、依赖审查、SBOM 和 Trivy 漏洞扫描。

### 已验证范围与未验证边界

当前自动化回归覆盖鉴权会话、租户隔离、配额并发、订阅生命周期、通知 Outbox、支付回调幂等、事务可靠性、可观测性和备份恢复脚本。前端管理台类型检查、H5 构建和微信小程序构建也已通过。

以下内容仍需要真实环境或设备联调，不能由 H2、Mock 或编译结果代替：

- 真实微信小程序登录、JSAPI 支付、退款回调和对账。
- 平台管理员 TOTP 在真实认证器上的注册与恢复流程。
- 真实订阅消息、短信、快递 100 和电子面单供应商。
- 生产 MySQL 的 Flyway 升级演练、双实例 Redis 定时锁和故障切换。
- 生产 MinIO 持久卷的灾难恢复及浏览器端完整业务 E2E。

## 目录结构

~~~text
wechat-saas/
├── wcs-admin/             Spring Boot 启动入口、配置和看板
├── wcs-common/            公共代码
├── wcs-framework/         安全、JWT、租户和加密
├── wcs-system/            租户、账号、会员、审计和微信配置
├── wcs-commerce/          商品、订单、营销、履约、财务和售后
├── wcs-engagement/        团购、社区、预约、问卷和榜单
├── wcs-wechat/            微信登录、支付、通知和对账
├── wcs-ui/                Vue 3 管理台
├── wcs-mobile/            uni-app 小程序与 H5
├── sql/                   数据库迁移
├── deploy/                Caddy、MinIO 和 systemd 部署配置
├── scripts/               演示、备份和恢复脚本
└── tests/                 压测和测试辅助代码
~~~

## 文档

- [功能说明](#核心功能)
- [快速体验](#快速体验)
- [本地开发](docs/development.md)
- [微信与小程序接入](docs/wechat.md)
- [生产部署](docs/deployment.md)
- [2026-12-18 优化与验证记录](docs/optimization-2026-12-18.md)

## 常见问题

### 管理台打不开

先检查容器状态和健康检查：

~~~powershell
docker compose --env-file .env.demo -f docker-compose.demo.yml ps
curl.exe http://127.0.0.1:18080/actuator/health/readiness
~~~

### 登录账号或密码不正确

查看启动脚本输出的密码，或读取本机 <code>.env.demo</code>。商户账号为 <code>t-default / admin</code>，平台账号为 <code>t-platform / platform</code>。

### 支付成功但订单仍显示待支付

检查微信支付回调是否能从公网访问，并查看后端支付回调日志。真实支付联调步骤见 [微信与小程序接入](docs/wechat.md)。

### 生产服务启动失败

生产模式启用配置门禁。依次检查 JWT 密钥、配置加密密钥、数据库密码、微信配置、物流、短信、MinIO 和 CORS 是否已替换示例值。排查步骤见 [生产部署指南](docs/deployment.md)。

## 许可证

项目采用 [Apache License 2.0](./LICENSE)。
