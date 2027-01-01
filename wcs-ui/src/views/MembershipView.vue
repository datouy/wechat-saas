<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { api } from '../api/client'
import { useAuthStore } from '../store/auth'
import { label } from '../utils/labels'
import type {
  CouponTemplateRow, MarketingCampaignRow, MemberLevelRow, MemberRow, MemberTagRow, PointsProductRow
} from '../types'

const loading = ref(true)
const auth = useAuthStore()
const canEditLevels = computed(() => auth.user?.role === 'OWNER')
const activeTab = ref('levels')
const levels = ref<MemberLevelRow[]>([])
const tags = ref<MemberTagRow[]>([])
const pointsProducts = ref<PointsProductRow[]>([])
const campaigns = ref<MarketingCampaignRow[]>([])
const members = ref<MemberRow[]>([])
const couponTemplates = ref<CouponTemplateRow[]>([])

const levelDialog = ref(false)
const levelForm = reactive({
  id: null as number | null,
  name: '',
  minSpentYuan: 0,
  minOrders: 0,
  pointsMultiplier: 1,
  discount: 10,
  freeShipping: false,
  benefitsText: '[]',
  enabled: true
})

const tagForm = reactive({ name: '', color: '#c45b3c' })
const tagAssignForm = reactive({ memberId: '', tagIds: [] as number[] })

const pointsDialog = ref(false)
const pointsForm = reactive({
  id: null as number | null,
  name: '',
  imageUrl: '',
  pointsCost: 100,
  stock: 10,
  enabled: true
})

const campaignDialog = ref(false)
const campaignForm = reactive({
  name: '',
  audienceType: 'ALL',
  levelId: null as number | null,
  tagId: null as number | null,
  minOrders: 2,
  couponTemplateId: null as number | null,
  messageTitle: '',
  messageContent: '',
  channels: ['IN_APP']
})

function channelLabel(value: string) {
  return ({ IN_APP: '站内信', WECHAT: '微信订阅消息', SMS: '短信' } as Record<string, string>)[value] || value
}
function campaignChannels(row: MarketingCampaignRow) {
  try {
    const values = JSON.parse(row.channelsJson || '["IN_APP"]') as string[]
    return values.map(channelLabel).join('、')
  } catch { return '站内信' }
}

function money(cents: number) {
  return '¥' + (Number(cents || 0) / 100).toFixed(2)
}

function audienceLabel(type: string) {
  return ({ ALL: '全部会员', LEVEL: '会员等级', TAG: '会员标签', REPURCHASE: '复购会员' } as Record<string, string>)[type] || type
}

async function loadAll() {
  loading.value = true
  const results = await Promise.allSettled([
    api.memberLevels(), api.memberTags(), api.pointsProducts(), api.marketingCampaigns(),
    api.members({ page: 1, size: 100 }), api.couponTemplates()
  ])
  if (results[0].status === 'fulfilled') levels.value = results[0].value
  if (results[1].status === 'fulfilled') tags.value = results[1].value
  if (results[2].status === 'fulfilled') pointsProducts.value = results[2].value
  if (results[3].status === 'fulfilled') campaigns.value = results[3].value
  if (results[4].status === 'fulfilled') members.value = results[4].value.content
  if (results[5].status === 'fulfilled') couponTemplates.value = results[5].value
  loading.value = false
}

function openLevel(row?: MemberLevelRow) {
  levelForm.id = row?.id || null
  levelForm.name = row?.name || ''
  levelForm.minSpentYuan = Number(row?.minSpentCent || 0) / 100
  levelForm.minOrders = row?.minOrders || 0
  levelForm.pointsMultiplier = Number(row?.pointsMultiplierBps || 10000) / 10000
  levelForm.discount = Number(row?.discountBps || 10000) / 1000
  levelForm.freeShipping = row?.freeShipping || false
  levelForm.benefitsText = row?.benefitsJson || '[]'
  levelForm.enabled = row?.enabled ?? true
  levelDialog.value = true
}

