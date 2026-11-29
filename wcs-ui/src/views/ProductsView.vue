<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api } from '../api/client'
import type { CategoryNode, InventoryAdjustmentRow, ProductRow, ProductSkuRow, ProductSpecRow } from '../types'

interface SpecForm { name: string; valuesText: string }
interface SkuForm { id?: number; skuCode: string; specs: Record<string, string>; specName: string; priceYuan: number; originalPriceYuan: number; stock: number; imageUrl: string; enabled: boolean }

const products = ref<ProductRow[]>([])
const categories = ref<CategoryNode[]>([])
const keyword = ref('')
const categoryId = ref<number | null>(null)
const sort = ref('sales_desc')
const filter = ref<'all' | 'on_sale' | 'low_stock'>('all')
const page = ref(1)
const pageSize = 20
const total = ref(0)
const loading = ref(true)
const error = ref('')

const productDialog = ref(false)
const editingId = ref<number | null>(null)
const productForm = reactive({
  name: '', description: '', imageUrl: '', categoryId: null as number | null,
  detailHtml: '', galleryText: '', unit: '件', priceYuan: 0, originalPriceYuan: 0,
  stock: 0, onSale: true, specs: [] as SpecForm[], skus: [] as SkuForm[]
})

const stockDialog = ref(false)
const stockTarget = ref<ProductRow | null>(null)
const stockForm = reactive({ skuId: null as number | null, delta: 1, reason: '' })
const stockSkuOptions = ref<ProductSkuRow[]>([])
const historyDialog = ref(false)
const historyRows = ref<InventoryAdjustmentRow[]>([])

const categoryOptions = computed(() => {
  const rows: Array<{ id: number; label: string }> = []
  const walk = (items: CategoryNode[], prefix = '') => items.forEach(item => {
    rows.push({ id: item.id, label: prefix + item.name })
    walk(item.children || [], prefix + item.name + ' / ')
  })
  walk(categories.value)
  return rows
})
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageSize)))

function money(cents: number) { return '¥' + (Number(cents || 0) / 100).toFixed(2) }
function time(value: string) { return value ? new Date(value).toLocaleString('zh-CN', { hour12: false }) : '' }

async function loadCategories() {
  categories.value = await api.productCategories()
}

async function load(resetPage = false) {
  if (resetPage) page.value = 1
  loading.value = true
  error.value = ''
  try {
    const result = await api.products({
      keyword: keyword.value.trim() || undefined,
      categoryId: categoryId.value || undefined,
      sort: sort.value,
      onSale: filter.value === 'on_sale' ? true : undefined,
      lowStock: filter.value === 'low_stock',
      page: page.value,
      size: pageSize
    })
    products.value = result.content
    total.value = result.totalElements
    if (page.value > totalPages.value) { page.value = totalPages.value; await load() }
  } catch (err) { error.value = err instanceof Error ? err.message : '商品加载失败' }
  finally { loading.value = false }
}

function setFilter(value: 'all' | 'on_sale' | 'low_stock') {
  filter.value = value
  load(true)
}

function resetForm() {
  Object.assign(productForm, {
    name: '', description: '', imageUrl: '', categoryId: null, detailHtml: '', galleryText: '',
    unit: '件', priceYuan: 0, originalPriceYuan: 0, stock: 0, onSale: true, specs: [], skus: []
  })
}

function openCreate() {
  editingId.value = null
  resetForm()
  productDialog.value = true
}

async function openEdit(product: ProductRow) {
  try {
    const detail = await api.product(product.id)
    editingId.value = product.id
    Object.assign(productForm, {
      name: detail.name,
      description: detail.description || '',
      imageUrl: detail.imageUrl || '',
      categoryId: detail.categoryId,
      detailHtml: detail.detailHtml || '',
      galleryText: (detail.galleryImages || []).join('\n'),
      unit: detail.unit || '件',
      priceYuan: detail.priceCent / 100,
      originalPriceYuan: detail.originalPriceCent / 100,
      stock: detail.stock,
      onSale: detail.onSale,
      specs: (detail.specs || []).map((spec: ProductSpecRow) => ({ name: spec.name, valuesText: spec.values.join('，') })),
      skus: (detail.skus || []).map((sku: ProductSkuRow) => ({
        id: sku.id, skuCode: sku.skuCode, specs: sku.specs, specName: sku.specName || sku.skuCode,
        priceYuan: sku.priceCent / 100, originalPriceYuan: sku.originalPriceCent / 100,
        stock: sku.stock, imageUrl: sku.imageUrl || '', enabled: sku.enabled
      }))
    })
    productDialog.value = true
  } catch (err) { ElMessage.error(err instanceof Error ? err.message : '商品详情加载失败') }
}

