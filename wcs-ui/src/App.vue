<script setup lang="ts">
import zhCn from 'element-plus/es/locale/lang/zh-cn'
</script>

<template>
  <div class="glass-bg" aria-hidden="true"></div>
  <el-config-provider :locale="zhCn">
    <router-view />
  </el-config-provider>
</template>

