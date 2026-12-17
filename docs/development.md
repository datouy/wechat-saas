# 本地开发指南

本指南用于在本机运行邻里团的后端、管理台和会员 H5。只想快速体验时，直接使用根目录 README 中的 Docker 演示命令即可。

## 环境要求

| 工具 | 版本 |
| --- | --- |
| JDK | 21 |
| Maven | 3.9 或更高 |
| Node.js | 22.12 或更高，会员端必需 |
| Docker Engine | 当前稳定版 |
| Docker Compose | v2 |

## 推荐方式：Docker 演示栈

~~~powershell
./scripts/start-demo.ps1
~~~

Linux 与 macOS：

~~~bash
./scripts/start-demo.sh
~~~

演示栈包含 MySQL、Redis、后端、管理台和会员 H5，并自动创建示例数据。

| 服务 | 地址 |
| --- | --- |
| 管理台 | <http://127.0.0.1:15173> |
| 会员 H5 | <http://127.0.0.1:15174> |
| 后端 | <http://127.0.0.1:18080> |
| 健康检查 | <http://127.0.0.1:18080/actuator/health/readiness> |

商户账号：

~~~text
租户：t-default
用户名：admin
密码：查看启动脚本输出或 .env.demo
~~~

平台账号：

~~~text
租户：t-platform
用户名：platform
密码：查看启动脚本输出或 .env.demo
~~~

停止演示栈：

~~~bash
docker compose --env-file .env.demo -f docker-compose.demo.yml down
~~~

## 开发模式

### 1. 启动 MySQL、Redis 和后端

~~~powershell
Copy-Item .env.example .env
$env:APP_SEED_ADMIN_PASSWORD = "至少12位的本地管理员密码"
$env:APP_SEED_PLATFORM_PASSWORD = "另一个至少12位的本地平台密码"
docker compose -f docker-compose.yml -f docker-compose.dev.yml up -d --build mysql redis wcs-admin
~~~

开发覆盖文件会：

- 将 MySQL、Redis、MinIO 和后台端口绑定到本机回环地址。
- 启用演示种子数据。
- 使用两个显式种子密码创建商户负责人和平台管理员。
- 将后端暴露到 <http://127.0.0.1:8080>。

查看启动日志：

~~~bash
docker compose -f docker-compose.yml -f docker-compose.dev.yml logs -f --tail=200 wcs-admin
~~~

### 2. 启动管理台

~~~bash
cd wcs-ui
npm ci
npm run dev
~~~

访问 <http://127.0.0.1:5173>。Vite 会将 <code>/api</code> 转发到 <http://127.0.0.1:8080>。

管理台常用检查：

~~~bash
npm run typecheck
npm run build
npm run check
~~~

### 3. 启动会员 H5

~~~bash
cd wcs-mobile
npm ci
npm run dev:h5
~~~

访问 <http://127.0.0.1:5174>。会员端要求 Node.js 22.12 或更高。

### 4. 构建微信小程序

~~~bash
npm run build:mp-weixin
~~~

产物位于 <code>wcs-mobile/dist/build/mp-weixin</code>。真实微信配置见 [微信与小程序接入](wechat.md)。

## 后端开发

后端采用多模块 Maven 工程：

~~~text
wcs-common
wcs-framework
wcs-system
wcs-commerce
wcs-engagement
wcs-wechat
wcs-admin
~~~

只编译后端并跳过测试：

~~~bash
mvn -DskipTests package
~~~

运行全部后端测试：

~~~bash
mvn test
~~~

数据库结构由根目录 <code>sql/</code> 中的 Flyway 脚本管理。新增结构变更时使用新的版本脚本，不要修改已经部署过的迁移。

## 本地配置

后端本地配置位于：

~~~text
wcs-admin/src/main/resources/application.yml
~~~

主要默认值：

| 配置 | 默认行为 |
| --- | --- |
| 微信 | Mock 登录和 Mock 支付 |
| 物流 | Mock 物流 |
| 短信 | Mock 短信 |
| 素材 | 本地目录 |
| Redis | 可选 |
| Swagger | 非生产环境开放 |

本地真实支付、订阅消息和电子面单联调前，先阅读 [微信与小程序接入](wechat.md)。

## 数据库与缓存

开发 Compose 默认将端口绑定到本机：

| 服务 | 本机端口 |
| --- | --- |
| MySQL | 3306 |
| Redis | 6379 |
| MinIO API | 9000 |
| MinIO Console | 9001 |

容器中的后端使用 Compose 服务名访问 MySQL 和 Redis，不依赖宿主机端口。

## 常见验证

~~~bash
mvn test
cd wcs-ui && npm ci && npm run check
cd ../wcs-mobile && npm ci && npm run build:h5 && npm run build:mp-weixin
cd .. && docker compose config
~~~

管理台浏览器流程可以在演示栈启动后运行。先安装测试浏览器，再设置演示后台地址和管理员密码。

~~~powershell
cd wcs-ui
$env:E2E_BASE_URL = "http://127.0.0.1:15173"
$env:E2E_TENANT = "t-default"
$env:E2E_USERNAME = "admin"
$env:E2E_PASSWORD = "演示管理员密码"
npm run e2e
~~~

如果本机已经安装 Chromium，可额外设置 <code>E2E_CHROMIUM_EXECUTABLE</code> 指向浏览器可执行文件，测试会直接复用它。会员 H5 在开发模式会自动使用本机后端与 <code>t-default</code> 租户；生产构建未显式设置 <code>VITE_API_BASE</code> 时默认请求同源 <code>/api</code>，不会回落到访客本机的 <code>127.0.0.1</code>。

## 清理开发环境

停止容器但保留数据：

~~~bash
docker compose -f docker-compose.yml -f docker-compose.dev.yml down
~~~

同时删除 Compose 数据卷：

~~~bash
docker compose -f docker-compose.yml -f docker-compose.dev.yml down -v
~~~

删除数据卷会清空本地 MySQL、Redis 和 MinIO 数据，执行前确认不需要保留。