function addSpec() { productForm.specs.push({ name: '', valuesText: '' }) }
function removeSpec(index: number) { productForm.specs.splice(index, 1); productForm.skus = [] }

function parsedSpecs(): ProductSpecRow[] {
  return productForm.specs.map(spec => ({ name: spec.name.trim(), values: spec.valuesText.split(/[，,\n]/).map(value => value.trim()).filter(Boolean) })).filter(spec => spec.name && spec.values.length)
}

function generateSkus() {
  const specs = parsedSpecs()
  if (!specs.length) { ElMessage.warning('请先填写规格名称和规格值'); return }
  const combinations: Array<Record<string, string>> = [{}]
  for (const spec of specs) {
    const next: Array<Record<string, string>> = []
    for (const current of combinations) for (const value of spec.values) next.push({ ...current, [spec.name]: value })
    combinations.splice(0, combinations.length, ...next)
  }
  const existing = new Map(productForm.skus.map(sku => [JSON.stringify(sku.specs), sku]))
  productForm.skus = combinations.map((specMap, index) => {
    const old = existing.get(JSON.stringify(specMap))
    return old || {
      skuCode: '', specs: specMap, specName: Object.values(specMap).join(' / '),
      priceYuan: productForm.priceYuan, originalPriceYuan: productForm.originalPriceYuan || productForm.priceYuan,
      stock: 0, imageUrl: '', enabled: true, _newIndex: index
    } as SkuForm
  })
}

async function saveProduct() {
  if (!productForm.name.trim() || !productForm.categoryId) { ElMessage.warning('请填写商品名称并选择分类'); return }
  if (productForm.priceYuan <= 0) { ElMessage.warning('请输入有效价格'); return }
  const specs = parsedSpecs()
  const skus = productForm.skus.map((sku, index) => ({
    id: sku.id, skuCode: sku.skuCode || `SKU-${Date.now()}-${index + 1}`,
    specs: sku.specs, priceCent: Math.round(sku.priceYuan * 100),
    originalPriceCent: Math.round((sku.originalPriceYuan || sku.priceYuan) * 100),
    stock: sku.stock, imageUrl: sku.imageUrl || null, enabled: sku.enabled
  }))
  const payload = {
    name: productForm.name.trim(), description: productForm.description, imageUrl: productForm.imageUrl,
    categoryId: productForm.categoryId, detailHtml: productForm.detailHtml,
    galleryImages: productForm.galleryText.split(/\n|,/).map(value => value.trim()).filter(Boolean),
    unit: productForm.unit, priceCent: Math.round(productForm.priceYuan * 100),
    originalPriceCent: Math.round((productForm.originalPriceYuan || productForm.priceYuan) * 100),
    stock: productForm.stock, onSale: productForm.onSale, specs,
    skus: specs.length ? skus : []
  }
  try {
    if (editingId.value) await api.updateProduct(editingId.value, payload)
    else await api.createProduct(payload)
    ElMessage.success(editingId.value ? '商品已更新' : '商品已创建')
    productDialog.value = false
    await load()
  } catch (err) { ElMessage.error(err instanceof Error ? err.message : '保存失败') }
}

async function offShelf(product: ProductRow) {
  try {
    await ElMessageBox.confirm('下架后商品仍保留历史订单数据，是否继续？', '下架商品', { type: 'warning' })
    await api.offShelfProduct(product.id)
    ElMessage.success('商品已下架')
    await load()
  } catch (err) { if (err !== 'cancel') ElMessage.error(err instanceof Error ? err.message : '操作失败') }
}

