<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '../store/auth'

interface CommandItem {
  label: string
  path: string
  hint: string
  ownerOnly?: boolean
}

const router = useRouter()
const auth = useAuthStore()
const open = ref(false)
const query = ref('')
const active = ref(0)
const inputRef = ref<HTMLInputElement | null>(null)

const adminItems: CommandItem[] = [
  { label: '今天', path: '/dashboard', hint: '经营总览' },
  { label: '商品', path: '/products', hint: '商品与库存' },
  { label: '分类', path: '/categories', hint: '多级分类与排序' },
  { label: '订单', path: '/orders', hint: '订单履约' },
  { label: '客户', path: '/members', hint: '会员与积分' },
  { label: '员工账号', path: '/users', hint: '角色、账号和密码重置', ownerOnly: true },
  { label: '设置', path: '/settings', hint: '门店与安全' },
  { label: '账号安全', path: '/account', hint: '修改当前登录密码' },
  { label: '审计', path: '/audit', hint: '操作留痕' },
  { label: '优惠券', path: '/coupons', hint: '满减与领取' },
  { label: '团购', path: '/group-buys', hint: '成团活动' },
  { label: '榜单', path: '/rankings', hint: '商品、团长、会员与社区榜' },
  { label: '社区运营', path: '/community', hint: '自提点、团长、配送与售后' },
  { label: '问卷', path: '/forms', hint: '表单与统计' },
  { label: '预约', path: '/appointments', hint: '服务与时段' },
  { label: '微信能力', path: '/wechat', hint: '登录支付订阅' },
  { label: '退出登录', path: '/login', hint: '会话' }
]

const platformItems: CommandItem[] = [
  { label: '租户管理', path: '/platform/tenants', hint: '创建、启停与到期控制' },
  { label: '账号安全', path: '/account', hint: '修改当前登录密码' },
  { label: '退出登录', path: '/login', hint: '会话' }
]

const items = computed(() => auth.user?.role === 'PLATFORM_ADMIN' ? platformItems : adminItems)

const filtered = computed(() => {
  const keyword = query.value.trim().toLowerCase()
  const visible = items.value.filter(item => !('ownerOnly' in item) || !item.ownerOnly || auth.user?.role === 'OWNER')
  if (!keyword) return visible
  return visible.filter(item => item.label.toLowerCase().includes(keyword) || item.hint.toLowerCase().includes(keyword))
})

function show() {
  open.value = true
  query.value = ''
  active.value = 0
  nextTick(() => inputRef.value?.focus())
}

function hide() {
  open.value = false
}

function navigate(item?: CommandItem) {
  const target = item || filtered.value[active.value]
  if (!target) return
  hide()
  if (target.path === '/login') {
    auth.logout()
  }
  router.push(target.path)
}

function onKeydown(event: KeyboardEvent) {
  if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === 'k') {
    event.preventDefault()
    open.value ? hide() : show()
    return
  }
  if (!open.value) return
  if (event.key === 'Escape') hide()
  if (event.key === 'ArrowDown') {
    event.preventDefault()
    active.value = Math.min(active.value + 1, filtered.value.length - 1)
  }
  if (event.key === 'ArrowUp') {
    event.preventDefault()
    active.value = Math.max(active.value - 1, 0)
  }
  if (event.key === 'Enter') {
    event.preventDefault()
    navigate()
  }
}

onMounted(() => window.addEventListener('keydown', onKeydown))
onBeforeUnmount(() => window.removeEventListener('keydown', onKeydown))

defineExpose({ open: show })
</script>

<template>
  <Teleport to="body">
    <Transition name="palette">
      <div v-if="open" class="command-layer" @click.self="hide">
        <div class="command-panel">
          <input ref="inputRef" v-model="query" placeholder="搜索页面或命令…" aria-label="命令搜索" />
          <div class="command-list">
            <button
              v-for="(item, index) in filtered"
              :key="item.path"
              type="button"
              class="command-item"
              :class="{ active: index === active }"
              @mouseenter="active = index"
              @click="navigate(item)"
            >
              <span>{{ item.label }}</span>
              <small>{{ item.hint }}</small>
            </button>
            <p v-if="filtered.length === 0" class="command-empty">没有匹配结果</p>
          </div>
          <footer class="command-foot"><span>↑↓ 选择</span><span>Enter 跳转</span><span>Esc 关闭</span></footer>
        </div>
      </div>
    </Transition>
  </Teleport>
</template>

