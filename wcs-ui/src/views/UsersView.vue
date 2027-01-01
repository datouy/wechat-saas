<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { api } from '../api/client'
import { useAuthStore } from '../store/auth'
import type { TenantUserRole, TenantUserRow, TenantUserStatus, StoreRow } from '../types'

const auth = useAuthStore()
const rows = ref<TenantUserRow[]>([])
const stores = ref<StoreRow[]>([])
const permissionCatalog = ref<Record<string, string>>({})
const loading = ref(true)
const error = ref('')
const createDialog = ref(false)
const editDialog = ref(false)
const passwordDialog = ref(false)
const saving = ref(false)
const editing = ref<TenantUserRow | null>(null)
const createForm = reactive<{ username: string; password: string; displayName: string; role: TenantUserRole; storeId: number | null; permissions: string[] }>({
  username: '', password: '', displayName: '', role: 'MANAGER', storeId: null, permissions: []
})
const editForm = reactive<{ displayName: string; role: TenantUserRole; status: TenantUserStatus; storeId: number | null; permissions: string[] }>({
  displayName: '', role: 'MANAGER', status: 'ACTIVE', storeId: null, permissions: []
})
const passwordForm = reactive({ password: '', confirmPassword: '' })
const roleOptions: Array<{ value: TenantUserRole; label: string; hint: string }> = [
  { value: 'OWNER', label: '负责人', hint: '完整经营权限' },
  { value: 'MANAGER', label: '运营管理员', hint: '商品、订单与营销' },
  { value: 'FULFILLMENT', label: '履约人员', hint: '订单履约与配送' }
]

function roleLabel(role: string) { return roleOptions.find(item => item.value === role)?.label || role }
function permissionName(code: string) { return permissionCatalog.value[code] || code }
function time(value: string) { return new Date(value).toLocaleString('zh-CN', { hour12: false }) }

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [userRows, storeRows, permissions] = await Promise.all([
      api.adminUsers(), api.stores(), api.permissionCatalog()
    ])
    rows.value = userRows
    stores.value = storeRows
    permissionCatalog.value = permissions
  }
  catch (err) { error.value = err instanceof Error ? err.message : '账号加载失败' }
  finally { loading.value = false }
}

function openCreate() {
  Object.assign(createForm, { username: '', password: '', displayName: '', role: 'MANAGER', storeId: stores.value[0]?.id || null, permissions: [] })
  createDialog.value = true
}

async function createUser() {
  if (!/^[A-Za-z0-9._-]{3,64}$/.test(createForm.username.trim())) { ElMessage.warning('用户名需为 3-64 位字母、数字、点、横线或下划线'); return }
  if (!createForm.displayName.trim() || createForm.password.length < 10) { ElMessage.warning('请填写显示名称，密码至少 10 位并包含字母和数字'); return }
  saving.value = true
  try {
    await api.createAdminUser({ ...createForm, username: createForm.username.trim(), displayName: createForm.displayName.trim(),
      permissions: createForm.permissions.length ? createForm.permissions : undefined })
    ElMessage.success('员工账号已创建')
    createDialog.value = false
    await load()
  } catch (err) { ElMessage.error(err instanceof Error ? err.message : '账号创建失败') }
  finally { saving.value = false }
}

function openEdit(row: TenantUserRow) {
  editing.value = row
  Object.assign(editForm, { displayName: row.displayName, role: row.role, status: row.status,
    storeId: row.storeId, permissions: [...row.permissions] })
  editDialog.value = true
}

async function updateUser() {
  if (!editing.value) return
  saving.value = true
  try {
    await api.updateAdminUser(editing.value.id, { ...editForm, displayName: editForm.displayName.trim() })
    ElMessage.success('账号信息已更新')
    editDialog.value = false
    await load()
  } catch (err) { ElMessage.error(err instanceof Error ? err.message : '账号更新失败') }
  finally { saving.value = false }
}

function openPassword(row: TenantUserRow) {
  editing.value = row
  Object.assign(passwordForm, { password: '', confirmPassword: '' })
  passwordDialog.value = true
}

async function resetPassword() {
  if (!editing.value) return
  if (passwordForm.password.length < 10) { ElMessage.warning('密码至少 10 位并包含字母和数字'); return }
  if (passwordForm.password !== passwordForm.confirmPassword) { ElMessage.warning('两次输入的密码不一致'); return }
  saving.value = true
  try {
    await api.resetAdminUserPassword(editing.value.id, passwordForm.password)
    ElMessage.success('密码已重置')
    passwordDialog.value = false
  } catch (err) { ElMessage.error(err instanceof Error ? err.message : '密码重置失败') }
  finally { saving.value = false }
}

onMounted(load)
</script>

