# wechat-saas 项目优化与验证报告

日期：2026-12-16
工作目录：`E:\project\Dtou\wechat-saas`

## 结论摘要

本轮在保留现有未提交改动的前提下，完成了一轮面向中文用户、覆盖后端认证、管理台、移动端交易链路、构建部署和依赖安全的系统优化。

- 后端 Maven 全量测试：**63 个测试全部通过**，0 失败、0 错误、0 跳过。
- 移动端：**H5 与微信小程序两端生产构建均通过**。
- 管理台：TypeScript 类型检查与 Vite 生产构建通过，共转换 1590 个模块。
- 真实演示栈：MySQL、Redis、后端、管理台、移动端 5 个容器全部健康。
- API 实测：**12 项通过**，覆盖登录、租户隔离、刷新令牌轮换、微信登录与退出撤销。
- 浏览器实测：**11 条关键用户路径通过**，管理台、平台端和移动端 H5 均无控制台错误。
- 生产依赖审计：管理台与移动端均为 **0 个生产依赖漏洞**。
- 工作区边界：**未执行 commit，未执行 push**，没有覆盖或清理原有未提交改动。

## 一、主要优化

### 1. 登录、会话与账号安全

- 管理端与微信端 refresh token 继续使用一次性轮换机制；重放旧令牌返回 `401 / REFRESH_INVALID`。
- 新增微信退出接口 `POST /api/wx/logout`，无需携带 Access Token 即可凭 refresh token 撤销会话。
- 管理台启动时先恢复本地登录态，再安装路由，避免刷新页面后因鉴权状态尚未恢复而被误跳登录页。
- 修复移动端 H5 启动场景误判：uni-app 的启动场景值 `1001` 曾被当成商户编码，导致 H5 微信登录请求不存在的租户。现在仅将小程序码 `query.scene` 作为业务场景，兼容非数字的字符串入口。
- 微信退出请求不参与 Access Token 自动刷新，避免“退出时又刷新出可用会话”的异常路径。

### 2. 中文体验与状态表达

- 管理台接入 Element Plus 中文语言包，分页从 `Total / page` 统一为“共 X 条 / X 条/页”，日期选择器等组件同步中文化。
- 平台租户列表的套餐代码由 `STANDARD / PROFESSIONAL / ENTERPRISE` 映射为“标准版 / 专业版 / 企业版”。
- 风控事件对象类型、隐私授权范围与状态、订单状态、支付方式、物流状态、售后状态、内容区块类型等统一改为中文。
- 管理台和移动端残留的英文 eyebrow、开发提示、主题 fallback 等用户可见文案已中文化。
- 订单 `PAID` 状态统一展示为“待发货”，避免把“已支付”和“待履约”混为一谈。

### 3. 移动端交易链路可靠性

- 商品列表：修复加载失败后页码提前递增导致跳页的问题，增加请求序号防竞态；失败时不再误显示“没有找到匹配商品”。
- 商品详情：库存为 0 或 SKU 禁用时禁止购买；数量不超过库存；切换 SKU 重置并钳制数量；原价只在高于现价时显示；收藏和评价接口失败不再拖垮商品详情。
- 购物车：增加删除确认、库存校验、操作锁和静默刷新，结算前拦截失效或库存不足商品。
- 确认订单：修复“订单创建成功但清空购物车失败时误报下单失败”的问题；秒杀轮询遇到临时网络错误继续重试；增加加载、错误和重试状态。
- 地址、发票、钱包、优惠券、消息、预约、售后、活动、会员、收藏、隐私、专题、海报等页面增加加载错误、空状态、重试或防重复提交能力。
- 地址表单增加 11 位中国大陆手机号校验、默认地址开关和保存前去空格。
- 团长钱包提现金额限制为最多两位小数、大于 0 且不超过可提现余额。
- 首页、订单页和“我的”页改为 `onShow` 刷新，返回页面后数据不会停留在旧状态。

### 4. 管理台与平台运营能力

- 统一导航可见性、路由权限和登录态恢复逻辑，平台管理员与商户角色的页面边界更清晰。
- 平台租户列表改为服务端分页、筛选和统计，不再只过滤当前已加载的一页数据。
- 补齐租户套餐配额、订阅账单、续费账单生成、确认收款、自动续费和生命周期状态操作入口。
- 风控与隐私、订单履约、商品中心、社区会员等核心页面统一中文标题和状态表达。