async function saveLevel() {
  if (!levelForm.name.trim()) {
    ElMessage.warning('请输入等级名称')
    return
  }
  let benefits: unknown
  try {
    benefits = JSON.parse(levelForm.benefitsText || '[]')
    if (!Array.isArray(benefits)) throw new Error('not array')
  } catch {
    ElMessage.warning('权益配置必须是 JSON 数组')
    return
  }
  const payload = {
    name: levelForm.name,
    minSpentCent: Math.round(levelForm.minSpentYuan * 100),
    minOrders: levelForm.minOrders,
    pointsMultiplierBps: Math.round(levelForm.pointsMultiplier * 10000),
    discountBps: Math.round((Number(levelForm.discount) / 10) * 10000),
    freeShipping: levelForm.freeShipping,
    benefits,
    enabled: levelForm.enabled
  }
  try {
    if (levelForm.id) await api.updateMemberLevel(levelForm.id, payload)
    else await api.createMemberLevel(payload)
    levels.value = await api.memberLevels()
    levelDialog.value = false
    ElMessage.success('会员等级已保存')
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '保存失败')
  }
}

async function createTag() {
  if (!tagForm.name.trim()) {
    ElMessage.warning('请输入标签名称')
    return
  }
  try {
    await api.createMemberTag({ name: tagForm.name.trim(), color: tagForm.color })
    tags.value = await api.memberTags()
    tagForm.name = ''
    ElMessage.success('标签已创建')
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '创建失败')
  }
}

async function assignTags() {
  if (!tagAssignForm.memberId) {
    ElMessage.warning('请选择会员')
    return
  }
  try {
    await api.assignMemberTags(Number(tagAssignForm.memberId), tagAssignForm.tagIds)
    ElMessage.success('会员标签已更新')
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '标签分配失败')
  }
}

function openPoints(row?: PointsProductRow) {
  pointsForm.id = row?.id || null
  pointsForm.name = row?.name || ''
  pointsForm.imageUrl = row?.imageUrl || ''
  pointsForm.pointsCost = row?.pointsCost || 100
  pointsForm.stock = row?.stock || 10
  pointsForm.enabled = row?.enabled ?? true
  pointsDialog.value = true
}

async function savePointsProduct() {
  if (!pointsForm.name.trim() || pointsForm.pointsCost <= 0) {
    ElMessage.warning('请填写商品名称和积分价格')
    return
  }
  const payload = { ...pointsForm, imageUrl: pointsForm.imageUrl || null }
  try {
    if (pointsForm.id) await api.updatePointsProduct(pointsForm.id, payload)
    else await api.createPointsProduct(payload)
    pointsProducts.value = await api.pointsProducts()
    pointsDialog.value = false
    ElMessage.success('积分商品已保存')
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '保存失败')
  }
}

function openCampaign() {
  Object.assign(campaignForm, {
    name: '', audienceType: 'ALL', levelId: levels.value[0]?.id || null, tagId: tags.value[0]?.id || null,
    minOrders: 2, couponTemplateId: null, messageTitle: '', messageContent: '', channels: ['IN_APP']
  })
  campaignDialog.value = true
}

async function saveCampaign() {
  if (!campaignForm.name.trim() || !campaignForm.messageTitle.trim() || !campaignForm.messageContent.trim()) {
    ElMessage.warning('请完整填写活动名称和触达消息')
    return
  }
  if (!campaignForm.channels.length) {
    ElMessage.warning('请至少选择一种触达渠道')
    return
  }
  try {
    await api.createMarketingCampaign({ ...campaignForm })
    campaigns.value = await api.marketingCampaigns()
    campaignDialog.value = false
    ElMessage.success('精准营销活动已创建')
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '创建失败')
  }
}

async function sendCampaign(row: MarketingCampaignRow) {
  try {
    await api.sendMarketingCampaign(row.id)
    campaigns.value = await api.marketingCampaigns()
    ElMessage.success('已进入发送队列，正在分批处理')
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '发送失败')
  }
}

