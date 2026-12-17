# wechat-saas 项目优化与验证记录

日期：2026-12-18；工作目录：`F:\project\Dtou\wechat-saas`

## 结论

在保留原有未提交改动的基础上，本轮完成了认证输入边界、交易并发与幂等、异常中文化、前端构建性能、移动端隐私与弱网恢复、反向代理缓存、安全响应头和部署文档的一轮优化。所有改动整理为一个可独立审查的提交，并在提交前完成了下列验证。

- 后端：`mvn -B clean test` 通过，**77 项测试，0 失败，0 错误，0 跳过**。
- 管理台：TypeScript 检查与 Vite 8 生产构建通过，**全量依赖审计 0 漏洞**。
- 移动端：H5 与微信小程序生产构建均通过，**生产依赖审计 0 漏洞**。
- 浏览器：Playwright 管理台回归通过；另有 16 条真实页面路径与 1 项控制台检查通过，覆盖管理台、平台端和移动端 H5。
- 隐私：关闭 uni-app 默认开启的外部统计上报，构建产物中已不存在统计域名和统计运行时代码。
- 安全：Prometheus 指标改为令牌或平台管理员访问；API 禁止缓存；管理台与移动端增加 CSP、点击劫持、MIME 嗅探与权限策略防护。
- 边界：本机没有 Docker，未重建 MySQL/Redis/MinIO 容器；真实微信支付、退款、物流、短信和订阅消息仍需要外部商户环境联调。

## 一、主要改动

### 1. 构建性能与依赖治理

- 管理台接入 `unplugin-vue-components`，Element Plus 改为按需加载，并保留中文 Locale 配置。
- 升级管理台构建链到 Vite 8.4.4、Vue 插件 6.1.1、TypeScript 6.0.3、vue-tsc 3.4.3 和当前组件解析器。
- Element Plus 主包由 **874.97 kB（gzip 280.48 kB）** 降到 **520.86 kB（gzip 169.70 kB）**，分别减少约 **40.5%** 和 **39.5%**；原来整包导入的 361.43 kB 全局样式改为基础样式和按需组件样式。
- Vite 代理支持 `VITE_API_PROXY_TARGET`，端口冲突时无需改源码。
- 移动端明确关闭 `uniStatistics`。H5 主脚本由 **364,268 字节**降到 **295,113 字节**，减少 69,155 字节，并移除向 DCloud 外部统计端点发送数据的能力。
- 移动端生产构建未配置 `VITE_API_BASE` 时默认请求同源 `/api`；只有开发模式才回落到本机 `127.0.0.1:8080`。

### 2. 中文使用体验与弱网恢复

- 管理端与移动端统一把网络断开、超时、服务 5xx 等底层错误转换为可理解的中文提示，不再把 `Network Error`、`Request failed with status code 500` 等英文直接展示给店员或顾客。
- 刷新令牌遇到 5xx 或断网时保留本地会话，避免一次短时网络抖动就把用户强制退出；只有明确收到 401/403 才清理会话。
- 管理台登录增加“记住登录入口（不保存凭据）”，只在本机保存租户标识和用户名；同时限制输入长度并去除首尾空格。
- 商品列表、商品详情、专题页、内容详情、订单、购物车、地址和在线客服补充失败重试入口，错误时不再把“加载失败”误显示成空数据。
- 在线客服标题原先固定显示“在线”，现在根据加载结果显示“连接异常”，并保留已有消息与重试操作。
- 订单、售后、地址、钱包和登录等输入项补充最大长度；金额与手机号继续使用移动端数字键盘。
- 经营看板移除面向开发者的“Java + MySQL”提示，改为面向经营者的金额单位与数据范围说明。
- 管理台、平台端和移动端现有中文状态、分页、日期和金额表达保持一致。

### 3. 认证、安全与接口可靠性

- 新增统一密码策略：8 到 64 个字符，同时限制 UTF-8 编码不超过 72 字节，避免 BCrypt 静默截断导致不同长密码被视为相同。
- 登录、刷新、退出、修改密码、MFA、创建员工和重置密码的字符串字段增加长度上限。
- 下单商品条目增加非空、数量 1 到 999、每单最多 50 种商品的校验；服务层保留同样的防御性检查，直接调用服务也不能绕过。
- 幂等键超过 96 个字符时明确返回 `IDEMPOTENCY_KEY`，不再静默截断造成潜在碰撞。
- 畸形 JSON、错误参数类型、不支持的媒体类型和请求方法分别返回中文 400、405、415，不再落入通用 500。
- 全局异常处理增加上传过大 413 提示；Tomcat 与 Spring Multipart 增加请求和文件大小上限。
- 开启代理转发头解析，解决 Nginx 反向代理后登录限流按代理 IP 合并的问题。
- 所有业务 API 返回 `Cache-Control: no-store`，避免账号、订单和退款数据被共享终端或中间缓存保存。
- 后端统一增加 `X-Content-Type-Options`、`X-Frame-Options`、`Referrer-Policy` 与 `Permissions-Policy`。
- Prometheus 指标新增 `X-Metrics-Token` 专用令牌；未配置时仅平台管理员 JWT 可访问，匿名请求返回 401。
- 财务日汇总 SQL 的 `day` 别名改为 `tx_date`，避开 H2 保留字并提升数据库兼容性。

