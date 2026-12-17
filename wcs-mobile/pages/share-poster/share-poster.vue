<script setup>
import { onLoad, onShareAppMessage } from '@dcloudio/uni-app'
import { getCurrentInstance, nextTick, ref } from 'vue'
import { api } from '../../api/client'

const instance = getCurrentInstance()
const product = ref(null)
const tenant = ref(uni.getStorageSync('wechat_saas_tenant') || {})
const drawing = ref(false)
const error = ref('')

function money(cents) {
  return '¥' + (Number(cents || 0) / 100).toFixed(2)
}

function splitText(ctx, text, maxWidth, fontSize) {
  const lines = []
  let line = ''
  ctx.setFontSize(fontSize)
  for (const char of String(text || '')) {
    const next = line + char
    if (ctx.measureText(next).width > maxWidth && line) {
      lines.push(line)
      line = char
    } else {
      line = next
    }
  }
  if (line) lines.push(line)
  return lines.slice(0, 3)
}

function drawPoster() {
  if (!product.value) return
  drawing.value = true
  nextTick(() => {
    const ctx = uni.createCanvasContext('posterCanvas', instance?.proxy)
    ctx.setFillStyle('#f7e6d6')
    ctx.fillRect(0, 0, 600, 900)
    ctx.setFillStyle('#2b1f1a')
    ctx.fillRect(28, 28, 544, 330)
    ctx.setFillStyle('#c45b3c')
    ctx.beginPath()
    ctx.arc(96, 112, 46, 0, Math.PI * 2)
    ctx.fill()
    ctx.setFillStyle('#fffaf4')
    ctx.setFontSize(36)
    ctx.setTextAlign('center')
    ctx.fillText(product.value.name.slice(0, 1), 96, 124)
    ctx.setTextAlign('left')
    ctx.setFillStyle('#fffaf4')
    ctx.setFontSize(20)
    ctx.fillText('邻里团 · 社区好物', 166, 93)
    ctx.setFontSize(34)
    const titleLines = splitText(ctx, product.value.name, 350, 34)
    titleLines.forEach((line, index) => ctx.fillText(line, 166, 137 + index * 46))
    ctx.setFillStyle('#eaa185')
    ctx.setFontSize(18)
    ctx.fillText(tenant.value.name || '邻里团', 40, 300)
    ctx.setFillStyle('#2b1f1a')
    ctx.setFontSize(20)
    ctx.fillText('邻里严选', 40, 430)
    ctx.setFontSize(46)
    splitText(ctx, product.value.description || '把社区好物带回生活。', 500, 46)
      .forEach((line, index) => ctx.fillText(line, 40, 500 + index * 58))
    ctx.setFillStyle('#c45b3c')
    ctx.setFontSize(50)
    ctx.fillText(money(product.value.priceCent), 40, 730)
    ctx.setFillStyle('#7d685e')
    ctx.setFontSize(18)
    ctx.fillText((product.value.unit ? `每${product.value.unit} · ` : '') + '好物正在靠近', 40, 770)
    ctx.setFillStyle('#2b1f1a')
    ctx.fillRect(40, 810, 520, 2)
    ctx.setFontSize(17)
    ctx.fillText('长按保存海报，分享给邻居', 40, 850)
    ctx.draw(false, () => { drawing.value = false })
  })
}

function savePoster() {
  if (!product.value) {
    uni.showToast({ title: '商品信息尚未加载完成', icon: 'none' }); return
  }
  uni.canvasToTempFilePath({
    canvasId: 'posterCanvas',
    success(result) {
      uni.saveImageToPhotosAlbum({
        filePath: result.tempFilePath,
        success() { uni.showToast({ title: '海报已保存', icon: 'success' }) },
        fail() {
          uni.showModal({
            title: '需要相册权限',
            content: '请在设置中允许保存图片到相册。',
            confirmText: '去设置',
            success(modal) { if (modal.confirm) uni.openSetting() }
          })
        }
      })
    },
    fail() { uni.showToast({ title: '海报生成中，请稍后重试', icon: 'none' }) }
  }, instance?.proxy)
}

onLoad(async options => {
  try {
    product.value = await api.product(options?.id)
    drawPoster()
  } catch (err) {
    error.value = err.message || '商品加载失败'
  }
})

onShareAppMessage(() => ({
  title: product.value ? `推荐「${product.value.name}」` : '邻里团社区好物',
  path: product.value ? `/pages/product-detail/product-detail?id=${product.value.id}` : '/pages/index/index'
}))
</script>

<template>
  <view class="page-pad poster-page">
    <view class="eyebrow">好物分享</view>
    <view class="page-title">分享海报</view>
    <view class="hint">保存后发给邻居，或直接转发商品卡片。</view>
    <view v-if="error" class="error-line">{{ error }}</view>
    <view class="canvas-wrap glass">
      <canvas canvas-id="posterCanvas" class="poster-canvas" />
    </view>
    <view class="actions">
      <button class="quiet" :disabled="drawing" @click="savePoster">保存到相册</button>
      <button class="primary" open-type="share">分享给邻居</button>
    </view>
  </view>
</template>

<style>
.poster-page { padding-top: 34rpx; }
.page-title { font-family: Georgia, "Songti SC", serif; font-size: 50rpx; }
.hint { margin-top: 10rpx; color: #7d685e; font-size: 22rpx; }
.error-line { margin-top: 18rpx; padding: 18rpx 22rpx; border-radius: 22rpx; background: rgba(163,59,47,.12); color: #9f3f32; font-size: 22rpx; }
.canvas-wrap { margin-top: 26rpx; padding: 14rpx; display: grid; place-items: center; }
.poster-canvas { width: 600rpx; height: 900rpx; }
.actions { margin-top: 24rpx; display: grid; grid-template-columns: 1fr 1fr; gap: 14rpx; }
.actions button { min-height: 82rpx; border-radius: 999rpx; font-size: 24rpx; }
.quiet { background: rgba(255,255,255,.5); color: #2b1f1a; }
.primary { background: #c45b3c; color: #fff; }
</style>