onMounted(loadAll)
</script>

<template>
  <div class="view-stack">
    <section class="view-head glass-card">
      <div><p class="eyebrow">会员营销</p><h2>会员与精准营销</h2><p>等级权益、会员标签、积分商城和分群触达形成持续复购链路。</p></div>
      <el-button :loading="loading" @click="loadAll">刷新数据</el-button>
    </section>

    <section class="glass-card membership-card">
      <el-tabs v-model="activeTab">
        <el-tab-pane label="等级权益" name="levels">
          <div class="tab-head"><div><strong>成长等级</strong><p>消费金额、订单数达标后自动升级；折扣与包邮直接进入结算。</p></div><button v-if="canEditLevels" class="button primary" type="button" @click="openLevel()">新建等级</button></div>
          <el-table :data="levels" class="glass-table" empty-text="暂无会员等级">
            <el-table-column prop="name" label="等级" min-width="130" />
            <el-table-column label="升级门槛" min-width="180"><template #default="{ row }">{{ money(row.minSpentCent) }} · {{ row.minOrders }} 单</template></el-table-column>
            <el-table-column label="会员折扣" width="110"><template #default="{ row }">{{ (row.discountBps / 1000).toFixed(1) }} 折</template></el-table-column>
            <el-table-column label="积分倍率" width="110"><template #default="{ row }">{{ (row.pointsMultiplierBps / 10000).toFixed(1) }}×</template></el-table-column>
            <el-table-column label="包邮" width="80"><template #default="{ row }">{{ row.freeShipping ? '是' : '否' }}</template></el-table-column>
            <el-table-column label="状态" width="85"><template #default="{ row }">{{ row.enabled ? '启用' : '停用' }}</template></el-table-column>
            <el-table-column label="操作" width="80"><template #default="{ row }"><button v-if="canEditLevels" class="text-link" type="button" @click="openLevel(row)">编辑</button><span v-else class="muted-copy">仅负责人</span></template></el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="会员标签" name="tags">
          <div class="two-column">
            <div class="inset-card"><strong>新建标签</strong><p>用于手工圈选与精准营销人群。</p><el-input v-model="tagForm.name" maxlength="40" placeholder="例如：高复购" /><el-color-picker v-model="tagForm.color" /><button class="button primary" type="button" @click="createTag">创建标签</button><div class="tag-list"><span v-for="tag in tags" :key="tag.id" class="member-tag" :style="{ background: (tag.color || '#c45b3c') + '22', color: tag.color || '#c45b3c' }">{{ tag.name }}</span></div></div>
            <div class="inset-card"><strong>给会员打标签</strong><p>选择会员后批量替换当前标签。</p><el-select v-model="tagAssignForm.memberId" filterable placeholder="选择会员"><el-option v-for="member in members" :key="member.id" :label="member.nickname + ' · ' + member.phone" :value="String(member.id)" /></el-select><el-select v-model="tagAssignForm.tagIds" multiple placeholder="选择标签"><el-option v-for="tag in tags" :key="tag.id" :label="tag.name" :value="tag.id" /></el-select><button class="button primary" type="button" @click="assignTags">更新标签</button></div>
          </div>
        </el-tab-pane>

        <el-tab-pane label="积分商城" name="points">
          <div class="tab-head"><div><strong>积分兑换</strong><p>会员端可直接兑换；扣减积分、库存和流水同步完成。</p></div><button class="button primary" type="button" @click="openPoints()">新建商品</button></div>
          <div class="product-cards"><div v-for="item in pointsProducts" :key="item.id" class="mini-product"><img v-if="item.imageUrl" :src="item.imageUrl" alt="" /><div v-else class="mini-cover">{{ item.name.slice(0, 1) }}</div><strong>{{ item.name }}</strong><span>{{ item.pointsCost }} 积分 · 库存 {{ item.stock }}</span><button class="text-link" type="button" @click="openPoints(item)">编辑</button></div></div>
        </el-tab-pane>

        <el-tab-pane label="精准营销" name="campaigns">
          <div class="tab-head"><div><strong>分群触达</strong><p>支持全部会员、指定等级、标签人群和复购会员；仅向已单独同意营销消息的会员发送，支持站内信、微信订阅消息和短信。</p></div><button class="button primary" type="button" @click="openCampaign">新建活动</button></div>
          <el-table :data="campaigns" class="glass-table" empty-text="暂无精准营销活动">
            <el-table-column prop="name" label="活动" min-width="160" />
            <el-table-column label="人群" width="130"><template #default="{ row }">{{ audienceLabel(row.audienceType) }}</template></el-table-column>
            <el-table-column prop="messageTitle" label="消息标题" min-width="170" />
            <el-table-column label="渠道" width="170"><template #default="{ row }">{{ campaignChannels(row) }}</template></el-table-column>
            <el-table-column label="状态" width="100"><template #default="{ row }">{{ label('campaignStatus', row.status) }}</template></el-table-column>
            <el-table-column prop="recipientCount" label="触达人数" width="100" />
            <el-table-column label="操作" width="100"><template #default="{ row }"><button v-if="row.status !== 'SENT'" class="text-link" type="button" @click="sendCampaign(row)">立即发送</button><span v-else class="muted-copy">已完成</span></template></el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </section>

    <el-dialog v-model="levelDialog" :title="levelForm.id ? '编辑会员等级' : '新建会员等级'" width="620px">
      <el-form label-position="top" class="form-grid">
        <el-form-item label="等级名称"><el-input v-model="levelForm.name" maxlength="60" /></el-form-item>
        <el-form-item label="最低累计消费（元）"><el-input-number v-model="levelForm.minSpentYuan" :min="0" :precision="2" /></el-form-item>
        <el-form-item label="最低订单数"><el-input-number v-model="levelForm.minOrders" :min="0" /></el-form-item>
        <el-form-item label="积分倍率"><el-input-number v-model="levelForm.pointsMultiplier" :min="1" :step="0.1" :precision="1" /></el-form-item>
        <el-form-item label="结算折扣（1–10 折）"><el-input-number v-model="levelForm.discount" :min="1" :max="10" :step="0.1" :precision="1" /></el-form-item>
        <el-form-item label="会员包邮"><el-switch v-model="levelForm.freeShipping" /></el-form-item>
        <el-form-item label="权益文案 JSON" class="span-two"><el-input v-model="levelForm.benefitsText" type="textarea" :rows="3" /></el-form-item>
        <el-form-item label="启用"><el-switch v-model="levelForm.enabled" /></el-form-item>
      </el-form>
      <template #footer><button class="button" type="button" @click="levelDialog = false">取消</button><button class="button primary" type="button" @click="saveLevel">保存等级</button></template>
    </el-dialog>

    <el-dialog v-model="pointsDialog" :title="pointsForm.id ? '编辑积分商品' : '新建积分商品'" width="520px">
      <el-form label-position="top"><el-form-item label="商品名称"><el-input v-model="pointsForm.name" maxlength="80" /></el-form-item><el-form-item label="图片地址"><el-input v-model="pointsForm.imageUrl" /></el-form-item><div class="form-grid"><el-form-item label="积分价格"><el-input-number v-model="pointsForm.pointsCost" :min="1" /></el-form-item><el-form-item label="库存"><el-input-number v-model="pointsForm.stock" :min="0" /></el-form-item></div><el-form-item label="启用兑换"><el-switch v-model="pointsForm.enabled" /></el-form-item></el-form>
      <template #footer><button class="button" type="button" @click="pointsDialog = false">取消</button><button class="button primary" type="button" @click="savePointsProduct">保存商品</button></template>
    </el-dialog>

    <el-dialog v-model="campaignDialog" title="新建精准营销" width="640px">
      <el-form label-position="top">
        <div class="form-grid"><el-form-item label="活动名称"><el-input v-model="campaignForm.name" /></el-form-item><el-form-item label="目标人群"><el-select v-model="campaignForm.audienceType"><el-option label="全部会员" value="ALL" /><el-option label="会员等级" value="LEVEL" /><el-option label="会员标签" value="TAG" /><el-option label="复购会员" value="REPURCHASE" /></el-select></el-form-item></div>
        <div class="form-grid"><el-form-item v-if="campaignForm.audienceType === 'LEVEL'" label="目标等级"><el-select v-model="campaignForm.levelId"><el-option v-for="level in levels" :key="level.id" :label="level.name" :value="level.id" /></el-select></el-form-item><el-form-item v-if="campaignForm.audienceType === 'TAG'" label="目标标签"><el-select v-model="campaignForm.tagId"><el-option v-for="tag in tags" :key="tag.id" :label="tag.name" :value="tag.id" /></el-select></el-form-item><el-form-item v-if="campaignForm.audienceType === 'REPURCHASE'" label="最少订单数"><el-input-number v-model="campaignForm.minOrders" :min="2" /></el-form-item><el-form-item label="附带优惠券"><el-select v-model="campaignForm.couponTemplateId" clearable placeholder="可不发放"><el-option v-for="coupon in couponTemplates" :key="coupon.id" :label="coupon.name" :value="coupon.id" /></el-select></el-form-item></div>
        <el-form-item label="消息标题"><el-input v-model="campaignForm.messageTitle" maxlength="120" /></el-form-item><el-form-item label="消息内容"><el-input v-model="campaignForm.messageContent" type="textarea" :rows="4" maxlength="1000" /></el-form-item>
        <el-form-item label="触达渠道"><el-checkbox-group v-model="campaignForm.channels"><el-checkbox label="IN_APP">站内信</el-checkbox><el-checkbox label="WECHAT">微信订阅消息</el-checkbox><el-checkbox label="SMS">短信</el-checkbox></el-checkbox-group></el-form-item>
        <div class="soft-note">系统会跳过未同意营销消息的会员；微信模板或短信网关未配置时，对应渠道会在消息中心显示投递失败。</div>
      </el-form>
      <template #footer><button class="button" type="button" @click="campaignDialog = false">取消</button><button class="button primary" type="button" @click="saveCampaign">保存草稿</button></template>
    </el-dialog>
  </div>
