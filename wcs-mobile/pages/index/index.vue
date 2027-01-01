<script setup>
import { onLoad, onShareAppMessage, onShow } from '@dcloudio/uni-app'
import { computed, ref } from 'vue'
import { api } from '../../api/client'
import { label } from '../../utils/labels'

const hotProducts = ref([])
const recommendations = ref([])
const groupBuys = ref([])
const productRanking = ref(null)
const allProducts = ref([])
const storefront = ref(null)
const loading = ref(true)
const error = ref('')
const inviteCode = ref('')
const sharingSession = ref(null)

function money(cents) { return '¥' + (Number(cents || 0) / 100).toFixed(2) }
function goLogin() { uni.navigateTo({ url: '/pages/login/login' }) }
function goProducts() { uni.switchTab({ url: '/pages/products/products' }) }
function openProduct(product) { uni.navigateTo({ url: '/pages/product-detail/product-detail?id=' + product.id }) }
function openCart() { uni.navigateTo({ url: '/pages/cart/cart' }) }
function openMarketing() { uni.navigateTo({ url: '/pages/marketing/marketing' }) }

function checkoutGroup(activity, session) {
  if (!uni.getStorageSync('wechat_saas_token')) {
    uni.showToast({ title: '请先登录后再参团', icon: 'none' })
    setTimeout(() => uni.navigateTo({ url: '/pages/login/login' }), 600)
    return
  }
  uni.navigateTo({ url: `/pages/checkout/checkout?productId=${activity.productId}&skuId=${activity.skuId || ''}&quantity=1&groupBuyId=${activity.id}&groupBuySessionId=${session.id}` })
}

async function startAndBuy(activity) {
  try {
    const session = await api.startGroupBuy(activity.id)
    checkoutGroup(activity, session)
  } catch (err) { uni.showToast({ title: err.message || '开团失败', icon: 'none' }) }
}

async function joinAndBuy(activity, session) {
  try {
    const joined = await api.joinGroupSession(session.id)
    checkoutGroup(activity, joined)
  } catch (err) { uni.showToast({ title: err.message || '参团失败', icon: 'none' }) }
}

async function joinOnly(activity, session) {
  try {
    await api.joinGroupSession(session.id)
    uni.showToast({ title: '参团成功，去订单中支付', icon: 'success' })
    await loadGroups()
  } catch (err) { uni.showToast({ title: err.message || '参团失败', icon: 'none' }) }
}

function prepareShare(session) { sharingSession.value = session }

async function processInvite() {
  if (!inviteCode.value) return
  const code = inviteCode.value
  inviteCode.value = ''
  try {
    const session = await api.joinGroupInvite(code)
    // Find the activity that owns this session so we can take the friend straight to checkout.
    let matchedActivity = null
    for (const activity of groupBuys.value) {
      if ((activity.sessions || []).some(s => s.id === session.id)) { matchedActivity = activity; break }
    }
    if (!matchedActivity) {
      const all = (await api.groupBuys()) || []
      matchedActivity = all.find(a => (a.sessions || []).some(s => s.id === session.id))
    }
    if (matchedActivity) {
      checkoutGroup(matchedActivity, { id: session.id })
      return
    }
    uni.showToast({ title: '已加入邀请团次，去订单中支付', icon: 'success' })
  } catch (err) { uni.showToast({ title: err.message || '邀请码加入失败', icon: 'none' }) }
}

async function loadGroups() { groupBuys.value = (await api.groupBuys() || []).slice(0, 6) }
const hasHot = computed(() => (hotProducts.value || []).length > 0)
const showcaseProducts = computed(() => hasHot.value ? hotProducts.value : allProducts.value.slice(0, 6))