async function openStock(product: ProductRow) {
  try {
    const detail = await api.product(product.id)
    stockTarget.value = product
    stockSkuOptions.value = detail.skus || []
    stockForm.skuId = stockSkuOptions.value[0]?.id || null
    stockForm.delta = 1
    stockForm.reason = ''
    stockDialog.value = true
  } catch (err) { ElMessage.error(err instanceof Error ? err.message : 'SKU 加载失败') }
}

async function saveStock() {
  if (!stockTarget.value || !stockForm.reason.trim() || stockForm.delta === 0) { ElMessage.warning('请填写 SKU、调整数量和原因'); return }
  try {
    await api.adjustStock(stockTarget.value.id, { skuId: stockForm.skuId, delta: stockForm.delta, reason: stockForm.reason })
    ElMessage.success('SKU 库存已调整')
    stockDialog.value = false
    await load()
  } catch (err) { ElMessage.error(err instanceof Error ? err.message : '库存调整失败') }
}

async function openHistory(product: ProductRow) {
  historyRows.value = await api.adjustments(product.id)
  historyDialog.value = true
}

async function undoAdjustment(row: InventoryAdjustmentRow) {
  try {
    await ElMessageBox.confirm('撤销后将反向调整 SKU 库存，是否继续？', '撤销库存调整', { type: 'warning' })
    await api.undoAdjustment(row.id)
    ElMessage.success('库存调整已撤销')
    historyRows.value = await api.adjustments(row.productId)
    await load()
  } catch (err) { if (err !== 'cancel') ElMessage.error(err instanceof Error ? err.message : '撤销失败') }
}

onMounted(async () => {
  try { await loadCategories() } catch (err) { ElMessage.error(err instanceof Error ? err.message : '分类加载失败') }
  await load()
})
</script>

