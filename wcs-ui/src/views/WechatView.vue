<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api } from '../api/client'
import type { SubscriptionAdminData, WechatConfigView } from '../types'
import { label } from '../utils/labels'

interface TemplateRow { key: string; name: string; templateId: string; page: string }

const TEMPLATE_DEFS: Array<{ key: string; name: string; defaultPage: string }> = [
  { key: 'orderPaid', name: '支付成功通知', defaultPage: 'pages/orders/orders' },
  { key: 'orderRefunded', name: '退款到账通知', defaultPage: 'pages/orders/orders' },
  { key: 'orderShipped', name: '发货通知', defaultPage: 'pages/orders/orders' },
  { key: 'afterSaleUpdated', name: '售后进度通知', defaultPage: 'pages/after-sales/after-sales' },
  { key: 'groupBuySuccess', name: '拼团成功通知', defaultPage: 'pages/orders/orders' },
  { key: 'groupBuyFailed', name: '拼团失败通知', defaultPage: 'pages/orders/orders' }
]

const data = ref<SubscriptionAdminData | null>(null)
const configView = ref<WechatConfigView | null>(null)
const loading = ref(true)
const saving = ref(false)
const probing = ref(false)
const testingMsg = ref(false)
const error = ref('')
const probeResult = ref<{ localPassed: boolean; wechatReachable: boolean; successMessage: string | null; errorMessage: string | null; serverPublicIp: string | null } | null>(null)

const form = reactive({ memberId: 1, templateId: 'tmpl-order-paid', page: 'pages/orders/orders' })
const configForm = reactive({
  appId: '', appSecret: '', mchId: '', apiV3Key: '', privateKey: '', serialNo: '',
  publicKey: '', publicKeyId: '', notifyUrl: '', mock: true, paymentEnabled: false
})
const templates = ref<TemplateRow[]>([])

function time(value: string | null) {
  return value ? new Date(value).toLocaleString('zh-CN', { hour12: false }) : '-'
}

function statusBanner() {
  const view = configView.value
  if (!view) return { text: '正在检查微信配置…', cls: '' }
  if (view.paymentReady) return { text: '真实微信支付已就绪', cls: 'ready' }
  if (!view.mock && view.paymentEnabled) return { text: '已关闭模拟，但收款配置未就绪', cls: 'warn' }
  if (view.appId || view.mchId) return { text: '已填写部分参数（当前为模拟模式）', cls: 'warn' }
  return { text: '尚未接入微信（当前为演示模式）', cls: 'warn' }
}
const banner = computed(statusBanner)
const passedCount = computed(() => (configView.value?.checks || []).filter(c => c.passed).length)
const totalChecks = computed(() => (configView.value?.checks || []).length)

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [subscription, config] = await Promise.all([api.subscriptionAdmin(), api.wechatConfig()])
    data.value = subscription
    configView.value = config
    configForm.appId = config.appId || ''
    configForm.mchId = config.mchId || ''
    configForm.serialNo = config.serialNo || ''
    configForm.publicKeyId = config.publicKeyId || ''
    configForm.notifyUrl = config.notifyUrl || ''
    configForm.mock = Boolean(config.mock)
    configForm.paymentEnabled = Boolean(config.paymentEnabled)
    parseTemplates(config.subscribeTemplatesJson)
  } catch (err) {
    error.value = err instanceof Error ? err.message : '微信配置加载失败'
  } finally {
    loading.value = false
  }
}

function parseTemplates(json: string | null) {
  let parsed: Record<string, { templateId?: string; page?: string }> = {}
  try { parsed = json ? JSON.parse(json) : {} } catch { parsed = {} }
  templates.value = TEMPLATE_DEFS.map(def => ({
    key: def.key,
    name: def.name,
    templateId: String(parsed[def.key]?.templateId || ''),
    page: String(parsed[def.key]?.page || def.defaultPage)
  }))
  // Preserve custom keys a merchant may already have configured.
  for (const [key, value] of Object.entries(parsed)) {
    if (!templates.value.some(t => t.key === key) && value && typeof value === 'object') {
      templates.value.push({ key, name: key, templateId: String(value.templateId || ''), page: String(value.page || '') })
    }
  }
}