async function authorizeSubscriptions() {
  try {
    const data = await api.subscriptions()
    const ids = (data.events || []).filter(item => item.configured).map(item => item.templateId).slice(0, 3)
    if (!ids.length) { uni.showToast({ title: '暂未配置订阅模板', icon: 'none' }); return }
    const save = async decisions => { await api.authorizeSubscription(decisions); uni.showToast({ title: '订阅授权已记录', icon: 'success' }) }
    if (uni.requestSubscribeMessage && uni.getSystemInfoSync().platform !== 'windows') {
      uni.requestSubscribeMessage({ tmplIds: ids, success(result) { const decisions = {}; ids.forEach(id => { decisions[id] = result[id] === 'accept' ? 'accept' : (result[id] === 'reject' ? 'reject' : 'filter') }); save(decisions) }, fail() { const decisions = {}; ids.forEach(id => { decisions[id] = 'filter' }); save(decisions) } })
    } else { const decisions = {}; ids.forEach(id => { decisions[id] = 'accept' }); await save(decisions) }
  } catch (err) { uni.showToast({ title: err.message || '订阅授权失败', icon: 'none' }) }
}

async function load() {
  if (!uni.getStorageSync('wechat_saas_token')) { loading.value = false; goLogin(); return }
  if (!storefront.value) loading.value = true
  error.value = ''
  try {
    const [hot, recommended, groups, ranking, home, products] = await Promise.all([
      api.hotProducts(7, 6), api.recommendations(6), api.groupBuys(), api.ranking('PRODUCT', 7), api.storefront(), api.products({ size: 20 })
    ])
    allProducts.value = Array.isArray(products) ? products : (products?.content || [])
    hotProducts.value = hot || []
    recommendations.value = recommended || []
    groupBuys.value = (groups || []).slice(0, 6)
    productRanking.value = ranking
    storefront.value = home
    await processInvite()
  } catch (err) {
    error.value = err.message || '加载失败'
    if (err.message && err.message.indexOf('登录') >= 0) goLogin()
  } finally { loading.value = false }
}

onLoad(options => { inviteCode.value = options.inviteCode || '' })
onShow(load)
onShareAppMessage(() => ({
  title: sharingSession.value ? `一起拼「${sharingSession.value.activityTitle}」` : '邻里团，一起买更划算',
  path: sharingSession.value ? `/pages/index/index?inviteCode=${sharingSession.value.inviteCode}` : '/pages/index/index'
}))

function openBanner(banner) {
  if (banner.linkUrl && String(banner.linkUrl).startsWith('/pages/')) uni.navigateTo({ url: banner.linkUrl })
  else if (banner.linkUrl) uni.setClipboardData({ data: banner.linkUrl, success() { uni.showToast({ title: '链接已复制', icon: 'success' }) } })
}

function openTopic(page) { uni.navigateTo({ url: '/pages/topic/topic?slug=' + encodeURIComponent(page.slug) }) }
function openPost(post) { uni.navigateTo({ url: '/pages/content-post/content-post?id=' + post.id }) }
</script>