<template>
  <div class="view-stack">
    <section class="view-head glass-card">
      <div><p class="eyebrow">CATALOG</p><h2>商品中心</h2><p>分类、规格 SKU、图文详情、价格库存与上下架统一管理。</p></div>
      <button type="button" class="button primary" @click="openCreate">新增商品</button>
    </section>

    <section class="glass-card search-panel">
      <input v-model="keyword" class="glass-input" placeholder="搜索名称、描述、分类、规格" @keyup.enter="load(true)" />
      <el-select v-model="categoryId" clearable placeholder="全部分类" style="width: 190px" @change="load(true)"><el-option v-for="item in categoryOptions" :key="item.id" :label="item.label" :value="item.id" /></el-select>
      <el-select v-model="sort" style="width: 150px" @change="load(true)"><el-option label="销量优先" value="sales_desc" /><el-option label="价格从低到高" value="price_asc" /><el-option label="价格从高到低" value="price_desc" /><el-option label="最新上架" value="newest" /></el-select>
      <button type="button" class="button primary" @click="load(true)">搜索</button>
    </section>
    <div class="filter-capsules">
      <button type="button" :class="{ active: filter === 'all' }" @click="setFilter('all')">全部</button>
      <button type="button" :class="{ active: filter === 'on_sale' }" @click="setFilter('on_sale')">在售</button>
      <button type="button" :class="{ active: filter === 'low_stock' }" @click="setFilter('low_stock')">低库存</button>
      <span class="muted">共 {{ total }} 个商品</span>
    </div>

    <div v-if="error" class="form-error">{{ error }}</div>
    <el-skeleton v-if="loading" :rows="6" animated />
    <div v-else-if="products.length === 0" class="empty-glass glass-card">没有匹配的商品</div>
    <section v-else class="product-grid">
      <article v-for="product in products" :key="product.id" class="product-card glass-card" v-tilt>
        <div class="product-visual">{{ product.name.slice(0, 1) }}</div>
        <div class="product-copy">
          <div class="product-title-row"><h3>{{ product.name }}</h3><span class="status-pill" :class="{ off: !product.onSale }">{{ product.onSale ? '在售' : '下架' }}</span></div>
          <p>{{ product.description || '暂无描述' }}</p>
          <div class="product-meta"><strong>{{ money(product.priceCent) }}</strong><span>库存 {{ product.stock }}</span><span>销量 {{ product.sales }}</span><span>{{ product.unit || '件' }}</span></div>
          <div class="card-actions"><button type="button" class="text-link" @click="openEdit(product)">编辑</button><button type="button" class="text-link" @click="openStock(product)">调库存</button><button type="button" class="text-link" @click="openHistory(product)">记录</button><button type="button" class="text-link danger" @click="offShelf(product)">下架</button></div>
        </div>
      </article>
    </section>
    <div class="pager"><button type="button" class="button" :disabled="page <= 1" @click="page--; load()">上一页</button><span>{{ page }} / {{ totalPages }}</span><button type="button" class="button" :disabled="page >= totalPages" @click="page++; load()">下一页</button></div>

    <el-dialog v-model="productDialog" :title="editingId ? '编辑商品' : '新增商品'" width="900px" :close-on-click-modal="false">
      <el-form label-position="top">
        <div class="dialog-grid"><el-form-item label="商品名称"><el-input v-model="productForm.name" maxlength="80" /></el-form-item><el-form-item label="商品分类"><el-select v-model="productForm.categoryId" style="width: 100%"><el-option v-for="item in categoryOptions" :key="item.id" :label="item.label" :value="item.id" /></el-select></el-form-item></div>
        <el-form-item label="商品简介"><el-input v-model="productForm.description" type="textarea" :rows="2" maxlength="500" /></el-form-item>
        <div class="dialog-grid"><el-form-item label="主图 URL"><el-input v-model="productForm.imageUrl" /></el-form-item><el-form-item label="单位"><el-input v-model="productForm.unit" maxlength="24" /></el-form-item></div>
        <el-form-item label="轮播图 URL（每行一个）"><el-input v-model="productForm.galleryText" type="textarea" :rows="2" /></el-form-item>
        <el-form-item label="图文详情 HTML"><el-input v-model="productForm.detailHtml" type="textarea" :rows="5" placeholder="支持标题、段落、图片、链接等安全 HTML" /></el-form-item>
        <div class="dialog-grid three"><el-form-item label="售价（元）"><el-input-number v-model="productForm.priceYuan" :min="0.01" :precision="2" /></el-form-item><el-form-item label="原价（元）"><el-input-number v-model="productForm.originalPriceYuan" :min="0.01" :precision="2" /></el-form-item><el-form-item v-if="!editingId" label="默认库存"><el-input-number v-model="productForm.stock" :min="0" /></el-form-item></div>
        <el-form-item label="上架状态"><el-switch v-model="productForm.onSale" active-text="在售" inactive-text="下架" /></el-form-item>

        <div class="spec-head"><strong>规格定义</strong><button type="button" class="text-link" @click="addSpec">新增规格</button></div>
        <div v-for="(spec, index) in productForm.specs" :key="index" class="spec-row"><el-input v-model="spec.name" placeholder="规格名，例如 颜色" /><el-input v-model="spec.valuesText" placeholder="规格值，用逗号分隔" /><button type="button" class="text-link danger" @click="removeSpec(index)">删除</button></div>
        <button v-if="productForm.specs.length" type="button" class="button" @click="generateSkus">生成/更新 SKU</button>

        <el-table v-if="productForm.skus.length" :data="productForm.skus" class="glass-table sku-table" size="small">
          <el-table-column label="规格" min-width="150"><template #default="{ row }">{{ Object.values(row.specs).join(' / ') }}</template></el-table-column>
          <el-table-column label="SKU 编码" min-width="140"><template #default="{ row }"><el-input v-model="row.skuCode" /></template></el-table-column>
          <el-table-column label="售价" width="130"><template #default="{ row }"><el-input-number v-model="row.priceYuan" :min="0.01" :precision="2" :controls="false" /></template></el-table-column>
          <el-table-column label="库存" width="110"><template #default="{ row }"><el-input-number v-model="row.stock" :min="0" :controls="false" /></template></el-table-column>
          <el-table-column label="启用" width="80"><template #default="{ row }"><el-switch v-model="row.enabled" /></template></el-table-column>
        </el-table>
      </el-form>
      <template #footer><button class="button" type="button" @click="productDialog = false">取消</button><button class="button primary" type="button" @click="saveProduct">保存商品</button></template>
    </el-dialog>

    <el-dialog v-model="stockDialog" title="SKU 库存调整" width="460px">
      <p class="dialog-hint">{{ stockTarget?.name }}</p>
      <el-form label-position="top"><el-form-item label="SKU"><el-select v-model="stockForm.skuId" style="width: 100%"><el-option v-for="item in stockSkuOptions" :key="item.id" :label="`${item.specName || item.skuCode} · 库存 ${item.stock}`" :value="item.id!" /></el-select></el-form-item><el-form-item label="调整数量"><el-input-number v-model="stockForm.delta" :step="1" /></el-form-item><el-form-item label="原因"><el-input v-model="stockForm.reason" maxlength="200" /></el-form-item></el-form>
      <template #footer><button class="button" type="button" @click="stockDialog = false">取消</button><button class="button primary" type="button" @click="saveStock">确认调整</button></template>
    </el-dialog>

    <el-dialog v-model="historyDialog" title="SKU 库存调整记录" width="760px">
      <el-table :data="historyRows" class="glass-table"><el-table-column label="时间" width="150"><template #default="{ row }">{{ time(row.createdAt) }}</template></el-table-column><el-table-column prop="skuName" label="SKU" min-width="120" /><el-table-column prop="reason" label="原因" min-width="160" /><el-table-column label="变化" width="150"><template #default="{ row }">{{ row.beforeStock }} → {{ row.afterStock }}（{{ row.delta > 0 ? '+' : '' }}{{ row.delta }}）</template></el-table-column><el-table-column prop="actorName" label="操作人" width="100" /><el-table-column label="操作" width="90"><template #default="{ row }"><button v-if="!row.undoneAt" type="button" class="text-link" @click="undoAdjustment(row)">撤销</button><span v-else class="muted">已撤销</span></template></el-table-column></el-table>
    </el-dialog>
  </div>
