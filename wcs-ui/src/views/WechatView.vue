<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { api } from '../api/client'
import type { SubscriptionAdminData } from '../types'
import { label } from '../utils/labels'

const data = ref<SubscriptionAdminData | null>(null)
const loading = ref(true)
const error = ref('')
const form = reactive({ memberId: 1, templateId: 'tmpl-order-paid', page: 'pages/orders/orders' })
const configForm = reactive({
  appId: '', appSecret: '', mchId: '', apiV3Key: '', privateKey: '', serialNo: '',
  publicKey: '', publicKeyId: '', notifyUrl: '', mock: true, paymentEnabled: false,
  subscribeTemplatesJson: '{}'
})

function time(value: string | null) { return value ? new Date(value).toLocaleString('zh-CN', { hour12: false }) : '-' }

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [subscription, config] = await Promise.all([api.subscriptionAdmin(), api.wechatConfig()])
    data.value = subscription
    configForm.appId = String(config.appId || '')
    configForm.mchId = String(config.mchId || '')
    configForm.serialNo = String(config.serialNo || '')
    configForm.publicKeyId = String(config.publicKeyId || '')
    configForm.notifyUrl = String(config.notifyUrl || '')
    configForm.mock = Boolean(config.mock)
    configForm.paymentEnabled = Boolean(config.paymentEnabled)
    configForm.subscribeTemplatesJson = String(config.subscribeTemplatesJson || '{}')
  }
  catch (err) { error.value = err instanceof Error ? err.message : '微信配置加载失败' }
  finally { loading.value = false }
}

async function test() {
  try {
    await api.testSubscription({ memberId: form.memberId, templateId: form.templateId, page: form.page, data: { thing1: { value: '订阅消息测试' } } })
    ElMessage.success('测试消息已发送')
    await load()
  } catch (err) { ElMessage.error(err instanceof Error ? err.message : '发送失败') }
}

async function saveConfig() {
  try {
    await api.updateWechatConfig({
      appId: configForm.appId,
      appSecret: configForm.appSecret || null,
      mchId: configForm.mchId,
      apiV3Key: configForm.apiV3Key || null,
      privateKey: configForm.privateKey || null,
      serialNo: configForm.serialNo,
      publicKey: configForm.publicKey || null,
      publicKeyId: configForm.publicKeyId,
      notifyUrl: configForm.notifyUrl,
      mock: configForm.mock,
      paymentEnabled: configForm.paymentEnabled,
      subscribeTemplatesJson: configForm.subscribeTemplatesJson
    })
    configForm.appSecret = ''
    configForm.apiV3Key = ''
    configForm.privateKey = ''
    configForm.publicKey = ''
    ElMessage.success('租户微信配置已加密保存')
    await load()
  } catch (err) { ElMessage.error(err instanceof Error ? err.message : '保存失败') }
}

onMounted(load)
</script>