async function saveConfig(silent = false): Promise<boolean> {
  try {
    const payloadMap: Record<string, { templateId: string; page: string }> = {}
    for (const row of templates.value) {
      if (row.templateId.trim()) {
        payloadMap[row.key] = { templateId: row.templateId.trim(), page: row.page.trim() }
      }
    }
    saving.value = true
    const saved = await api.updateWechatConfig({
      appId: configForm.appId.trim(),
      appSecret: configForm.appSecret || null,
      mchId: configForm.mchId.trim(),
      apiV3Key: configForm.apiV3Key || null,
      privateKey: configForm.privateKey.trim() || null,
      serialNo: configForm.serialNo.trim(),
      publicKey: configForm.publicKey.trim() || null,
      publicKeyId: configForm.publicKeyId.trim(),
      notifyUrl: configForm.notifyUrl.trim(),
      mock: configForm.mock,
      paymentEnabled: configForm.paymentEnabled,
      subscribeTemplatesJson: JSON.stringify(payloadMap)
    })
    configForm.appSecret = ''
    configForm.apiV3Key = ''
    configForm.privateKey = ''
    configForm.publicKey = ''
    configView.value = saved
    if (!silent) ElMessage.success('配置已保存并加密，自检结果已更新')
    return true
  } catch (err) {
    const msg = err instanceof Error ? err.message : '保存失败'
    ElMessageBox.alert(msg, '配置未保存', { type: 'warning', confirmButtonText: '知道了' })
    return false
  } finally {
    saving.value = false
  }
}

async function probe() {
  // Save any unsaved form edits first so the probe tests what the merchant sees on screen.
  const ok = await saveConfig(true)
  if (!ok) return
  probing.value = true
  try {
    probeResult.value = await api.probeWechatConfig()
    if (probeResult.value.wechatReachable) {
      ElMessage.success(probeResult.value.successMessage || '微信连接成功')
    } else {
      ElMessage.warning(probeResult.value.errorMessage || '微信连通性验证未通过')
    }
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '连接微信失败')
  } finally {
    probing.value = false
  }
}

function generateNotifyUrl() {
  const url = configForm.notifyUrl.trim()
  if (!url) {
    ElMessage.warning('请先在输入框填入你的店铺域名（例如 https://shop.example.com）')
    return
  }
  try {
    const u = new URL(url.startsWith('http') ? url : 'https://' + url)
    configForm.notifyUrl = `${u.protocol}//${u.host}/api/wx/pay/notify`
    ElMessage.success('已按域名生成支付回调地址')
  } catch {
    ElMessage.warning('域名格式不正确，请检查输入')
  }
}

async function test() {
  if (!form.templateId.trim()) {
    ElMessage.warning('请先在上方填入并保存订阅模板 ID，或在下方填写模板 ID')
    return
  }
  testingMsg.value = true
  try {
    await api.testSubscription({ memberId: form.memberId, templateId: form.templateId.trim(), page: form.page, data: { character_string1: { value: 'NT-TEST-001' }, amount2: { value: '0.01' } } })
    ElMessage.success(configForm.mock ? '当前为模拟模式，测试消息已模拟发送（未真实推送微信）' : '测试消息已提交微信发送')
    await load()
  } catch (err) { ElMessage.error(err instanceof Error ? err.message : '发送失败') }
  finally { testingMsg.value = false }
}

onMounted(load)
</script>