### 5. 构建与部署优化

- 为 `wcs-ui` 和 `wcs-mobile` 增加 `.dockerignore`，排除本机 `node_modules`、`dist`、日志和环境文件。
- 修复前端 Docker 构建会把宿主机依赖复制进容器、覆盖 Linux 依赖的问题。
- 移动端构建上下文从约 **186 MB** 降到约 **0.5 MB**；管理台从约 **136 MB** 降到约 **0.05 MB**，镜像构建明显更快且跨机器更稳定。
- 移动端将 `@intlify/core-base`、`@intlify/devtools-types`、`@intlify/message-compiler`、`@intlify/shared` 覆盖升级到 `11.5.2`，并同步更新锁文件。

## 二、关键文件

- 微信认证：`wcs-wechat/src/main/java/com/linlituan/saas/wechat/WechatAuthService.java`、`WechatLoginController.java`、`WechatDtos.java`
- 管理台入口与国际化：`wcs-ui/src/main.ts`、`wcs-ui/src/utils/labels.ts`
- 管理台治理与平台页：`wcs-ui/src/views/GovernanceView.vue`、`PlatformTenantsView.vue`、`StoreOperationsView.vue`
- 移动端入口：`wcs-mobile/App.vue`
- 移动端交易页面：`pages/products/products.vue`、`pages/product-detail/product-detail.vue`、`pages/cart/cart.vue`、`pages/checkout/checkout.vue`
- 移动端账号与会员页面：`pages/login/login.vue`、`pages/mine/mine.vue`、`pages/orders/orders.vue`、`pages/leader-wallet/leader-wallet.vue`
- 构建边界：`wcs-ui/.dockerignore`、`wcs-mobile/.dockerignore`
- 依赖覆盖：`wcs-mobile/package.json`、`wcs-mobile/package-lock.json`

## 三、验证记录

### 1. 自动化测试与生产构建

| 项目 | 命令 | 结果 |
| --- | --- | --- |
| 后端全量测试 | `docker run --rm -v "E:\project\Dtou\wechat-saas:/workspace" -v wechat-saas-m2:/root/.m2 -w /workspace maven:3.9-eclipse-temurin-21 mvn -B test` | **63 tests，0 failures，0 errors，0 skipped，BUILD SUCCESS** |
| 管理台类型检查与构建 | `npm run check`（`wcs-ui`） | **通过，1590 modules transformed** |
| 移动端 H5 | `npm run build:h5`（`wcs-mobile`） | **通过** |
| 移动端微信小程序 | `npm run build:mp-weixin`（`wcs-mobile`） | **通过** |
| 差异检查 | `git diff --check` | **无空白或冲突标记问题** |

### 2. 演示栈 API 实测

演示栈通过 `docker compose --env-file .env.demo -f docker-compose.demo.yml up -d --build` 重建，以下 12 项均通过：

1. `/actuator/health/readiness` 返回 `UP`。
2. 商户管理员登录成功，角色为 `OWNER`。
3. 平台管理员登录成功，角色为 `PLATFORM_ADMIN`。
4. `/api/platform/tenants` 返回 200。
5. `/api/admin/dashboard` 返回 200。
6. `/api/admin/products?page=1&size=5` 返回 200。
7. `/api/admin/orders?page=1&size=5` 返回 200。
8. `/api/admin/members?page=1&size=5` 返回 200。
9. 管理端 refresh token 轮换成功，新令牌不同于旧令牌。
10. 旧管理端 refresh token 重放返回 `401 / REFRESH_INVALID`。
11. `/api/wx/login` 模拟微信登录成功，返回 token、refresh token、member、tenant 和 mock 标记。
12. `/api/wx/logout` 无需 Authorization 即撤销 refresh token，随后刷新返回 `401 / REFRESH_INVALID`。

### 3. 浏览器真实路径

使用本机 Playwright Chromium 对最新演示镜像进行真实交互，共 11 条路径通过，并监听所有页面错误与控制台错误，结果均为 0：

