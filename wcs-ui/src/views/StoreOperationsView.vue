<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { api } from '../api/client'
import type { ProductRow, StoreRow, TenantQuotaUsageRow, WarehouseRow, WarehouseStockRow } from '../types'
import { label } from '../utils/labels'

const loading = ref(true)
const stores = ref<StoreRow[]>([])
const warehouses = ref<WarehouseRow[]>([])
const products = ref<ProductRow[]>([])
const usage = ref<TenantQuotaUsageRow | null>(null)
const activeStoreId = ref<number | null>(null)
const activeWarehouseId = ref<number | null>(null)
const stocks = ref<WarehouseStockRow[]>([])

const storeDialog = ref(false)
const storeForm = reactive({ id: null as number | null, code: '', name: '', address: '', phone: '', enabled: true, isDefault: false })
const warehouseDialog = ref(false)
const warehouseForm = reactive({ id: null as number | null, storeId: null as number | null, code: '', name: '', address: '', enabled: true, isDefault: false })
const stockDialog = ref(false)
const stockForm = reactive({ skuId: null as number | null, productId: null as number | null, stock: 0 })

const skuOptions = computed(() => products.value.flatMap(product => (product.skus || []).filter(sku => sku.enabled)
  .map(sku => ({ ...sku, productName: product.name, productId: product.id }))))

const visibleWarehouses = computed(() => activeStoreId.value
  ? warehouses.value.filter(item => item.storeId === activeStoreId.value)
  : warehouses.value)

function percent(used: number, max: number) {
  return max <= 0 ? 0 : Math.min(100, Math.round(used / max * 100))
}

function money(cents: number) { return '¥' + (Number(cents || 0) / 100).toFixed(2) }
function time(value: string) { return value ? new Date(value).toLocaleString('zh-CN', { hour12: false }) : '-' }

async function load() {
  loading.value = true
  const results = await Promise.allSettled([
    api.stores(), api.warehouses(), api.products({ page: 1, size: 100 }), api.tenantUsage()
  ])
  if (results[0].status === 'fulfilled') stores.value = results[0].value
  if (results[1].status === 'fulfilled') warehouses.value = results[1].value
  if (results[2].status === 'fulfilled') products.value = results[2].value.content
  if (results[3].status === 'fulfilled') usage.value = results[3].value
  if (!activeStoreId.value && stores.value.length) activeStoreId.value = stores.value[0].id
  if (!activeWarehouseId.value && visibleWarehouses.value.length) activeWarehouseId.value = visibleWarehouses.value[0].id
  loading.value = false
}

async function chooseStore(storeId: number | null) {
  activeStoreId.value = storeId
  activeWarehouseId.value = visibleWarehouses.value[0]?.id || null
  await loadStocks()
}

async function chooseWarehouse(warehouseId: number | null) {
  activeWarehouseId.value = warehouseId
  await loadStocks()
}

async function loadStocks() {
  stocks.value = activeWarehouseId.value ? await api.warehouseStocks(activeWarehouseId.value) : []
}

function openStore(row?: StoreRow) {
  Object.assign(storeForm, {
    id: row?.id || null, code: row?.code || '', name: row?.name || '', address: row?.address || '',
    phone: row?.phone || '', enabled: row?.enabled ?? true, isDefault: row?.isDefault ?? stores.value.length === 0
  })
  storeDialog.value = true
}

async function saveStore() {
  if (!storeForm.code.trim() || !storeForm.name.trim()) {
    ElMessage.warning('请填写门店编码和名称')
    return
  }
  const payload = { ...storeForm, code: storeForm.code.trim(), name: storeForm.name.trim(), address: storeForm.address || null, phone: storeForm.phone || null }
  try {
    if (storeForm.id) await api.updateStore(storeForm.id, payload)
    else await api.createStore(payload)
    storeDialog.value = false
    await load()
    ElMessage.success('门店已保存')
  } catch (err) { ElMessage.error(err instanceof Error ? err.message : '门店保存失败') }
}