<template>
  <div class="view-stack">
    <section class="view-head glass-card">
      <div>
        <p class="eyebrow">微信收款与消息接入</p>
        <h2>微信能力配置</h2>
        <p>按国内商户后台位置整理了每项参数的来源，保存前会自动做格式自检，避免配错到顾客付款时才发现。</p>
      </div>
      <span class="status-badge" :class="banner.cls"><i></i> {{ banner.text }}</span>
    </section>

    <div v-if="error" class="form-error">{{ error }}</div>
    <el-skeleton v-if="loading" :rows="5" animated />

    <template v-else>
      <!-- Step 1: health check -->
      <section class="glass-card panel-card">
        <div class="panel-heading">
          <div><p class="eyebrow">第一步：开通微信支付前的体检</p><h3>微信支付参数自检（{{ passedCount }} / {{ totalChecks }} 项通过）</h3><p class="help-text">开启微信支付收款需要全部通过；仅做门店自提展示时，微信参数可稍后配置。</p></div>
          <div class="btn-row">
            <button type="button" class="button" :disabled="probing || saving" @click="probe">{{ probing ? '正在连接微信…' : '保存并连接微信验证' }}</button>
            <button type="button" class="button primary" :disabled="saving" @click="() => saveConfig()">{{ saving ? '保存中…' : '保存当前配置' }}</button>
          </div>
        </div>
        <div class="check-grid">
          <div v-for="item in configView?.checks || []" :key="item.key" class="check-item" :class="{ ok: item.passed }">
            <div class="check-head"><span class="check-icon">{{ item.passed ? '✓' : '!' }}</span><strong>{{ item.label }}</strong></div>
            <p>{{ item.message }}</p>
          </div>
        </div>
        <div v-if="probeResult" class="probe-box" :class="{ ok: probeResult.wechatReachable }">
          <strong>{{ probeResult.wechatReachable ? '✓ 微信服务器连接成功' : '⚠ 连接微信未通过' }}</strong>
          <p v-if="probeResult.successMessage">{{ probeResult.successMessage }}</p>
          <p v-if="probeResult.errorMessage">{{ probeResult.errorMessage }}</p>
          <p v-if="probeResult.serverPublicIp" class="ip-hint">本服务器出口公网 IP：<b>{{ probeResult.serverPublicIp }}</b>（请到微信公众平台 → 开发 → 开发管理 → 开发设置 → IP白名单 中添加此 IP）</p>
        </div>
      </section>

      <!-- Step 2: mode switches -->
      <section class="glass-card panel-card">
        <div class="panel-heading"><div><p class="eyebrow">第二步：确认当前运行模式</p><h3>登录与收款开关</h3></div></div>
        <div class="mode-cards">
          <div class="mode-card">
            <p class="mode-label">登录与运行模式</p>
            <div class="seg-row">
              <button type="button" class="seg-btn" :class="{ active: configForm.mock }" @click="configForm.mock = true">演示模式（模拟登录、不扣真钱）</button>
              <button type="button" class="seg-btn" :class="{ active: !configForm.mock }" @click="configForm.mock = false">正式上线（真实微信登录）</button>
            </div>
            <p class="help-text">选“正式上线”前请先填好 AppID 和 AppSecret，否则顾客打不开小程序。</p>
          </div>
          <div class="mode-card">
            <p class="mode-label">微信支付收款</p>
            <div class="seg-row">
              <button type="button" class="seg-btn" :class="{ active: !configForm.paymentEnabled || configForm.mock }" @click="configForm.paymentEnabled = false">暂停真实收款</button>
              <button type="button" class="seg-btn" :class="{ active: configForm.paymentEnabled && !configForm.mock }" :disabled="configForm.mock" @click="configForm.paymentEnabled = true">开启真实微信支付</button>
            </div>
            <p class="help-text">开启需同时满足：上方微信支付自检全部通过 + 服务器环境变量 APP_WECHAT_REAL_PAYMENT_ENABLED=true。</p>
          </div>
        </div>
      </section>

      <!-- Step 3: credentials with Chinese labels -->
      <section class="glass-card panel-card">
        <div class="panel-heading"><div><p class="eyebrow">第三步：填写凭证（密钥加密存储，留空表示不修改）</p><h3>小程序与微信支付参数</h3></div></div>
        <el-form label-position="top" class="cred-grid">
          <el-form-item label="小程序 AppID">
            <el-input v-model="configForm.appId" maxlength="64" placeholder="wx 开头的 18 位字符串" />
            <small class="field-help">位置：mp.weixin.qq.com → 开发 → 开发管理 → 开发设置</small>
          </el-form-item>
          <el-form-item :label="`小程序 AppSecret ${configView?.hasAppSecret ? '（已保存，留空不改）' : ''}`">
            <el-input v-model="configForm.appSecret" type="password" show-password placeholder="小程序密钥（32 位）" />
            <small class="field-help">位置：同上页面点「重置」获取；修改后记得同步填入此处</small>
          </el-form-item>
          <el-form-item label="微信支付商户号（mch_id）">
            <el-input v-model="configForm.mchId" maxlength="64" placeholder="通常是 10 位数字，如 1900000109" />
            <small class="field-help">位置：pay.weixin.qq.com → 账户中心 → 商户信息（不是订阅号/小程序原始 ID）</small>
          </el-form-item>
          <el-form-item :label="`APIv3 密钥 ${configView?.hasApiV3Key ? '（已保存，留空不改）' : ''}`">
            <el-input v-model="configForm.apiV3Key" type="password" show-password placeholder="必须恰好 32 个字符" maxlength="32" />
            <small class="field-help">位置：pay.weixin.qq.com → 账户中心 → API安全 → 设置 APIv3 密钥，用于解密回调</small>
          </el-form-item>
          <el-form-item label="商户证书序列号（serial_no）">
            <el-input v-model="configForm.serialNo" maxlength="128" placeholder="证书序列号，40 位左右十六进制" />
            <small class="field-help">位置：商户平台 → 账户中心 → API安全 → 管理证书，查看证书序列号（发给微信做请求签名）</small>
          </el-form-item>
          <el-form-item label="支付回调地址（notify_url）">
            <div class="inline-input">
              <el-input v-model="configForm.notifyUrl" maxlength="300" placeholder="https://你的域名/api/wx/pay/notify" />
              <button type="button" class="button small nowrap-btn" @click="generateNotifyUrl">按域名补全</button>
            </div>
            <small class="field-help">必须是公网可访问的 HTTPS 地址；退款回调自动派生为 /api/wx/refund/notify</small>
          </el-form-item>
          <el-form-item :label="`商户 API 私钥 apiclient_key.pem ${configView?.hasPrivateKey ? '（已保存，留空不改）' : ''}`" class="span-2">
            <el-input v-model="configForm.privateKey" type="textarea" :rows="4" placeholder="-----BEGIN PRIVATE KEY-----&#10;粘贴证书工具导出的私钥全文&#10;-----END PRIVATE KEY-----" />
            <small class="field-help">来自微信支付商户证书压缩包或「微信支付商户平台证书工具」生成的 apiclient_key.pem，千万别贴成公钥</small>
          </el-form-item>
          <el-form-item :label="`微信支付公钥 / 平台证书（验签用） ${configView?.hasPublicKey ? '（已保存，留空不改）' : ''}`" class="span-2">
            <el-input v-model="configForm.publicKey" type="textarea" :rows="4" placeholder="支持两种格式：&#10;1. 微信支付公钥：-----BEGIN PUBLIC KEY----- ...（配下方 PUB_KEY_ID_ 开头的公钥 ID）&#10;2. 平台证书：-----BEGIN CERTIFICATE----- ...（配下方证书序列号）" />
            <small class="field-help">新商户默认用「微信支付公钥」模式；老商户如用平台证书，也可直接粘贴证书 PEM，系统会自动识别验签</small>
          </el-form-item>
          <el-form-item :label="`微信支付公钥 ID 或平台证书序列号`" class="span-2">
            <el-input v-model="configForm.publicKeyId" maxlength="128" placeholder="PUB_KEY_ID_ 开头的公钥 ID，或平台证书序列号" />
            <small class="field-help">用途：接收微信回调时，微信请求头里的 Wechatpay-Serial 必须与这里填写的值一致，系统才能找到你家的公钥验签</small>
          </el-form-item>
        </el-form>
      </section>

      <!-- Step 4: templates -->
      <section class="glass-card panel-card">
        <div class="panel-heading"><div><p class="eyebrow">第四步：消息通知（可选）</p><h3>微信订阅消息模板</h3><p class="help-text">在微信公众平台 → 功能 → 订阅消息 中选用模板后，把模板 ID 填到对应业务下方。留空则只发站内消息。</p></div></div>
        <div class="tpl-grid">
          <div v-for="row in templates" :key="row.key" class="tpl-row">
            <strong>{{ row.name }} <small>{{ row.key }}</small></strong>
            <el-input v-model="row.templateId" placeholder="模板 ID（留空则不推送）" />
            <el-input v-model="row.page" placeholder="点击消息后打开的小程序页面路径" />
          </div>
        </div>
        <p class="help-text">填好后点击顶部「保存当前配置」生效。顾客首次付款前，小程序会弹窗请求订阅授权。</p>
      </section>

      <section class="glass-card panel-card">
        <div class="panel-heading"><div><p class="eyebrow">联调工具</p><h3>发送测试订阅消息</h3></div></div>
        <div class="test-row">
          <el-input-number v-model="form.memberId" :min="1" />
          <el-input v-model="form.templateId" placeholder="模板 ID（可选上方已保存的）" />
          <el-input v-model="form.page" placeholder="跳转页面" />
          <button type="button" class="button primary" :disabled="testingMsg" @click="test">{{ testingMsg ? '发送中…' : '发送测试' }}</button>
        </div>
      </section>

      <section class="glass-card table-card" v-tilt>
        <h3 class="table-title">最近消息发送记录</h3>
        <el-table :data="data?.outbox || []" class="glass-table" empty-text="暂无消息记录">
          <el-table-column label="事件" width="140"><template #default="{ row }">{{ label('event', row.event) }}</template></el-table-column>
          <el-table-column prop="templateId" label="模板 ID" min-width="150" />
          <el-table-column label="状态" width="110"><template #default="{ row }">{{ label('deliveryStatus', row.status) }}</template></el-table-column>
          <el-table-column prop="attempts" label="尝试次数" width="90" />
          <el-table-column label="发送时间" min-width="165"><template #default="{ row }">{{ time(row.sentAt) }}</template></el-table-column>
          <el-table-column prop="error" label="失败原因" min-width="200" />
        </el-table>
      </section>
    </template>
  </div>