| 端 | 路径 | 结果 |
| --- | --- | --- |
| 管理台商户端 | `/login -> /dashboard` | 登录、经营看板、指标卡加载成功 |
| 管理台商户端 | `/products` | 商品中心正常显示 |
| 管理台商户端 | `/orders` | 订单履约正常显示 |
| 管理台商户端 | `/members` | 社区会员正常显示 |
| 管理台商户端 | `/governance` | 风控与隐私正常显示，未出现英文对象类型 |
| 管理台平台端 | `/login -> /platform/tenants` | 租户列表、中文分页、中文套餐名称正常 |
| 移动端 H5 | `/pages/login/login -> 首页` | 模拟微信登录成功，中文首页加载 |
| 移动端 H5 | `/pages/products/products` | 商品列表加载成功 |
| 移动端 H5 | `/pages/product-detail/product-detail` | 商品详情与加入购物车成功 |
| 移动端 H5 | `/pages/cart/cart -> /pages/checkout/checkout` | 购物车加载并可进入确认订单 |
| 移动端 H5 | `/pages/mine/mine -> /pages/login/login` | 确认退出后回到登录页 |

### 4. 演示容器状态

| 容器 | 地址 | 状态 |
| --- | --- | --- |
| `wechat-saas-demo-wcs-admin-1` | `127.0.0.1:18080` | healthy |
| `wechat-saas-demo-wcs-ui-1` | `127.0.0.1:15173` | healthy |
| `wechat-saas-demo-wcs-mobile-1` | `127.0.0.1:15174` | healthy |
| `wechat-saas-demo-mysql-1` | 内部 3306 | healthy |
| `wechat-saas-demo-redis-1` | 内部 6379 | healthy |

后端最近 400 行日志未发现 `ERROR`、`Exception` 或 `Caused by`。

## 四、依赖安全

| 项目 | 生产依赖审计 `--omit=dev` | 含开发依赖审计 |
| --- | --- | --- |
| `wcs-ui` | **0 vulnerabilities** | 5 个，均为 Vite / Vue 语言工具链开发依赖 |
| `wcs-mobile` | **0 vulnerabilities** | 10 个，集中在 Vite、uni-app 构建插件及 Express 工具链 |

生产包没有已知审计漏洞。开发工具链中的剩余风险主要来自 Vite 5 和 uni-app 构建链，自动修复会要求跨主版本升级，可能破坏 uni-app 编译兼容性；本轮没有盲目执行 `npm audit fix --force`，应在单独兼容性分支升级后回归 H5 与微信小程序构建。

## 五、真实边界

- 当前演示环境使用 `APP_WECHAT_MOCK=true`、模拟短信、模拟物流和模拟支付，验证的是完整应用链路与错误处理，不代表真实微信支付、短信、物流或订阅消息已经完成外部联调。
- 真实微信登录、真实支付回调、退款原路退回、短信签名模板、快递公司和订阅消息模板需要在对应商户资质与生产密钥就绪后单独验收。
- 本轮验证没有修改 `.env.demo` 中的本机凭据，也没有把任何密码或令牌写入报告。

## 六、界面截图

### 管理台经营看板

![管理台经营看板](optimization-2026-12-16-assets/admin-dashboard.png)

### 管理台风控与隐私

![管理台风控与隐私](optimization-2026-12-16-assets/admin-governance.png)

### 平台租户管理

![平台租户管理](optimization-2026-12-16-assets/platform-tenants.png)

### 移动端首页

![移动端首页](optimization-2026-12-16-assets/mobile-home.png)

### 移动端商品列表

![移动端商品列表](optimization-2026-12-16-assets/mobile-products.png)

### 移动端确认订单

![移动端确认订单](optimization-2026-12-16-assets/mobile-checkout.png)

### 移动端个人中心

![移动端个人中心](optimization-2026-12-16-assets/mobile-mine.png)

## 七、复现方式

```powershell
# 重建并启动演示栈
docker compose --env-file .env.demo -f docker-compose.demo.yml up -d --build

# 管理台检查
cd wcs-ui
npm run check

# 移动端检查
cd ..\wcs-mobile
npm run build:h5
npm run build:mp-weixin

# 后端全量测试
cd ..
docker run --rm -v "E:\project\Dtou\wechat-saas:/workspace" -v wechat-saas-m2:/root/.m2 -w /workspace maven:3.9-eclipse-temurin-21 mvn -B test
```

本地访问地址：

- 管理台：`http://127.0.0.1:15173`
- 移动端 H5：`http://127.0.0.1:15174`
- 后端健康检查：`http://127.0.0.1:18080/actuator/health/readiness`