<template>
  <view class="page-pad">
    <view class="topline"><view><text class="eyebrow">社区市集</text><view class="title">邻里团</view></view><view class="member-dot" @click="uni.switchTab({ url: '/pages/mine/mine' })">邻</view></view>
    <swiper v-if="storefront?.banners?.length" class="banner-swiper" indicator-dots autoplay circular>
      <swiper-item v-for="banner in storefront.banners" :key="banner.id" @click="openBanner(banner)"><image :src="banner.imageUrl" mode="aspectFill" class="banner-image" /></swiper-item>
    </swiper>
    <view class="hero glass">
      <text class="hero-tag">社区好货 · 门店自提 · 售后无忧</text>
      <view class="hero-title">今日新鲜，<br />下楼就能取。</view>
      <view class="hero-actions-main">
        <button class="main-cta" @click="goProducts">去选购下单</button>
        <button class="sub-cta" @click="uni.switchTab({ url: '/pages/orders/orders' })">我的订单 / 自提码</button>
        <button class="icon-cta" @click="openCart">购物车</button>
      </view>
      <view class="hero-orb">邻</view>
    </view>
    <view v-if="error" class="error-line">{{ error }}<button class="retry-inline" @click="load">重新加载</button></view>
    <view v-if="loading" class="loading glass">正在把社区好物装进玻璃盒…</view>
    <template v-else>
      <view v-if="storefront?.pages?.length || storefront?.posts?.length" class="editorial-strip">
        <view v-for="page in storefront.pages" :key="'page-' + page.id" class="editorial-card glass" @click="openTopic(page)"><text class="eyebrow">专题精选</text><view class="editorial-title">{{ page.title }}</view><text class="muted">专题精选 →</text></view>
        <view v-for="post in storefront.posts.slice(0, 2)" :key="'post-' + post.id" class="editorial-card glass" @click="openPost(post)"><text class="eyebrow">邻里生活</text><view class="editorial-title">{{ post.title }}</view><text class="muted">{{ post.summary || '内容种草 →' }}</text></view>
      </view>
      <view class="section-head"><view><text class="eyebrow">{{ hasHot ? '大家都在买' : '本店在售' }}</text><view class="section-title">{{ hasHot ? '邻里热买榜' : '精选好物' }}</view></view><text class="more-link" @click="goProducts">查看全部 →</text></view>
      <view v-if="!showcaseProducts.length && !loading" class="empty-products glass">好物正在上架中，稍后再来看看吧。</view>
      <view class="product-grid"><view v-for="(product, index) in showcaseProducts" :key="product.id" class="product-card glass" @click="openProduct(product)"><view v-if="hasHot" class="rank-chip">{{ index + 1 }}</view><view class="product-mark">{{ product.name.slice(0, 1) }}</view><view class="product-name">{{ product.name }}</view><view class="product-desc">{{ product.description || '社区热销' }}</view><view class="product-foot"><text class="price">{{ money(product.priceCent) }}</text><text class="stock">销量 {{ product.sales || 0 }}</text></view></view></view>

      <view class="section-head"><view><text class="eyebrow">猜你喜欢</text><view class="section-title">为你推荐</view></view></view>
      <view class="product-grid"><view v-for="product in recommendations" :key="product.id" class="product-card glass" @click="openProduct(product)"><view class="product-mark">{{ product.name.slice(0, 1) }}</view><view class="product-name">{{ product.name }}</view><view class="product-desc">{{ product.description || '根据近期浏览推荐' }}</view><view class="product-foot"><text class="price">{{ money(product.priceCent) }}</text><text class="stock">{{ product.unit || '件' }}</text></view></view></view>

      <view v-if="groupBuys.length" class="section-head"><view><text class="eyebrow">邻里拼团 · 未成团自动退款</text><view class="section-title">正在拼团</view></view></view>
      <view class="group-list">
        <view v-for="activity in groupBuys" :key="activity.id" class="group-card glass">
          <view class="group-top"><text class="pill">{{ label('groupBuyStatus', activity.status, '拼团中') }}</text><text class="muted">{{ activity.minParticipants }} 人成团</text></view>
          <view class="group-name">{{ activity.title }}</view><view class="group-desc">{{ activity.productName }} · {{ activity.skuName }} · {{ money(activity.groupPriceCent) }}</view>
          <view v-for="session in activity.sessions.filter(item => item.status === 'OPEN')" :key="session.id" class="session-row">
            <view><text class="session-leader">{{ session.leaderName }} 的团</text><text class="muted">已付款 {{ session.paidCount }} 人 · 还差 {{ session.remaining }} 人成团</text><text class="refund-guarantee">未成团自动原路退钱</text></view>
            <view class="session-actions">
              <button v-if="session.currentMemberId && session.currentOrderId && session.currentMemberStatus === 'PENDING'" class="mini-button" @click="uni.switchTab({ url: '/pages/orders/orders' })">去支付</button>
              <button v-else-if="session.currentMemberId && session.currentMemberStatus === 'PAID'" class="mini-button quiet" open-type="share" @click="prepareShare(session)">{{ session.status === 'SUCCESS' ? '已成团·分享' : '已付款·催好友参团' }}</button>
              <button v-else class="mini-button" @click="checkoutGroup(activity, session)">参团购买</button>
              <button class="mini-button share" open-type="share" @click="prepareShare(session)">邀请</button>
            </view>
          </view>
          <view class="group-foot"><button class="join-button" @click="startAndBuy(activity)">我要开团购买</button><text class="muted">每人每活动限 1 单</text></view>
        </view>
      </view>

      <view class="section-head"><view><text class="eyebrow">成交排行</text><view class="section-title">商品成交榜</view></view></view>
      <view class="ranking-card glass"><view v-for="entry in productRanking?.entries || []" :key="entry.subjectId" class="ranking-row"><text class="ranking-no">{{ entry.rank }}</text><text>{{ entry.name }}</text><text class="price">{{ money(entry.valueCent) }}</text></view><view v-if="!productRanking?.entries?.length" class="muted ranking-empty">当前周期暂无成交数据</view></view>
    </template>
  </view>
