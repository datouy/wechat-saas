# 微信与小程序接入

邻里团同时支持微信小程序、H5 和 Mock 本地开发模式。演示环境使用 Mock 登录和 Mock 支付；生产环境使用微信真实登录、支付和订阅消息。

## 1. 构建会员端

在 <code>wcs-mobile</code> 中复制生产环境示例：

~~~bash
cp .env.production.example .env.production
~~~

Windows PowerShell：

~~~powershell
Copy-Item .env.production.example .env.production
~~~

配置生产接口：

~~~dotenv
VITE_API_BASE=https://你的域名/api
VITE_BASE=/
VITE_DEFAULT_TENANT=你的商户租户标识
VITE_ALLOW_MOCK_LOGIN=false
~~~

构建小程序：

~~~bash
npm ci
npm run build:mp-weixin
~~~

产物目录：

~~~text
wcs-mobile/dist/build/mp-weixin
~~~

在微信开发者工具中导入该目录，完成预览、真机调试和上传。

## 2. 小程序平台配置

在微信公众平台完成：

- 配置小程序 AppID。
- 将 <code>https://你的域名</code> 加入合法 request 域名。
- 开通并配置微信支付。
- 配置需要使用的订阅消息模板。
- 将小程序类目、隐私说明和用户信息用途补充完整。

## 3. 管理台配置微信能力

商户负责人登录管理台后进入 <code>/wechat</code>，为当前租户填写：

| 配置 | 说明 |
| --- | --- |
| AppID | 小程序 AppID |
| AppSecret | 小程序密钥 |
| MchID | 微信支付商户号 |
| APIv3 Key | 32 字节 APIv3 密钥 |
| 商户私钥 | PKCS#8 格式 PEM |
| 商户证书序列号 | 商户 API 证书序列号 |
| 微信支付公钥 | 微信支付公钥 PEM |
| 微信支付公钥 ID | 回调验签使用的公钥 ID |
| 支付回调地址 | <code>https://你的域名/api/wx/pay/notify</code> |

保存后：

- 关闭当前租户的 Mock 支付。
- 打开“允许支付”。
- 确认后台全局配置已经打开真实支付。

服务器环境变量需要设置：

~~~dotenv
APP_WECHAT_REAL_PAYMENT_ENABLED=true
~~~

完成后重新创建后端容器：

~~~bash
docker compose up -d --force-recreate wcs-admin
~~~

## 4. 微信登录

真实登录流程：

1. 小程序调用 <code>uni.login</code> 获取一次性 code。
2. 会员端请求 <code>/api/wx/login</code>。
3. 后端使用当前租户的 AppID 和 AppSecret 换取微信身份。
4. 后端创建或更新会员，并签发会员 JWT。

本地演示可以设置：

~~~dotenv
VITE_ALLOW_MOCK_LOGIN=true
~~~

生产小程序必须设为 <code>false</code>。

## 5. 微信支付

交易链路：

1. 会员提交订单。
2. 小程序根据订单创建微信 JSAPI 支付。
3. 会员在微信内完成付款。
4. 小程序主动查询支付结果。
5. 微信支付回调到达后端后再次验签和幂等确认。
6. 支付确认后处理积分、销量、优惠券和通知。

支付回调地址：

~~~text
https://你的域名/api/wx/pay/notify
~~~

只有微信签名有效、商户号匹配且金额一致的支付通知才会确认订单。

## 6. 退款

后台发起退款后，订单进入退款处理中。微信返回异步处理状态时，系统等待退款回调；退款成功后处理库存、销量、积分和优惠券回滚。

默认退款回调地址：

~~~text
https://你的域名/api/wx/refund/notify
~~~

可以通过 <code>APP_WECHAT_REFUND_NOTIFY_URL</code> 单独配置。

退款必须验证：

- 部分退款后的可退额度正确。
- 重复退款回调不会重复回滚。
- 全额退款后订单状态正确。
- 退款成功后库存、积分和优惠券恢复正确。

## 7. 订阅消息与通知

消息中心统一记录以下渠道：

- 站内信
- 微信订阅消息
- 短信

每个渠道独立记录待发送、成功、失败和终止状态。投递失败会进入重试流程。

微信订阅模板按租户配置，短信通过可配置 HTTP 网关发送。生产环境需要提前完成模板、签名和服务商审核。

## 8. 微信支付账单对账

管理台财务页面可以导入微信支付官方交易账单 CSV。系统会：

- 解析订单号、交易状态和金额。
- 按支付时间窗口查找本地订单。
- 输出缺失订单和金额差异。
- 与本地支付流水、退款流水一起展示对账结果。

## 9. 上线前联调清单

- 真实微信登录和会员账号绑定。
- 微信支付下单、主动查询和公网回调。
- 支付成功、关闭、部分退款和全额退款。
- 重复支付和重复退款通知。
- 订阅消息模板审核和实际送达。
- 微信官方账单导入与差异核对。
- 小程序合法域名、隐私说明和类目审核。

## 常见问题

### 微信支付返回签名失败

检查 APIv3 密钥长度、商户私钥格式、证书序列号、微信支付公钥和回调请求头中的公钥 ID。

### 支付成功但订单仍是待支付

确认回调地址可以从公网访问，并检查后端日志中的验签、商户号和金额校验结果。小程序支付完成后主动查询也会尝试确认订单。

### 小程序登录失败

确认 <code>VITE_ALLOW_MOCK_LOGIN=false</code>、AppID 与 AppSecret 属于当前租户、请求域名已加入白名单，并检查 <code>uni.login</code> 返回的 code 是否已过期。