</template>

<style scoped>
.membership-card { padding: 20px 24px; }
.tab-head { margin-bottom: 16px; display: flex; align-items: center; justify-content: space-between; gap: 20px; }
.tab-head p { margin: 4px 0 0; color: var(--muted); font-size: 12px; }
.two-column { display: grid; grid-template-columns: 1fr 1fr; gap: 16px; }
.inset-card { padding: 20px; display: grid; gap: 12px; border: 1px solid rgba(255,255,255,.45); border-radius: 18px; background: rgba(255,255,255,.28); }
.inset-card p { margin: 0; color: var(--muted); font-size: 12px; line-height: 1.7; }
.tag-list { display: flex; flex-wrap: wrap; gap: 8px; }
.member-tag { padding: 5px 10px; border-radius: 999px; font-size: 11px; }
.product-cards { display: grid; grid-template-columns: repeat(4, minmax(0,1fr)); gap: 14px; }
.mini-product { padding: 14px; display: grid; gap: 8px; border: 1px solid rgba(255,255,255,.45); border-radius: 18px; background: rgba(255,255,255,.3); }
.mini-product img, .mini-cover { width: 100%; height: 100px; border-radius: 13px; object-fit: cover; }
.mini-cover { display: grid; place-items: center; background: rgba(196,91,60,.12); color: var(--accent); font-family: Georgia, serif; font-size: 36px; }
.mini-product span { color: var(--muted); font-size: 11px; }
.form-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 0 16px; }
.span-two { grid-column: 1 / -1; }
@media (max-width: 900px) { .product-cards { grid-template-columns: 1fr 1fr; } }
@media (max-width: 700px) { .two-column, .form-grid { grid-template-columns: 1fr; } .span-two { grid-column: auto; } }
</style>