### 4. 反向代理与部署

- 管理台与移动端 Nginx 启用 gzip、带哈希静态资源一年不可变缓存、入口页不缓存、10 MB 请求体上限。
- 增加 CSP、点击劫持防护、MIME 类型保护、来源策略和权限策略，并保留同源/HTTPS API 与外部图片访问能力。
- API 上游重复的安全头通过 `proxy_hide_header` 去重，保留后端的 `no-store`。
- Caddy 在 HTTPS 入口增加 HSTS。
- `.env.example`、主 Compose、部署指南和开发指南同步补充指标令牌、浏览器路径和本地 H5 行为说明。

## 二、验证结果

### 自动化测试与构建

| 项目 | 命令 | 结果 |
| --- | --- | --- |
| 后端全量测试 | `mvn -B clean test` | **77 tests，0 failures，0 errors，0 skipped，BUILD SUCCESS** |
| 管理台类型检查与构建 | `npm run check`（`wcs-ui`） | **通过，1641 modules transformed** |
| 移动端 H5 | `npm run build:h5` | **通过** |
| 微信小程序 | `npm run build:mp-weixin` | **通过** |
| 管理台浏览器回归 | `npm run e2e` | **1 passed** |
| 差异格式 | `git diff --check` | **无空白错误或冲突标记** |
| Manifest / Compose | JSON 与 YAML 解析 | **通过** |

### 浏览器真实路径

使用本机 Chromium 对静态生产管理台、静态移动端 H5 和内存 H2 后端进行真实交互；静态服务器按本轮 Nginx 配置施加相同 CSP 与安全响应头。

| 范围 | 路径或检查 | 结果 |
| --- | --- | --- |
| 管理台 | 登录 -> 经营看板 | 通过 |
| 管理台 | 商品、订单、客户、风控隐私、财务、经营分析、员工、设置、消息中心 9 个页面 | 全部通过 |
| 平台端 | 平台管理员登录 -> 平台租户 | 通过 |
| 移动端 H5 | 模拟微信登录 -> 首页 | 通过 |
| 移动端 H5 | 商品列表、商品详情加入购物车、购物车、订单 | 通过 |
| 移动端弱网 | 主动中断商品请求，显示中文网络提示；点击“重新加载”后恢复商品 | 通过 |
| 控制台 | 上述页面无脚本异常、无 CSP 阻止、无控制台错误 | 通过 |

### 依赖审计

| 项目 | 范围 | 结果 |
| --- | --- | --- |
| `wcs-ui` | 生产依赖 | **0 漏洞** |
| `wcs-ui` | 含开发依赖 | **0 漏洞** |
| `wcs-mobile` | 生产依赖 | **0 漏洞** |
| `wcs-mobile` | 含开发依赖 | 仍有 17 项，来自 uni-app 固定的 Vite 5 构建链及微信开发者工具自动化依赖 |

移动端剩余审计项只存在于构建或微信开发者工具测试工具链，没有进入 H5 或小程序产物。强行跨主版本升级 uni-app 与 Vite 可能破坏微信编译兼容性，本轮没有做未经验证的强制升级。

## 三、界面截图

### 管理台经营看板

![管理台经营看板](optimization-2026-12-18-assets/admin-dashboard.png)

### 管理台风控与隐私

![管理台风控与隐私](optimization-2026-12-18-assets/admin-governance.png)

### 平台租户管理

![平台租户管理](optimization-2026-12-18-assets/platform-tenants.png)

### 移动端首页

![移动端首页](optimization-2026-12-18-assets/mobile-home.png)

### 移动端商品列表

![移动端商品列表](optimization-2026-12-18-assets/mobile-products.png)

### 移动端购物车

![移动端购物车](optimization-2026-12-18-assets/mobile-cart.png)

## 四、复现方式

~~~powershell
# 后端全量测试
mvn -B clean test

# 管理台类型检查、构建、浏览器回归
cd wcs-ui
npm ci
npm run check
$env:E2E_BASE_URL = "http://127.0.0.1:15173"
$env:E2E_TENANT = "t-default"
$env:E2E_USERNAME = "admin"
$env:E2E_PASSWORD = "演示管理员密码"
npm run e2e

# 移动端两端生产构建
cd ..wcs-mobile
npm ci
npm run build:h5
npm run build:mp-weixin

# 依赖审计
cd ..wcs-ui
npm audit --json
cd ..wcs-mobile
npm audit --omit=dev --json
~~~

本机已经安装 Chromium 时，可通过 `E2E_CHROMIUM_EXECUTABLE` 指向浏览器可执行文件。

## 五、仍需真实环境验证

- Docker Compose 全栈重建、MySQL 8.4 Flyway 升级、Redis 分布式任务和 MinIO 持久卷。
- 真实微信登录、JSAPI 支付、退款回调、官方账单导入和订阅消息。
- 真实短信、快递 100、电子面单和生产级对象存储。
- 微信开发者工具中的小程序真机交互与真机弱网。