</template>

<style>
.topline { padding-top: 18rpx; display: flex; align-items: flex-start; justify-content: space-between; }
.title { margin-top: 4rpx; font-family: Georgia, "Songti SC", serif; font-size: 52rpx; letter-spacing: 2rpx; }
.member-dot { width: 76rpx; height: 76rpx; display: grid; place-items: center; border-radius: 50%; background: rgba(255,255,255,.5); border: 1rpx solid rgba(255,255,255,.7); color: #a7462e; font-family: Georgia, serif; font-size: 30rpx; }
.hero { position: relative; margin-top: 34rpx; padding: 46rpx 38rpx; overflow: hidden; }
.banner-swiper { height: 280rpx; margin-top: 26rpx; overflow: hidden; border-radius: 30rpx; }
.banner-image { width: 100%; height: 100%; }
.hero-tag { color: #a7462e; font-size: 22rpx; }.hero-title { position: relative; z-index: 1; margin-top: 18rpx; font-family: Georgia, "Songti SC", serif; font-size: 56rpx; line-height: 1.16; letter-spacing: -2rpx; }
.hero-actions { position: relative; z-index: 1; display: flex; flex-wrap: wrap; gap: 14rpx; margin-top: 34rpx; }
.hero-actions-main { position: relative; z-index: 1; display: flex; flex-wrap: wrap; gap: 14rpx; margin-top: 36rpx; align-items: center; }
.main-cta { min-height: 88rpx; padding: 0 44rpx; border-radius: 999rpx; background: #c45b3c; color: #fff; font-size: 29rpx; font-weight: 700; box-shadow: 0 8rpx 24rpx rgba(196,91,60,.24); }
.sub-cta { min-height: 88rpx; padding: 0 30rpx; border-radius: 999rpx; background: rgba(255,255,255,.78); color: #2b1f1a; font-size: 24rpx; font-weight: 600; }
.icon-cta { min-height: 80rpx; padding: 0 26rpx; border-radius: 999rpx; background: rgba(255,255,255,.42); color: #7d685e; font-size: 22rpx; }
.empty-products { margin-top: 20rpx; padding: 50rpx 24rpx; text-align: center; color: #7d685e; font-size: 24rpx; }
.refund-guarantee { margin-top: 6rpx; color: #397a4c; font-size: 19rpx; }.primary-button, .quiet-button { min-height: 76rpx; padding: 0 26rpx; border-radius: 999rpx; font-size: 23rpx; }.primary-button { background: #c45b3c; color: #fff; }.quiet-button { background: rgba(255,255,255,.4); border: 1rpx solid rgba(255,255,255,.65); color: #2b1f1a; }.hero-orb { position: absolute; right: -34rpx; bottom: -60rpx; color: rgba(196,91,60,.08); font-family: Georgia, serif; font-size: 260rpx; }
.section-head { margin-top: 44rpx; display: flex; align-items: flex-end; justify-content: space-between; }.section-title { margin-top: 6rpx; font-family: Georgia, "Songti SC", serif; font-size: 38rpx; }.more-link { color: #a7462e; font-size: 22rpx; }
.editorial-strip { margin-top: 34rpx; display: grid; grid-template-columns: 1fr 1fr; gap: 14rpx; }
.editorial-card { padding: 22rpx; display: grid; gap: 8rpx; }
.editorial-title { font-family: Georgia, "Songti SC", serif; font-size: 28rpx; line-height: 1.25; }
.product-grid { margin-top: 20rpx; display: grid; grid-template-columns: 1fr 1fr; gap: 16rpx; }.product-card { position: relative; padding: 24rpx; }.product-mark { width: 70rpx; height: 70rpx; display: grid; place-items: center; border-radius: 22rpx; background: rgba(196,91,60,.16); color: #a7462e; font-family: Georgia, serif; font-size: 30rpx; }.product-name { margin-top: 18rpx; font-size: 26rpx; font-weight: 700; }.product-desc { min-height: 58rpx; margin-top: 6rpx; color: #7d685e; font-size: 20rpx; line-height: 1.5; }.product-foot { margin-top: 18rpx; display: flex; align-items: baseline; justify-content: space-between; }.price { font-size: 30rpx; font-weight: 700; }.stock, .muted { color: #7d685e; font-size: 18rpx; }.rank-chip { position: absolute; right: 16rpx; top: 14rpx; width: 42rpx; height: 42rpx; display: grid; place-items: center; border-radius: 50%; background: #c45b3c; color: #fff; font-size: 19rpx; }
.group-list { margin-top: 20rpx; display: grid; gap: 16rpx; }.group-card { padding: 24rpx; }.group-top, .group-foot, .session-row { display: flex; justify-content: space-between; align-items: center; gap: 14rpx; }.group-name { margin-top: 14rpx; font-size: 30rpx; font-weight: 700; }.group-desc { margin-top: 6rpx; color: #7d685e; font-size: 21rpx; }.session-row { margin-top: 14rpx; padding: 16rpx; border-radius: 20rpx; background: rgba(255,255,255,.36); }.session-row text { display: block; }.session-leader { font-size: 22rpx; font-weight: 700; }.session-actions { display: flex; gap: 8rpx; flex-wrap: wrap; justify-content: flex-end; }.mini-button { min-height: 54rpx; padding: 0 16rpx; border-radius: 999rpx; background: #c45b3c; color: #fff; font-size: 18rpx; }.mini-button.quiet, .mini-button.share { background: rgba(255,255,255,.5); color: #a7462e; }.group-foot { margin-top: 16rpx; }.join-button { min-height: 64rpx; padding: 0 24rpx; border-radius: 999rpx; background: #c45b3c; color: #fff; font-size: 22rpx; }
.ranking-card { margin-top: 18rpx; padding: 18rpx 22rpx; }.ranking-row { display: grid; grid-template-columns: 42rpx 1fr auto; align-items: center; gap: 12rpx; padding: 14rpx 0; border-bottom: 1rpx solid rgba(255,255,255,.3); font-size: 22rpx; }.ranking-no { width: 34rpx; height: 34rpx; display: grid; place-items: center; border-radius: 10rpx; background: rgba(196,91,60,.15); color: #a7462e; font-size: 18rpx; }.ranking-empty { padding: 20rpx; text-align: center; }
.loading { margin-top: 22rpx; padding: 40rpx; text-align: center; color: #7d685e; font-size: 22rpx; }.error-line { margin-top: 18rpx; padding: 18rpx 22rpx; border-radius: 22rpx; background: rgba(163,59,47,.12); color: #9f3f32; font-size: 22rpx; }.retry-inline { min-height: 56rpx; margin-left: 16rpx; padding: 0 20rpx; border-radius: 999rpx; background: rgba(255,255,255,.52); color: #9f3f32; font-size: 20rpx; }
</style>
