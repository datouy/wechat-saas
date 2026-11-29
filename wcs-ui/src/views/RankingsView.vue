<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { api } from '../api/client'
import type { RankingBoardRow, RankingConfigRow } from '../types'

const configs = ref<RankingConfigRow[]>([])
const loading = ref(true)
const savingType = ref('')
const previews = reactive<Record<string, RankingBoardRow | null>>({})
const forms = reactive<Record<string, { title: string; periodDays: number; limitSize: number; enabled: boolean }>>({})

function money(cents: number) { return '¥' + (Number(cents || 0) / 100).toFixed(2) }
function typeLabel(type: string) { return ({ PRODUCT: '商品榜', LEADER: '团长榜', MEMBER: '会员榜', COMMUNITY: '社区榜' } as Record<string, string>)[type] || type }

async function load() {
  loading.value = true
  try {
    configs.value = await api.rankingConfigs()
    for (const item of configs.value) {
      forms[item.rankingType] = { title: item.title, periodDays: item.periodDays, limitSize: item.limitSize, enabled: item.enabled }
    }
    await Promise.all(configs.value.map(item => preview(item)))
  } catch (err) { ElMessage.error(err instanceof Error ? err.message : '榜单加载失败') }
  finally { loading.value = false }
}

async function preview(config: RankingConfigRow) {
  try { previews[config.rankingType] = await api.rankingPreview(config.rankingType, forms[config.rankingType]?.periodDays) }
  catch { previews[config.rankingType] = null }
}

async function save(config: RankingConfigRow) {
  savingType.value = config.rankingType
  try {
    const updated = await api.updateRankingConfig(config.rankingType, forms[config.rankingType])
    const index = configs.value.findIndex(item => item.rankingType === config.rankingType)
    if (index >= 0) configs.value[index] = updated
    await preview(updated)
    ElMessage.success('榜单配置已保存')
  } catch (err) { ElMessage.error(err instanceof Error ? err.message : '保存失败') }
  finally { savingType.value = '' }
}

onMounted(load)
</script>

<template>
  <div class="view-stack ranking-page">
    <section class="view-head glass-card">
      <div><p class="eyebrow">LEADERBOARDS</p><h2>榜单配置</h2><p>按时间窗口生成商品、团长、会员和社区榜，控制标题、周期、数量与开放状态。</p></div>
    </section>
    <el-skeleton v-if="loading" :rows="8" animated />
    <section v-else class="ranking-grid">
      <article v-for="item in configs" :key="item.rankingType" class="glass-card ranking-card" v-tilt>
        <div class="ranking-head"><div><p class="eyebrow">{{ item.rankingType }}</p><h3>{{ typeLabel(item.rankingType) }}</h3></div><span class="status-pill">{{ forms[item.rankingType]?.enabled ? '开放' : '关闭' }}</span></div>
        <el-form label-position="top" class="config-form">
          <el-form-item label="榜单标题"><el-input v-model="forms[item.rankingType].title" maxlength="80" /></el-form-item>
          <div class="form-row"><el-form-item label="统计周期（天）"><el-input-number v-model="forms[item.rankingType].periodDays" :min="1" :max="3650" /></el-form-item><el-form-item label="展示数量"><el-input-number v-model="forms[item.rankingType].limitSize" :min="1" :max="100" /></el-form-item></div>
          <div class="form-actions"><el-switch v-model="forms[item.rankingType].enabled" active-text="开放" inactive-text="关闭" /><button type="button" class="button primary" :disabled="savingType === item.rankingType" @click="save(item)">{{ savingType === item.rankingType ? '保存中…' : '保存并刷新' }}</button></div>
        </el-form>
        <div class="preview-title">当前榜单预览</div>
        <div v-if="previews[item.rankingType]?.entries?.length" class="rank-list">
          <div v-for="entry in previews[item.rankingType]?.entries" :key="entry.subjectId" class="rank-row"><span class="rank-no" :class="`top-${entry.rank}`">{{ entry.rank }}</span><strong>{{ entry.name }}</strong><div><span>{{ money(entry.valueCent) }}</span><small>{{ entry.secondaryValue }} {{ entry.unit }}</small></div></div>
        </div>
        <div v-else class="empty-rank">当前周期暂无数据</div>
      </article>
    </section>
  </div>
</template>

<style scoped>
.ranking-page { max-width: 1250px; }
.ranking-grid { display: grid; grid-template-columns: repeat(2, minmax(0,1fr)); gap: 16px; }
.ranking-card { padding: 22px; }
.ranking-head, .form-actions { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
.ranking-head h3 { margin: 3px 0 0; font-size: 21px; }
.config-form { margin-top: 16px; }
.form-row { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
.preview-title { margin: 18px 0 8px; padding-top: 14px; border-top: 1px solid rgba(255,255,255,.35); color: var(--muted); font-size: 11px; }
.rank-list { display: grid; gap: 7px; }
.rank-row { display: grid; grid-template-columns: 30px 1fr auto; align-items: center; gap: 10px; padding: 9px 10px; border-radius: 12px; background: rgba(255,255,255,.32); }
.rank-row strong { font-size: 12px; }
.rank-row > div { display: flex; align-items: baseline; gap: 8px; font-size: 12px; }
.rank-row small { color: var(--muted); font-size: 9px; }
.rank-no { width: 26px; height: 26px; display: grid; place-items: center; border-radius: 9px; background: rgba(43,31,26,.08); color: var(--muted); font-size: 11px; }
.rank-no.top-1 { background: #d7a83f; color: #fff; }
.rank-no.top-2 { background: #9ca5ae; color: #fff; }
.rank-no.top-3 { background: #b87850; color: #fff; }
.empty-rank { padding: 24px; text-align: center; color: var(--muted); font-size: 11px; }
@media (max-width: 900px) { .ranking-grid { grid-template-columns: 1fr; } }
</style>
