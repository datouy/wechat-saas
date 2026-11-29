<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api } from '../api/client'
import type { CategoryNode } from '../types'

const rows = ref<CategoryNode[]>([])
const loading = ref(true)
const error = ref('')
const dialog = ref(false)
const editing = ref<CategoryNode | null>(null)
const saving = ref(false)
const form = reactive({ parentId: null as number | null, name: '', imageUrl: '', sortOrder: 0, enabled: true })

const flatOptions = computed(() => {
  const result: Array<{ id: number; label: string }> = []
  const walk = (items: CategoryNode[], prefix = '') => items.forEach(item => {
    result.push({ id: item.id, label: prefix + item.name })
    walk(item.children || [], prefix + item.name + ' / ')
  })
  walk(rows.value)
  return result
})

async function load() {
  loading.value = true
  error.value = ''
  try { rows.value = await api.productCategories() }
  catch (err) { error.value = err instanceof Error ? err.message : '分类加载失败' }
  finally { loading.value = false }
}

function openCreate(parentId: number | null = null) {
  editing.value = null
  Object.assign(form, { parentId, name: '', imageUrl: '', sortOrder: 0, enabled: true })
  dialog.value = true
}

function openEdit(row: CategoryNode) {
  editing.value = row
  Object.assign(form, { parentId: row.parentId, name: row.name, imageUrl: row.imageUrl || '', sortOrder: row.sortOrder, enabled: row.enabled })
  dialog.value = true
}

async function save() {
  if (!form.name.trim()) { ElMessage.warning('请输入分类名称'); return }
  saving.value = true
  try {
    const payload = { parentId: form.parentId, name: form.name.trim(), imageUrl: form.imageUrl.trim() || null, sortOrder: form.sortOrder, enabled: form.enabled }
    if (editing.value) await api.updateProductCategory(editing.value.id, payload)
    else await api.createProductCategory(payload)
    ElMessage.success(editing.value ? '分类已更新' : '分类已创建')
    dialog.value = false
    await load()
  } catch (err) { ElMessage.error(err instanceof Error ? err.message : '保存失败') }
  finally { saving.value = false }
}

async function remove(row: CategoryNode) {
  try {
    await ElMessageBox.confirm(`确认删除分类“${row.name}”？`, '删除分类', { type: 'warning' })
    await api.deleteProductCategory(row.id)
    ElMessage.success('分类已删除')
    await load()
  } catch (err) { if (err !== 'cancel') ElMessage.error(err instanceof Error ? err.message : '删除失败') }
}

onMounted(load)
</script>

<template>
  <div class="view-stack">
    <section class="view-head glass-card">
      <div><p class="eyebrow">CATEGORY TREE</p><h2>商品分类</h2><p>维护多级分类、排序、图片与上下架状态，商品和移动端筛选会同步使用。</p></div>
      <button type="button" class="button primary" @click="openCreate(null)">新增一级分类</button>
    </section>
    <div v-if="error" class="form-error">{{ error }}</div>
    <el-skeleton v-if="loading" :rows="6" animated />
    <section v-else class="glass-card table-card">
      <el-table :data="rows" row-key="id" default-expand-all class="glass-table" empty-text="暂无分类">
        <el-table-column label="分类" min-width="260"><template #default="{ row }"><div class="category-cell"><span>{{ row.name.slice(0, 1) }}</span><div><strong>{{ row.name }}</strong><small>ID {{ row.id }} · 排序 {{ row.sortOrder }}</small></div></div></template></el-table-column>
        <el-table-column label="状态" width="100"><template #default="{ row }"><span class="status-pill">{{ row.enabled ? '启用' : '停用' }}</span></template></el-table-column>
        <el-table-column label="图片" min-width="200"><template #default="{ row }"><span class="muted">{{ row.imageUrl || '-' }}</span></template></el-table-column>
        <el-table-column label="操作" width="250" align="right"><template #default="{ row }"><button type="button" class="text-link" @click="openCreate(row.id)">新增下级</button><button type="button" class="text-link" @click="openEdit(row)">编辑</button><button type="button" class="text-link danger" @click="remove(row)">删除</button></template></el-table-column>
      </el-table>
    </section>
    <el-dialog v-model="dialog" :title="editing ? '编辑分类' : '新增分类'" width="500px" :close-on-click-modal="false">
      <el-form label-position="top">
        <el-form-item label="分类名称"><el-input v-model="form.name" maxlength="40" /></el-form-item>
        <el-form-item label="上级分类"><el-select v-model="form.parentId" clearable style="width: 100%"><el-option v-for="item in flatOptions.filter(item => item.id !== editing?.id)" :key="item.id" :label="item.label" :value="item.id" /></el-select></el-form-item>
        <el-form-item label="分类图片 URL"><el-input v-model="form.imageUrl" /></el-form-item>
        <div class="dialog-grid"><el-form-item label="排序"><el-input-number v-model="form.sortOrder" :step="1" /></el-form-item><el-form-item label="状态"><el-switch v-model="form.enabled" active-text="启用" inactive-text="停用" /></el-form-item></div>
      </el-form>
      <template #footer><button type="button" class="button" @click="dialog = false">取消</button><button type="button" class="button primary" :disabled="saving" @click="save">{{ saving ? '保存中…' : '保存' }}</button></template>
    </el-dialog>
  </div>
</template>

<style scoped>
.category-cell { display: flex; align-items: center; gap: 10px; }
.category-cell > span { width: 34px; height: 34px; display: grid; place-items: center; border-radius: 12px; background: rgba(196,91,60,.14); color: var(--accent-deep); }
.category-cell strong, .category-cell small { display: block; }
.category-cell small, .muted { color: var(--muted); font-size: 10px; }
.dialog-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
.danger { color: #9f3f32; margin-left: 10px; }
</style>
