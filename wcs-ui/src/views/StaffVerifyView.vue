<script setup lang="ts">
import { nextTick, onBeforeUnmount, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { api } from '../api/client'

interface BarcodeResult { rawValue: string }
interface BarcodeDetectorLike { detect(source: HTMLVideoElement): Promise<BarcodeResult[]> }
interface BarcodeDetectorConstructor {
  new(options: { formats: string[] }): BarcodeDetectorLike
}

const code = ref('')
const cameraOpen = ref(false)
const video = ref<HTMLVideoElement | null>(null)
const verifying = ref(false)
const lastResult = ref<{ orderNo: string; memberName: string; pickupPointName: string | null } | null>(null)
const history = ref<Array<{ orderNo: string; memberName: string; time: string }>>([])
let stream: MediaStream | null = null
let detector: BarcodeDetectorLike | null = null
let scanFrame = 0

function detectorConstructor(): BarcodeDetectorConstructor | undefined {
  return (window as unknown as { BarcodeDetector?: BarcodeDetectorConstructor }).BarcodeDetector
}

async function verify(value = code.value) {
  const normalized = value.trim().toUpperCase()
  if (!normalized || verifying.value) return
  verifying.value = true
  try {
    const order = await api.verifyPickupCode(normalized)
    lastResult.value = { orderNo: order.orderNo, memberName: order.memberName, pickupPointName: order.pickupPointName }
    history.value.unshift({ orderNo: order.orderNo, memberName: order.memberName, time: new Date().toLocaleTimeString('zh-CN', { hour12: false }) })
    code.value = ''
    ElMessage.success(`订单 ${order.orderNo} 核销成功`)
    if (navigator.vibrate) navigator.vibrate([80, 40, 80])
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '核销失败')
  } finally {
    verifying.value = false
  }
}

async function openCamera() {
  const Constructor = detectorConstructor()
  if (!Constructor) {
    ElMessage.warning('当前浏览器不支持相机二维码识别，请使用手机相机扫码后粘贴自提码')
    return
  }
  try {
    stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: { ideal: 'environment' } }, audio: false })
    detector = new Constructor({ formats: ['qr_code'] })
    cameraOpen.value = true
    await nextTick()
    if (!video.value) return
    video.value.srcObject = stream
    await video.value.play()
    scanLoop()
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '无法打开相机')
    stopCamera()
  }
}

async function scanLoop() {
  if (!cameraOpen.value || !video.value || !detector) return
  try {
    const results = await detector.detect(video.value)
    if (results.length && results[0].rawValue) {
      const value = results[0].rawValue
      stopCamera()
      await verify(value)
      return
    }
  } catch {
  }
  scanFrame = requestAnimationFrame(scanLoop)
}

function stopCamera() {
  cancelAnimationFrame(scanFrame)
  stream?.getTracks().forEach(track => track.stop())
  stream = null
  detector = null
  cameraOpen.value = false
}

onBeforeUnmount(stopCamera)
</script>