<template>
  <div class="view-stack users-page">
    <section class="view-head glass-card users-head">
      <div><p class="eyebrow">团队权限</p><h2>员工账号</h2><p>为运营和履约人员分配独立账号，避免共用负责人密码。</p></div>
      <button type="button" class="button primary" @click="openCreate">新增员工</button>
    </section>
    <p v-if="error" class="form-error">{{ error }}</p>
    <el-skeleton v-if="loading" :rows="5" animated />
    <section v-else class="glass-card table-card" v-tilt>
      <el-table :data="rows" class="glass-table" empty-text="暂无员工账号">
        <el-table-column label="员工" min-width="220"><template #default="{ row }"><div class="user-cell"><span>{{ row.displayName.slice(0, 1) }}</span><div><strong>{{ row.displayName }}</strong><small>{{ row.username }}</small></div></div></template></el-table-column>
        <el-table-column label="角色" width="150"><template #default="{ row }"><el-tag effect="plain">{{ roleLabel(row.role) }}</el-tag></template></el-table-column>
        <el-table-column label="数据范围" width="140"><template #default="{ row }">{{ row.role === 'OWNER' ? '全部门店' : (stores.find(store => store.id === row.storeId)?.name || '未限定') }}</template></el-table-column>
        <el-table-column label="权限" min-width="180"><template #default="{ row }"><span class="permission-summary">{{ row.role === 'OWNER' ? '全部权限' : row.permissions.slice(0, 3).map(permissionName).join('、') + (row.permissions.length > 3 ? ` 等 ${row.permissions.length} 项` : '') }}</span></template></el-table-column>
        <el-table-column label="状态" width="110"><template #default="{ row }"><span class="status-pill">{{ row.status === 'ACTIVE' ? '启用' : '停用' }}</span></template></el-table-column>
        <el-table-column label="创建时间" min-width="170"><template #default="{ row }">{{ time(row.createdAt) }}</template></el-table-column>
        <el-table-column label="操作" width="180" align="right"><template #default="{ row }"><button type="button" class="text-link" @click="openEdit(row)">编辑</button><button type="button" class="text-link danger" @click="openPassword(row)">重置密码</button></template></el-table-column>
      </el-table>
    </section>
    <div class="soft-note">当前登录账号：{{ auth.user?.username }}。负责人不能停用自己，也不能移除租户最后一名启用中的负责人。</div>

    <el-dialog v-model="createDialog" title="新增员工账号" width="500px" :close-on-click-modal="false">
      <el-form label-position="top">
        <el-form-item label="登录用户名"><el-input v-model="createForm.username" maxlength="64" placeholder="例如 zhangsan" /></el-form-item>
        <el-form-item label="显示名称"><el-input v-model="createForm.displayName" maxlength="80" placeholder="例如 张三" /></el-form-item>
        <el-form-item label="角色"><el-select v-model="createForm.role" style="width: 100%"><el-option v-for="item in roleOptions" :key="item.value" :label="`${item.label} · ${item.hint}`" :value="item.value" /></el-select></el-form-item>
        <el-form-item label="数据范围"><el-select v-model="createForm.storeId" clearable style="width: 100%" placeholder="负责人默认全部门店"><el-option v-for="store in stores" :key="store.id" :label="store.name" :value="store.id" /></el-select></el-form-item>
        <el-form-item label="细粒度权限"><el-select v-model="createForm.permissions" multiple collapse-tags style="width: 100%" placeholder="留空使用角色默认权限"><el-option v-for="(name, code) in permissionCatalog" :key="code" :label="name" :value="code" /></el-select></el-form-item>
        <el-form-item label="初始密码"><el-input v-model="createForm.password" type="password" show-password placeholder="至少 10 位，包含字母和数字" /></el-form-item>
      </el-form>
      <template #footer><button type="button" class="button" @click="createDialog = false">取消</button><button type="button" class="button primary" :disabled="saving" @click="createUser">创建账号</button></template>
    </el-dialog>

    <el-dialog v-model="editDialog" title="编辑员工账号" width="500px" :close-on-click-modal="false">
      <el-form label-position="top">
        <el-form-item label="显示名称"><el-input v-model="editForm.displayName" maxlength="80" /></el-form-item>
        <el-form-item label="角色"><el-select v-model="editForm.role" style="width: 100%"><el-option v-for="item in roleOptions" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item>
        <el-form-item label="数据范围"><el-select v-model="editForm.storeId" clearable style="width: 100%" placeholder="全部门店"><el-option v-for="store in stores" :key="store.id" :label="store.name" :value="store.id" /></el-select></el-form-item>
        <el-form-item label="细粒度权限"><el-select v-model="editForm.permissions" multiple collapse-tags style="width: 100%"><el-option v-for="(name, code) in permissionCatalog" :key="code" :label="name" :value="code" /></el-select></el-form-item>
        <el-form-item label="账号状态"><el-select v-model="editForm.status" style="width: 100%"><el-option label="启用" value="ACTIVE" /><el-option label="停用" value="DISABLED" /></el-select></el-form-item>
      </el-form>
      <template #footer><button type="button" class="button" @click="editDialog = false">取消</button><button type="button" class="button primary" :disabled="saving" @click="updateUser">保存</button></template>
    </el-dialog>

    <el-dialog v-model="passwordDialog" :title="`重置密码 · ${editing?.displayName || ''}`" width="460px" :close-on-click-modal="false">
      <el-form label-position="top">
        <el-form-item label="新密码"><el-input v-model="passwordForm.password" type="password" show-password placeholder="至少 10 位，包含字母和数字" /></el-form-item>
        <el-form-item label="确认新密码"><el-input v-model="passwordForm.confirmPassword" type="password" show-password /></el-form-item>
      </el-form>
      <template #footer><button type="button" class="button" @click="passwordDialog = false">取消</button><button type="button" class="button primary" :disabled="saving" @click="resetPassword">重置密码</button></template>
    </el-dialog>
  </div>
</template>

<style scoped>
.users-page { max-width: 1120px; }
.users-head { align-items: center; }
.user-cell { display: flex; align-items: center; gap: 11px; }
.user-cell > span { width: 36px; height: 36px; display: grid; place-items: center; border-radius: 13px; background: rgba(196,91,60,.14); color: var(--accent-deep); font-family: Georgia, serif; }
.user-cell strong, .user-cell small { display: block; }
.user-cell small { margin-top: 2px; color: var(--muted); font-size: 9px; }
.text-link + .text-link { margin-left: 12px; }
.danger { color: #9f3f32; }
.permission-summary { color: var(--muted); font-size: 10px; line-height: 1.5; }
</style>