</template>

<style scoped>
.status-badge { display: inline-flex; align-items: center; gap: 7px; padding: 7px 12px; border-radius: 999px; font-size: 12px; font-weight: 600; background: rgba(196,145,60,.15); color: #8a641f; }
.status-badge.ready { background: rgba(78,159,100,.15); color: #397a4c; }
.status-badge i { width: 7px; height: 7px; border-radius: 50%; background: currentColor; }
.panel-card { padding: 22px 24px; }
.panel-heading { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; margin-bottom: 16px; flex-wrap: wrap; }
.btn-row { display: flex; gap: 10px; flex-wrap: wrap; }
.check-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(260px, 1fr)); gap: 10px; }
.check-item { padding: 12px 14px; border-radius: 12px; background: rgba(196,91,60,.06); border: 1px solid rgba(196,91,60,.12); }
.check-item.ok { background: rgba(78,159,100,.08); border-color: rgba(78,159,100,.18); }
.check-head { display: flex; align-items: center; gap: 8px; font-size: 13px; }
.check-icon { width: 18px; height: 18px; border-radius: 50%; display: inline-grid; place-items: center; font-size: 11px; font-weight: 700; background: rgba(196,91,60,.2); color: #9f3f32; }
.check-item.ok .check-icon { background: rgba(78,159,100,.22); color: #397a4c; }
.check-item p { margin: 6px 0 0; color: var(--muted); font-size: 11px; line-height: 1.5; }
.probe-box { margin-top: 14px; padding: 14px 16px; border-radius: 12px; background: rgba(196,91,60,.08); font-size: 13px; }
.probe-box.ok { background: rgba(78,159,100,.1); }
.probe-box p { margin: 6px 0 0; }
.ip-hint { color: #8a641f; }
.mode-cards { display: grid; grid-template-columns: 1fr 1fr; gap: 16px; }
.mode-card { padding: 14px; border-radius: 14px; background: rgba(255,255,255,.38); }
.help-text { color: var(--muted); font-size: 12px; line-height: 1.6; margin: 8px 0 0; }
.cred-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 4px 20px; }
.span-2 { grid-column: span 2; }
.field-help { display: block; margin-top: 4px; color: var(--muted); font-size: 11px; line-height: 1.5; }
.inline-input { display: flex; gap: 8px; width: 100%; }
.nowrap-btn { white-space: nowrap; flex-shrink: 0; }
.mode-label { margin: 0 0 10px; font-weight: 600; font-size: 13px; }
.seg-row { display: flex; gap: 8px; flex-wrap: wrap; }
.seg-btn { padding: 8px 14px; border-radius: 10px; border: 1px solid rgba(124,85,62,.18); background: rgba(255,255,255,.5); color: #6f5d54; font-size: 12px; cursor: pointer; }
.seg-btn.active { background: #c45b3c; border-color: #c45b3c; color: #fff; font-weight: 600; }
.seg-btn:disabled { opacity: .45; cursor: not-allowed; }
.tpl-grid { display: grid; gap: 10px; }
.tpl-row { display: grid; grid-template-columns: 220px 1fr 1fr; align-items: center; gap: 12px; padding: 10px 12px; border-radius: 12px; background: rgba(255,255,255,.35); }
.tpl-row strong { font-size: 12px; }
.tpl-row small { color: var(--muted); font-weight: 400; }
.test-row { display: grid; grid-template-columns: 130px 1fr 1fr auto; gap: 10px; align-items: center; }
.table-title { margin: 0 0 12px; font-size: 15px; }
.table-card { padding: 20px; }
@media (max-width: 860px) { .cred-grid, .mode-cards { grid-template-columns: 1fr; } .span-2 { grid-column: span 1; } .tpl-row, .test-row { grid-template-columns: 1fr; } }
</style>