<template>
  <div class="view-stack verify-page">
    <section class="view-head glass-card">
      <div><p class="eyebrow">PICKUP DESK</p><h2>扫码核销</h2><p>店员可直接扫描会员自提二维码，也支持手工输入自提码。</p></div>
      <span class="online-pill"><i></i> 核销台在线</span>
    </section>

    <section class="verify-grid">
      <div class="glass-card verify-card">
        <div class="scan-icon">扫</div><h3>扫描会员自提码</h3><p>打开后置相机，将二维码放入取景框即可自动识别。</p>
        <button class="button primary full" type="button" @click="openCamera">打开相机扫码</button>
        <div class="divider"><span>或手工输入</span></div>
        <el-input v-model="code" size="large" placeholder="输入 PK 开头的自提码" clearable @keyup.enter="verify()" />
        <button class="button full" type="button" :disabled="verifying || !code.trim()" @click="verify()">{{ verifying ? '核销中…' : '确认核销' }}</button>
      </div>

      <div class="glass-card result-card" :class="{ success: lastResult }">
        <template v-if="lastResult"><span class="success-mark">✓</span><p class="eyebrow">LAST VERIFIED</p><h3>{{ lastResult.orderNo }}</h3><p>{{ lastResult.memberName }} · {{ lastResult.pickupPointName || '自提点' }}</p><strong>核销成功</strong></template>
        <template v-else><span class="wait-mark">邻</span><p class="eyebrow">WAITING</p><h3>等待扫码</h3><p>最近一笔核销结果会显示在这里。</p></template>
      </div>
    </section>

    <section v-if="history.length" class="glass-card history-card"><div class="history-head"><h3>本次核销记录</h3><span>{{ history.length }} 笔</span></div><div v-for="item in history" :key="item.orderNo + item.time" class="history-row"><span>{{ item.orderNo }}</span><span>{{ item.memberName }}</span><time>{{ item.time }}</time></div></section>

    <el-dialog v-model="cameraOpen" title="扫描自提二维码" width="560px" :before-close="stopCamera">
      <div class="camera-shell"><video ref="video" playsinline muted /><div class="camera-frame"></div><p>将二维码放入框内</p></div>
      <template #footer><button class="button" type="button" @click="stopCamera">关闭相机</button></template>
    </el-dialog>
  </div>
</template>

<style scoped>
.verify-page { max-width: 980px; margin: 0 auto; }
.verify-grid { display: grid; grid-template-columns: 1.2fr .8fr; gap: 18px; }
.verify-card, .result-card { min-height: 420px; padding: 32px; display: flex; flex-direction: column; align-items: center; justify-content: center; text-align: center; }
.scan-icon, .wait-mark, .success-mark { width: 82px; height: 82px; display: grid; place-items: center; border-radius: 28px; background: rgba(196,91,60,.12); color: var(--accent); font-family: Georgia, 'Songti SC', serif; font-size: 34px; }
.success-mark { background: rgba(54,113,70,.12); color: #367146; }
.verify-card h3, .result-card h3 { margin: 18px 0 8px; font-family: Georgia, 'Songti SC', serif; font-size: 28px; font-weight: 400; }
.verify-card p, .result-card p { color: var(--muted); font-size: 12px; line-height: 1.7; }
.verify-card .el-input { margin: 18px 0 10px; }
.divider { width: 100%; margin: 22px 0 4px; display: flex; align-items: center; gap: 12px; color: var(--muted); font-size: 10px; }
.divider::before, .divider::after { content: ''; flex: 1; height: 1px; background: rgba(43,31,26,.09); }
.result-card.success { border-color: rgba(54,113,70,.22); background: linear-gradient(145deg, rgba(255,255,255,.5), rgba(54,113,70,.08)); }
.result-card strong { margin-top: 18px; color: #367146; font-size: 20px; }
.history-card { padding: 20px 24px; }
.history-head, .history-row { display: flex; align-items: center; justify-content: space-between; gap: 16px; }
.history-head h3 { margin: 0 0 10px; font-family: Georgia, 'Songti SC', serif; font-size: 22px; font-weight: 400; }
.history-head span { color: var(--muted); font-size: 10px; }
.history-row { padding: 11px 0; border-top: 1px solid rgba(43,31,26,.06); font-size: 12px; }
.history-row time { color: var(--muted); font-size: 10px; }
.camera-shell { position: relative; overflow: hidden; border-radius: 20px; background: #111; }
.camera-shell video { width: 100%; max-height: 460px; object-fit: cover; }
.camera-frame { position: absolute; left: 50%; top: 50%; width: 220px; height: 220px; transform: translate(-50%,-50%); border: 3px solid rgba(255,255,255,.9); border-radius: 22px; box-shadow: 0 0 0 999px rgba(0,0,0,.28); }
.camera-shell p { position: absolute; left: 0; right: 0; bottom: 18px; color: #fff; text-align: center; font-size: 12px; }
@media (max-width: 760px) { .verify-grid { grid-template-columns: 1fr; } .verify-card, .result-card { min-height: 330px; } }
</style>