function openWarehouse(row?: WarehouseRow) {
  Object.assign(warehouseForm, {
    id: row?.id || null, storeId: row?.storeId || activeStoreId.value,
    code: row?.code || '', name: row?.name || '', address: row?.address || '',
    enabled: row?.enabled ?? true, isDefault: row?.isDefault ?? visibleWarehouses.value.length === 0
  })
  warehouseDialog.value = true
}

async function saveWarehouse() {
  if (!warehouseForm.storeId || !warehouseForm.code.trim() || !warehouseForm.name.trim()) {
    ElMessage.warning('请选择门店并填写仓库编码和名称')
    return
  }
  const payload = { ...warehouseForm, code: warehouseForm.code.trim(), name: warehouseForm.name.trim(), address: warehouseForm.address || null }
  try {
    if (warehouseForm.id) await api.updateWarehouse(warehouseForm.id, payload)
    else await api.createWarehouse(payload)
    warehouseDialog.value = false
    await load()
    ElMessage.success('仓库已保存')
  } catch (err) { ElMessage.error(err instanceof Error ? err.message : '仓库保存失败') }
}

function openStock(row?: WarehouseStockRow) {
  const sku = row ? skuOptions.value.find(item => item.id === row.skuId) : null
  Object.assign(stockForm, { skuId: row?.skuId || sku?.id || null, productId: sku?.productId || null, stock: row?.stock || 0 })
  stockDialog.value = true
}

function chooseSku(skuId: number) {
  const sku = skuOptions.value.find(item => item.id === skuId)
  stockForm.productId = sku?.productId || null
}

async function saveStock() {
  if (!activeWarehouseId.value || !stockForm.skuId) {
    ElMessage.warning('请选择商品规格')
    return
  }
  try {
    await api.setWarehouseStock(activeWarehouseId.value, { ...stockForm })
    stockDialog.value = false
    await loadStocks()
    ElMessage.success('仓库库存已更新')
  } catch (err) { ElMessage.error(err instanceof Error ? err.message : '库存更新失败') }
}

onMounted(async () => { await load(); await loadStocks() })
</script>

