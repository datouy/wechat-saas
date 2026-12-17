<script setup lang="ts">
import { useAuthStore } from '../store/auth'
import { label, roleLabel } from '../utils/labels'

const auth = useAuthStore()
const devDocs = import.meta.env.DEV
</script>

<template>
  <div class="view-stack">
    <section class="view-head glass-card">
      <div><p class="eyebrow">工作空间</p><h2>门店设置</h2><p>当前租户、账号安全和运行环境入口。</p></div>
    </section>
    <section class="settings-grid">
      <article class="glass-card panel-card" v-tilt>
        <p class="eyebrow">当前租户</p>
        <h3>{{ auth.tenant?.name }}</h3>
        <dl class="settings-list">
          <div><dt>租户标识</dt><dd>{{ auth.tenant?.code }}</dd></div>
          <div><dt>租户状态</dt><dd><span class="status-pill">{{ label('tenantStatus', auth.tenant?.status) }}</span></dd></div>
          <div><dt>当前角色</dt><dd>{{ roleLabel(auth.user?.role) }}</dd></div>
        </dl>
      </article>
      <article class="glass-card panel-card" v-tilt>
        <p class="eyebrow">接口与安全</p>
        <h3>Java + MySQL 底座</h3>
        <p class="muted-copy">管理端通过 JWT 访问 Spring Boot API；租户身份来自登录令牌，不在前端自行拼接 tenantId。</p>
        <div v-if="devDocs" class="soft-note">OpenAPI：<a href="/swagger-ui.html" target="_blank" rel="noreferrer">/swagger-ui.html</a></div>
        <div v-else class="soft-note">生产环境已关闭 OpenAPI 文档。</div>
      </article>
      <article class="glass-card panel-card" v-tilt>
        <p class="eyebrow">常用入口</p>
        <h3>常用安全入口</h3>
        <ul class="plain-list"><li><router-link to="/account">修改当前账号密码</router-link></li><li v-if="auth.user?.role === 'OWNER'"><router-link to="/users">管理员工账号与角色</router-link></li><li>真实支付与证书配置位于“微信能力”</li><li>租户启停与到期由平台控制台管理</li></ul>
      </article>
    </section>
  </div>
</template>