</template>

<style scoped>
.search-panel { display: flex; gap: 10px; align-items: center; flex-wrap: wrap; padding: 16px; }
.search-panel .glass-input { flex: 1; min-width: 220px; }
.product-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(270px, 1fr)); gap: 14px; }
.product-card { padding: 20px; display: flex; gap: 16px; }
.product-visual { width: 64px; height: 64px; flex: 0 0 auto; display: grid; place-items: center; border-radius: 20px; background: rgba(196,91,60,.14); color: var(--accent-deep); font-family: Georgia, serif; font-size: 26px; }
.product-copy { flex: 1; min-width: 0; }
.product-title-row { display: flex; align-items: center; justify-content: space-between; gap: 10px; }
.product-title-row h3 { margin: 0; font-size: 15px; }
.product-copy p { color: var(--muted); font-size: 11px; line-height: 1.6; min-height: 34px; }
.product-meta { display: flex; flex-wrap: wrap; gap: 10px; color: var(--muted); font-size: 10px; }
.product-meta strong { color: var(--ink); font-size: 15px; }
.card-actions { display: flex; flex-wrap: wrap; gap: 10px; margin-top: 12px; padding-top: 10px; border-top: 1px solid rgba(255,255,255,.35); }
.danger { color: #9f3f32; }
.dialog-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
.dialog-grid.three { grid-template-columns: 1fr 1fr 1fr; }
.dialog-hint, .muted { color: var(--muted); font-size: 11px; }
.spec-head { display: flex; justify-content: space-between; align-items: center; margin: 18px 0 10px; }
.spec-row { display: grid; grid-template-columns: 1fr 2fr 50px; gap: 8px; margin-bottom: 8px; align-items: center; }
.sku-table { margin-top: 14px; }
.pager { display: flex; justify-content: center; align-items: center; gap: 14px; color: var(--muted); font-size: 12px; }
@media (max-width: 760px) { .dialog-grid, .dialog-grid.three { grid-template-columns: 1fr; } .spec-row { grid-template-columns: 1fr; } .product-card { flex-direction: column; } }
</style>