<template>
  <div class="view-stack">
    <section class="view-head glass-card">
      <div><p class="eyebrow">门店网络</p><h2>多门店与仓库</h2><p>门店决定员工数据范围，仓库维护独立 SKU 库存与锁定数量。</p></div>
      <button class="button" type="button" :disabled="loading" @click="load">刷新</button>
    </section>

    <section v-if="usage" class="quota-grid">
      <article class="glass-card quota-card"><span>套餐 {{ label('servicePlan', usage.planCode, '自定义套餐') }}</span><strong>{{ usage.memberCount }}/{{ usage.maxMembers }}</strong><small>会员</small><div><i :style="{ width: percent(usage.memberCount, usage.maxMembers) + '%' }"></i></div></article>
      <article class="glass-card quota-card"><span>商品配额</span><strong>{{ usage.productCount }}/{{ usage.maxProducts }}</strong><small>商品</small><div><i :style="{ width: percent(usage.productCount, usage.maxProducts) + '%' }"></i></div></article>
      <article class="glass-card quota-card"><span>团队与门店</span><strong>{{ usage.staffCount }}/{{ usage.maxStaff }}</strong><small>员工 · {{ usage.storeCount }}/{{ usage.maxStores }} 门店</small><div><i :style="{ width: percent(usage.staffCount, usage.maxStaff) + '%' }"></i></div></article>
      <article class="glass-card quota-card"><span>素材空间</span><strong>{{ usage.storageUsedMb }}/{{ usage.maxStorageMb }} MB</strong><small>对象存储</small><div><i :style="{ width: percent(usage.storageUsedMb, usage.maxStorageMb) + '%' }"></i></div></article>
    </section>

    <section class="glass-card store-card">
      <div class="tab-head"><div><strong>门店网络</strong><p>员工绑定门店后，只能查看和操作本门店订单。</p></div><button class="button primary" type="button" @click="openStore()">新建门店</button></div>
      <div class="store-grid">
        <button v-for="store in stores" :key="store.id" type="button" :class="['store-tile', { active: activeStoreId === store.id }]" @click="chooseStore(store.id)">
          <span>{{ store.name.slice(0, 1) }}</span><div><strong>{{ store.name }}</strong><small>{{ store.code }} · {{ store.isDefault ? '默认门店' : '普通门店' }}</small></div><em>{{ store.enabled ? '营业中' : '已停用' }}</em><i class="edit-link" @click.stop="openStore(store)">编辑</i>
        </button>
      </div>
    </section>

    <section class="glass-card warehouse-card">
      <div class="tab-head"><div><strong>仓库与库存</strong><p>{{ stores.find(item => item.id === activeStoreId)?.name || '全部门店' }}</p></div><button class="button primary" type="button" @click="openWarehouse()">新建仓库</button></div>
      <div class="warehouse-layout">
        <div class="warehouse-list"><button v-for="warehouse in visibleWarehouses" :key="warehouse.id" type="button" :class="{ active: activeWarehouseId === warehouse.id }" @click="chooseWarehouse(warehouse.id)"><span>{{ warehouse.name }}</span><small>{{ warehouse.code }} · {{ warehouse.isDefault ? '默认仓' : '仓库' }}</small></button><button class="button small" type="button" @click="openWarehouse()">添加仓库</button></div>
        <div class="stock-panel"><div class="stock-head"><strong>SKU 库存</strong><button class="button small" type="button" :disabled="!activeWarehouseId" @click="openStock()">调整库存</button></div>
          <el-table :data="stocks" class="glass-table" empty-text="暂无仓库库存">
            <el-table-column prop="skuId" label="SKU ID" width="90" /><el-table-column prop="skuName" label="规格" min-width="160" /><el-table-column prop="stock" label="库存" width="90" /><el-table-column prop="lockedStock" label="锁定" width="90" /><el-table-column label="更新时间" width="170"><template #default="{ row }">{{ time(row.updatedAt) }}</template></el-table-column><el-table-column label="操作" width="80"><template #default="{ row }"><button class="text-link" type="button" @click="openStock(row)">调整</button></template></el-table-column>
          </el-table>
        </div>
      </div>
    </section>

    <el-dialog v-model="storeDialog" :title="storeForm.id ? '编辑门店' : '新建门店'" width="560px"><el-form label-position="top"><div class="form-grid"><el-form-item label="门店编码"><el-input v-model="storeForm.code" /></el-form-item><el-form-item label="门店名称"><el-input v-model="storeForm.name" /></el-form-item><el-form-item label="联系电话"><el-input v-model="storeForm.phone" /></el-form-item><el-form-item label="地址"><el-input v-model="storeForm.address" /></el-form-item><el-form-item label="启用"><el-switch v-model="storeForm.enabled" /></el-form-item><el-form-item label="默认门店"><el-switch v-model="storeForm.isDefault" /></el-form-item></div></el-form><template #footer><button class="button" type="button" @click="storeDialog = false">取消</button><button class="button primary" type="button" @click="saveStore">保存门店</button></template></el-dialog>
    <el-dialog v-model="warehouseDialog" :title="warehouseForm.id ? '编辑仓库' : '新建仓库'" width="560px"><el-form label-position="top"><el-form-item label="所属门店"><el-select v-model="warehouseForm.storeId" style="width:100%"><el-option v-for="store in stores" :key="store.id" :label="store.name" :value="store.id" /></el-select></el-form-item><div class="form-grid"><el-form-item label="仓库编码"><el-input v-model="warehouseForm.code" /></el-form-item><el-form-item label="仓库名称"><el-input v-model="warehouseForm.name" /></el-form-item></div><el-form-item label="地址"><el-input v-model="warehouseForm.address" /></el-form-item><div class="form-grid"><el-form-item label="启用"><el-switch v-model="warehouseForm.enabled" /></el-form-item><el-form-item label="默认仓"><el-switch v-model="warehouseForm.isDefault" /></el-form-item></div></el-form><template #footer><button class="button" type="button" @click="warehouseDialog = false">取消</button><button class="button primary" type="button" @click="saveWarehouse">保存仓库</button></template></el-dialog>
    <el-dialog v-model="stockDialog" title="调整仓库库存" width="480px"><el-form label-position="top"><el-form-item label="商品规格"><el-select v-model="stockForm.skuId" filterable style="width:100%" @change="chooseSku"><el-option v-for="sku in skuOptions" :key="sku.id" :label="sku.productName + ' · ' + (sku.specName || sku.skuCode)" :value="sku.id!" /></el-select></el-form-item><el-form-item label="目标库存"><el-input-number v-model="stockForm.stock" :min="0" /></el-form-item></el-form><template #footer><button class="button" type="button" @click="stockDialog = false">取消</button><button class="button primary" type="button" @click="saveStock">保存库存</button></template></el-dialog>
  </div>
