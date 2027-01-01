<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { api } from '../api/client'
import type { MemberRow, NotificationDeliveryRow, UnifiedNotificationRow } from '../types'
import { label } from '../utils/labels'

const notifications = ref<UnifiedNotificationRow[]>([])
const deliveries = ref<NotificationDeliveryRow[]>([])
const members = ref<MemberRow[]>([])
const loading = ref(true)
const dialog = ref(false)
const form = reactive({ memberIds: [] as number[], eventCode: 'systemMessage', title: '', content: '',
  pagePath: 'pages/notifications/notifications', channels: ['IN_APP'] as string[], marketing: false })

const eventOptions = [
  { value: 'systemMessage', label: '系统消息' },
  { value: 'orderPaid', label: '订单支付' },
  { value: 'orderRefunded', label: '退款进度' },
  { value: 'marketingCampaign', label: '会员活动' }
]

function time(value: string | null) { return value ? new Date(value).toLocaleString('zh-CN', { hour12: false }) : '-' }

async function load() {
  loading.value = true
  const results = await Promise.allSettled([
    api.notifications(), api.notificationDeliveries(), api.members({ page: 1, size: 100 })
  ])
  if (results[0].status === 'fulfilled') notifications.value = results[0].value
  if (results[1].status === 'fulfilled') deliveries.value = results[1].value
  if (results[2].status === 'fulfilled') members.value = results[2].value.content
  loading.value = false
}

function openSend() {
  Object.assign(form, { memberIds: [], eventCode: 'systemMessage', title: '', content: '',
    pagePath: 'pages/notifications/notifications', channels: ['IN_APP'], marketing: false })
  dialog.value = true
}

async function send() {
  if (!form.memberIds.length || !form.title.trim() || !form.content.trim() || !form.channels.length) {
    ElMessage.warning('请选择会员、发送渠道并填写消息内容')
    return
  }
  try {
    const count = await api.sendNotification({ ...form })
    ElMessage.success(`已创建 ${count} 条消息`)
    dialog.value = false
    await load()
  } catch (err) { ElMessage.error(err instanceof Error ? err.message : '发送失败') }
}

onMounted(load)
</script>

<template>
  <div class="view-stack">
    <section class="view-head glass-card"><div><p class="eyebrow">消息中心</p><h2>消息中心</h2><p>站内信、微信订阅消息和短信共用一条消息记录，并分别追踪投递结果。</p></div><button class="button primary" type="button" @click="openSend">发送消息</button></section>
    <section class="glass-card notification-card">
      <el-tabs>
        <el-tab-pane label="消息记录"><el-table :data="notifications" class="glass-table" empty-text="暂无消息" max-height="560"><el-table-column prop="memberId" label="会员" width="90" /><el-table-column prop="title" label="标题" min-width="150" /><el-table-column prop="content" label="内容" min-width="220" show-overflow-tooltip /><el-table-column label="事件" width="130"><template #default="{ row }">{{ label('event', row.eventCode) }}</template></el-table-column><el-table-column label="渠道" width="190"><template #default="{ row }"><span v-for="delivery in row.deliveries" :key="delivery.id" class="channel-chip">{{ label('channel', delivery.channel) }} · {{ label('deliveryStatus', delivery.status) }}</span></template></el-table-column><el-table-column label="已读" width="90"><template #default="{ row }">{{ label('notificationStatus', row.status) }}</template></el-table-column><el-table-column label="时间" width="170"><template #default="{ row }">{{ time(row.createdAt) }}</template></el-table-column></el-table>
        </el-tab-pane>
        <el-tab-pane label="投递队列"><el-table :data="deliveries" class="glass-table" empty-text="暂无投递记录" max-height="560"><el-table-column prop="notificationId" label="消息" width="90" /><el-table-column label="渠道" width="140"><template #default="{ row }">{{ label('channel', row.channel) }}</template></el-table-column><el-table-column label="状态" width="100"><template #default="{ row }">{{ label('deliveryStatus', row.status) }}</template></el-table-column><el-table-column prop="attempts" label="尝试" width="80" /><el-table-column prop="errorMessage" label="错误" min-width="200" show-overflow-tooltip /><el-table-column label="发送时间" width="170"><template #default="{ row }">{{ time(row.sentAt) }}</template></el-table-column></el-table>
        </el-tab-pane>
      </el-tabs>
    </section>
    <el-dialog v-model="dialog" title="发送统一消息" width="620px"><el-form label-position="top"><el-form-item label="会员"><el-select v-model="form.memberIds" multiple filterable style="width:100%"><el-option v-for="member in members" :key="member.id" :label="member.nickname + ' · ' + (member.phone || '未留手机号')" :value="member.id" /></el-select></el-form-item><div class="form-grid"><el-form-item label="事件类型"><el-select v-model="form.eventCode" filterable allow-create default-first-option style="width:100%"><el-option v-for="item in eventOptions" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item><el-form-item label="发送渠道"><el-select v-model="form.channels" multiple style="width:100%"><el-option label="站内消息" value="IN_APP" /><el-option label="微信订阅消息" value="WECHAT" /><el-option label="短信" value="SMS" /></el-select></el-form-item></div><el-form-item label="标题"><el-input v-model="form.title" maxlength="120" /></el-form-item><el-form-item label="内容"><el-input v-model="form.content" type="textarea" :rows="4" maxlength="1000" /></el-form-item><el-form-item label="跳转页面"><el-input v-model="form.pagePath" /></el-form-item><el-form-item label="营销消息"><el-checkbox v-model="form.marketing">这是营销或推广消息，仅向已单独同意营销授权的会员发送</el-checkbox></el-form-item></el-form><template #footer><button class="button" type="button" @click="dialog = false">取消</button><button class="button primary" type="button" @click="send">创建并发送</button></template></el-dialog>
  </div>
</template>

<style scoped>.notification-card { padding: 20px 24px; }.channel-chip { margin: 2px; display: inline-flex; padding: 3px 6px; border-radius: 999px; background: rgba(196,91,60,.09); color: var(--accent); font-size: 9px; }.form-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 0 14px; }</style>