<template>
  <div class="view-stack">
    <section class="view-head glass-card">
      <div><p class="eyebrow">微信能力</p><h2>微信能力</h2><p>租户级登录、订阅消息与微信支付配置；未配置商户凭据时继续使用模拟模式。</p></div>
      <span class="online-pill"><i></i> 微信服务已接入</span>
    </section>
    <div v-if="error" class="form-error">{{ error }}</div>
    <el-skeleton v-if="loading" :rows="4" animated />
    <template v-else>
      <section class="settings-grid">
        <article class="glass-card panel-card" v-tilt>
          <p class="eyebrow">登录能力</p><h3>微信登录</h3>
          <p class="muted-copy">小程序通过 code2Session 登录；本地 mock 会根据 code 生成稳定 openid。</p>
          <div class="soft-note">接口：POST /api/wx/login</div>
        </article>
        <article class="glass-card panel-card" v-tilt>
          <p class="eyebrow">支付能力</p><h3>微信支付</h3>
          <p class="muted-copy">开启真实支付后，小程序通过微信 JSAPI 支付，服务端验签回调并幂等更新订单；退款由微信异步结果确认。</p>
          <div class="soft-note">租户支付开关与全局 APP_WECHAT_REAL_PAYMENT_ENABLED 必须同时开启。</div>
        </article>
        <article class="glass-card panel-card" v-tilt>
          <p class="eyebrow">订阅模板</p><h3>订阅模板</h3>
          <p class="muted-copy">当前已配置 {{ Object.keys(data?.templates || {}).length }} 个事件模板。</p>
          <div class="soft-note">订阅模板按租户加密保存</div>
        </article>
      </section>

      <section class="glass-card panel-card" v-tilt>
        <div class="panel-heading"><div><p class="eyebrow">租户配置</p><h3>租户级微信配置</h3></div></div>
        <div class="test-grid">
          <el-input v-model="configForm.appId" placeholder="AppID" />
          <el-input v-model="configForm.appSecret" type="password" show-password placeholder="AppSecret（留空不修改）" />
          <el-input v-model="configForm.mchId" placeholder="商户号" />
          <el-input v-model="configForm.apiV3Key" type="password" show-password placeholder="APIv3 Key（留空不修改）" />
          <el-input v-model="configForm.serialNo" placeholder="商户证书序列号" />
          <el-input v-model="configForm.privateKey" type="textarea" :rows="3" placeholder="商户私钥 PEM（留空不修改）" />
          <el-input v-model="configForm.publicKey" type="textarea" :rows="3" placeholder="微信支付公钥 PEM（留空不修改）" />
          <el-input v-model="configForm.publicKeyId" placeholder="微信支付公钥 ID / 回调证书序列号" />
          <el-input v-model="configForm.notifyUrl" placeholder="https://域名/api/wx/pay/notify" />
          <div class="switch-line"><el-switch v-model="configForm.mock" active-text="Mock 支付" inactive-text="真实支付" /><el-switch v-model="configForm.paymentEnabled" active-text="允许支付" inactive-text="暂停支付" /></div>
          <button type="button" class="button primary" @click="saveConfig">保存配置</button>
        </div>
        <el-input v-model="configForm.subscribeTemplatesJson" type="textarea" :rows="4" placeholder="订阅模板 JSON" />
      </section>

      <section class="glass-card panel-card" v-tilt>
        <div class="panel-heading"><div><p class="eyebrow">测试发送</p><h3>发送测试订阅消息</h3></div></div>
        <div class="test-row">
          <el-input-number v-model="form.memberId" :min="1" />
          <el-input v-model="form.templateId" placeholder="模板 ID" />
          <el-input v-model="form.page" placeholder="跳转页面" />
          <button type="button" class="button primary" @click="test">发送测试</button>
        </div>
      </section>

      <section class="glass-card table-card" v-tilt>
        <el-table :data="data?.outbox || []" class="glass-table" empty-text="暂无消息记录">
          <el-table-column label="事件" width="120"><template #default="{ row }">{{ label('event', row.event) }}</template></el-table-column>
          <el-table-column prop="templateId" label="模板 ID" min-width="150" />
          <el-table-column label="状态" width="100"><template #default="{ row }">{{ label('deliveryStatus', row.status) }}</template></el-table-column>
          <el-table-column prop="attempts" label="尝试" width="80" />
          <el-table-column label="发送时间" min-width="160"><template #default="{ row }">{{ time(row.sentAt) }}</template></el-table-column>
          <el-table-column prop="error" label="错误" min-width="160" />
        </el-table>
      </section>
    </template>
  </div>
</template>

<style scoped>
.test-row { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 10px; align-items: center; margin-bottom: 12px; }
.test-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px; margin-bottom: 12px; }
.switch-line { display: flex; align-items: center; gap: 18px; flex-wrap: wrap; }
@media (max-width: 800px) { .test-row { grid-template-columns: 1fr; } }
@media (max-width: 800px) { .test-grid { grid-template-columns: 1fr; } }
</style>