</template>

<style scoped>
.quota-grid { display: grid; grid-template-columns: repeat(4,minmax(0,1fr)); gap: 12px; }
.quota-card { padding: 17px; display: grid; gap: 5px; }
.quota-card span, .quota-card small { color: var(--muted); font-size: 9px; }.quota-card strong { font-family: Georgia, serif; font-size: 24px; font-weight: 400; }
.quota-card > div { height: 5px; overflow: hidden; border-radius: 99px; background: rgba(43,31,26,.07); }.quota-card i { display: block; height: 100%; background: var(--accent); }
.store-card, .warehouse-card { padding: 20px 24px; }.tab-head { margin-bottom: 16px; display: flex; align-items: center; justify-content: space-between; gap: 16px; }.tab-head p { margin: 4px 0 0; color: var(--muted); font-size: 11px; }
.store-grid { display: grid; grid-template-columns: repeat(3,minmax(0,1fr)); gap: 12px; }.store-tile { position: relative; padding: 15px; display: grid; grid-template-columns: 42px 1fr auto; align-items: center; gap: 10px; border: 1px solid rgba(255,255,255,.48); border-radius: 16px; background: rgba(255,255,255,.28); text-align: left; }.store-tile.active { border-color: rgba(196,91,60,.4); background: rgba(196,91,60,.08); }.store-tile > span { width: 42px; height: 42px; display: grid; place-items: center; border-radius: 13px; background: rgba(196,91,60,.12); color: var(--accent); font-family: Georgia, serif; font-size: 20px; }.store-tile small { display: block; margin-top: 3px; color: var(--muted); font-size: 9px; }.store-tile em { color: #397a4c; font-size: 9px; font-style: normal; }.edit-link { position: absolute; right: 10px; bottom: 8px; color: var(--muted); font-size: 9px; }
.warehouse-layout { display: grid; grid-template-columns: 200px 1fr; gap: 16px; }.warehouse-list { display: flex; flex-direction: column; gap: 7px; }.warehouse-list > button { padding: 12px; display: grid; gap: 3px; border: 1px solid rgba(255,255,255,.42); border-radius: 12px; background: rgba(255,255,255,.26); text-align: left; }.warehouse-list > button.active { background: rgba(196,91,60,.1); border-color: rgba(196,91,60,.35); }.warehouse-list small { color: var(--muted); font-size: 9px; }.stock-panel { min-width: 0; }.stock-head { margin-bottom: 10px; display: flex; justify-content: space-between; align-items: center; }.form-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 0 14px; }
@media (max-width: 900px) { .quota-grid { grid-template-columns: 1fr 1fr; }.store-grid { grid-template-columns: 1fr 1fr; } } @media (max-width: 680px) { .quota-grid, .store-grid, .warehouse-layout, .form-grid { grid-template-columns: 1fr; } }
</style>
