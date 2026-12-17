<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { api } from '../api/client'
import type { ContentPostRow, StoreBannerRow, StorePageRow } from '../types'
import AssetUploader from '../components/AssetUploader.vue'
import { label } from '../utils/labels'

interface VisualBlock {
  type: string
  title: string
  text: string
  imageUrl: string
  linkUrl: string
  productId: number | null
}

const activeTab = ref('banners')
const loading = ref(true)
const banners = ref<StoreBannerRow[]>([])
const pages = ref<StorePageRow[]>([])
const posts = ref<ContentPostRow[]>([])

const bannerDialog = ref(false)
const bannerForm = reactive({ id: null as number | null, title: '', imageUrl: '', linkUrl: '', sortOrder: 0, enabled: true })
const pageDialog = ref(false)
const pageForm = reactive({ id: null as number | null, slug: '', title: '', blocksJson: '[]', status: 'DRAFT' })
const builderBlocks = ref<VisualBlock[]>([])
const postDialog = ref(false)
const postForm = reactive({ id: null as number | null, title: '', coverUrl: '', summary: '', contentHtml: '', productIdsJson: '[]', status: 'DRAFT' })

async function loadAll() {
  loading.value = true
  const results = await Promise.allSettled([api.storeBanners(), api.storePages(), api.contentPosts()])
  if (results[0].status === 'fulfilled') banners.value = results[0].value
  if (results[1].status === 'fulfilled') pages.value = results[1].value
  if (results[2].status === 'fulfilled') posts.value = results[2].value
  loading.value = false
}

function openBanner(row?: StoreBannerRow) {
  Object.assign(bannerForm, {
    id: row?.id || null, title: row?.title || '', imageUrl: row?.imageUrl || '', linkUrl: row?.linkUrl || '',
    sortOrder: row?.sortOrder || 0, enabled: row?.enabled ?? true
  })
  bannerDialog.value = true
}

async function saveBanner() {
  if (!bannerForm.imageUrl.trim()) {
    ElMessage.warning('请输入 Banner 图片地址')
    return
  }
  const payload = { ...bannerForm, title: bannerForm.title || null, linkUrl: bannerForm.linkUrl || null }
  try {
    if (bannerForm.id) await api.updateStoreBanner(bannerForm.id, payload)
    else await api.createStoreBanner(payload)
    banners.value = await api.storeBanners()
    bannerDialog.value = false
    ElMessage.success('Banner 已保存')
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '保存失败')
  }
}

function openPage(row?: StorePageRow) {
  Object.assign(pageForm, {
    id: row?.id || null, slug: row?.slug || '', title: row?.title || '',
    blocksJson: row?.blocksJson || '[]', status: row?.status || 'DRAFT'
  })
  try {
    const parsed = JSON.parse(row?.blocksJson || '[]')
    builderBlocks.value = Array.isArray(parsed) ? parsed.map((block: Partial<VisualBlock>) => ({
      type: block.type || 'CONTENT',
      title: block.title || '',
      text: block.text || '',
      imageUrl: block.imageUrl || '',
      linkUrl: block.linkUrl || '',
      productId: block.productId || null
    })) : []
  } catch {
    builderBlocks.value = []
  }
  pageDialog.value = true
}

function addBlock(type: string) {
  builderBlocks.value.push({
    type,
    title: type === 'HERO' ? '新的专题标题' : type === 'PRODUCT' ? '精选好物' : '内容区块',
    text: '',
    imageUrl: '',
    linkUrl: '',
    productId: null
  })
}

function moveBlock(index: number, offset: number) {
  const target = index + offset
  if (target < 0 || target >= builderBlocks.value.length) return
  const [block] = builderBlocks.value.splice(index, 1)
  builderBlocks.value.splice(target, 0, block)
}

function removeBlock(index: number) {
  builderBlocks.value.splice(index, 1)
}

function blockTypeLabel(type: string) {
  return ({ HERO: '首屏主视觉', IMAGE: '图片', PRODUCT: '商品卡片', CONTENT: '图文内容', NOTICE: '公告' } as Record<string, string>)[type] || type
}

async function savePage() {
  if (!pageForm.slug.trim() || !pageForm.title.trim()) {
    ElMessage.warning('请输入页面标识和标题')
    return
  }
  const payload = { ...pageForm, blocksJson: JSON.stringify(builderBlocks.value) }
  try {
    if (pageForm.id) await api.updateStorePage(pageForm.id, payload)
    else await api.createStorePage(payload)
    pages.value = await api.storePages()
    pageDialog.value = false
    ElMessage.success('专题页已保存')
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '保存失败')
  }
}

function openPost(row?: ContentPostRow) {
  Object.assign(postForm, {
    id: row?.id || null, title: row?.title || '', coverUrl: row?.coverUrl || '', summary: row?.summary || '',
    contentHtml: row?.contentHtml || '', productIdsJson: row?.productIdsJson || '[]', status: row?.status || 'DRAFT'
  })
  postDialog.value = true
}

async function savePost() {
  if (!postForm.title.trim()) {
    ElMessage.warning('请输入内容标题')
    return
  }
  try {
    JSON.parse(postForm.productIdsJson || '[]')
  } catch {
    ElMessage.warning('关联商品必须是 JSON 数组')
    return
  }
  const payload = { ...postForm, coverUrl: postForm.coverUrl || null, summary: postForm.summary || null }
  try {
    if (postForm.id) await api.updateContentPost(postForm.id, payload)
    else await api.createContentPost(payload)
    posts.value = await api.contentPosts()
    postDialog.value = false
    ElMessage.success('内容已保存')
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '保存失败')
  }
}

onMounted(loadAll)
</script>

<template>
  <div class="view-stack">
    <section class="view-head glass-card">
      <div><p class="eyebrow">店铺装修</p><h2>店铺装修与内容</h2><p>首页 Banner、专题页和种草内容可在小程序中即时呈现。</p></div>
      <el-button :loading="loading" @click="loadAll">刷新</el-button>
    </section>

    <section class="glass-card storefront-card">
      <el-tabs v-model="activeTab">
        <el-tab-pane label="首页 Banner" name="banners">
          <div class="tab-head"><div><strong>首屏焦点</strong><p>按排序值从小到大展示，关闭后小程序首页会立即隐藏。</p></div><button class="button primary" type="button" @click="openBanner()">新建 Banner</button></div>
          <div class="banner-grid">
            <div v-for="banner in banners" :key="banner.id" class="banner-card">
              <img :src="banner.imageUrl" alt="" />
              <div><strong>{{ banner.title || '未命名 Banner' }}</strong><span>排序 {{ banner.sortOrder }} · {{ banner.enabled ? '展示中' : '已隐藏' }}</span><button class="text-link" type="button" @click="openBanner(banner)">编辑</button></div>
            </div>
            <p v-if="!banners.length" class="muted-copy">还没有首页 Banner。</p>
          </div>
        </el-tab-pane>

        <el-tab-pane label="专题页" name="pages">
          <div class="tab-head"><div><strong>装修页面</strong><p>页面标识用于小程序访问，区块以 JSON 数组保存。</p></div><button class="button primary" type="button" @click="openPage()">新建专题页</button></div>
          <el-table :data="pages" class="glass-table" empty-text="暂无专题页">
            <el-table-column prop="title" label="页面" min-width="160" />
            <el-table-column prop="slug" label="标识" min-width="150" />
            <el-table-column label="状态" width="110"><template #default="{ row }">{{ label('contentStatus', row.status) }}</template></el-table-column>
            <el-table-column label="发布时间" width="170"><template #default="{ row }">{{ row.publishedAt ? new Date(row.publishedAt).toLocaleString('zh-CN', { hour12: false }) : '-' }}</template></el-table-column>
            <el-table-column label="操作" width="80"><template #default="{ row }"><button class="text-link" type="button" @click="openPage(row)">编辑</button></template></el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="内容种草" name="posts">
          <div class="tab-head"><div><strong>内容与商品关联</strong><p>富文本会经过安全清洗，可在内容中关联商品 ID。</p></div><button class="button primary" type="button" @click="openPost()">新建内容</button></div>
          <div class="post-grid">
            <article v-for="post in posts" :key="post.id" class="post-card">
              <img v-if="post.coverUrl" :src="post.coverUrl" alt="" />
              <div v-else class="post-cover">{{ post.title.slice(0, 1) }}</div>
              <span class="status-pill">{{ label('contentStatus', post.status) }}</span><h3>{{ post.title }}</h3><p>{{ post.summary || '暂无摘要' }}</p><button class="text-link" type="button" @click="openPost(post)">编辑内容</button>
            </article>
          </div>
        </el-tab-pane>
      </el-tabs>
    </section>

    <el-dialog v-model="bannerDialog" :title="bannerForm.id ? '编辑 Banner' : '新建 Banner'" width="620px">
      <el-form label-position="top"><el-form-item label="Banner 图片"><AssetUploader v-model="bannerForm.imageUrl" label="上传 Banner" /></el-form-item><el-form-item label="图片地址"><el-input v-model="bannerForm.imageUrl" /></el-form-item><el-form-item label="标题"><el-input v-model="bannerForm.title" maxlength="80" /></el-form-item><el-form-item label="跳转地址"><el-input v-model="bannerForm.linkUrl" placeholder="/pages/products/products 或 https://…" /></el-form-item><div class="form-grid"><el-form-item label="排序"><el-input-number v-model="bannerForm.sortOrder" /></el-form-item><el-form-item label="展示"><el-switch v-model="bannerForm.enabled" /></el-form-item></div></el-form>
      <template #footer><button class="button" type="button" @click="bannerDialog = false">取消</button><button class="button primary" type="button" @click="saveBanner">保存</button></template>
    </el-dialog>

    <el-dialog v-model="pageDialog" :title="pageForm.id ? '编辑专题页' : '新建专题页'" width="1080px" top="4vh">
      <el-form label-position="top"><div class="form-grid builder-meta"><el-form-item label="页面标题"><el-input v-model="pageForm.title" maxlength="120" /></el-form-item><el-form-item label="页面标识"><el-input v-model="pageForm.slug" maxlength="80" placeholder="spring-sale" /></el-form-item><el-form-item label="状态"><el-select v-model="pageForm.status"><el-option label="草稿" value="DRAFT" /><el-option label="已发布" value="PUBLISHED" /><el-option label="下线" value="OFFLINE" /></el-select></el-form-item></div></el-form>
      <div class="builder-toolbar"><span class="muted-copy">添加区块：</span><button class="button small" type="button" @click="addBlock('HERO')">首屏主视觉</button><button class="button small" type="button" @click="addBlock('IMAGE')">图片</button><button class="button small" type="button" @click="addBlock('PRODUCT')">商品</button><button class="button small" type="button" @click="addBlock('CONTENT')">图文</button><button class="button small" type="button" @click="addBlock('NOTICE')">公告</button></div>
      <div class="builder-layout">
        <div class="builder-editor">
          <div v-for="(block, index) in builderBlocks" :key="index" class="builder-block">
            <div class="block-head"><strong>{{ index + 1 }}. {{ blockTypeLabel(block.type) }}</strong><div><button class="text-link" type="button" @click="moveBlock(index, -1)">上移</button><button class="text-link" type="button" @click="moveBlock(index, 1)">下移</button><button class="text-link danger" type="button" @click="removeBlock(index)">删除</button></div></div>
            <el-select v-model="block.type" size="small"><el-option v-for="type in ['HERO','IMAGE','PRODUCT','CONTENT','NOTICE']" :key="type" :label="blockTypeLabel(type)" :value="type" /></el-select>
            <el-input v-model="block.title" size="small" placeholder="区块标题" maxlength="120" />
            <el-input v-model="block.text" size="small" type="textarea" :rows="2" placeholder="说明文字" maxlength="500" />
            <AssetUploader v-if="block.type === 'HERO' || block.type === 'IMAGE'" v-model="block.imageUrl" label="上传区块图片" />
            <div class="block-fields"><el-input v-model="block.linkUrl" size="small" placeholder="跳转路径（选填）" /><el-input-number v-model="block.productId" size="small" :min="0" placeholder="商品 ID" /></div>
          </div>
          <p v-if="!builderBlocks.length" class="builder-empty">从上方添加第一个区块，右侧会实时预览。</p>
        </div>
        <div class="phone-preview"><div class="phone-screen"><div class="preview-eyebrow">{{ pageForm.slug || '专题页' }}</div><h3>{{ pageForm.title || '专题页预览' }}</h3><div v-for="(block, index) in builderBlocks" :key="index" class="preview-block"><img v-if="block.imageUrl" :src="block.imageUrl" alt="" /><span>{{ blockTypeLabel(block.type) }}</span><strong>{{ block.title }}</strong><p>{{ block.text }}</p></div><p v-if="!builderBlocks.length" class="muted-copy">暂无区块</p></div></div>
      </div>
      <template #footer><button class="button" type="button" @click="pageDialog = false">取消</button><button class="button primary" type="button" @click="savePage">保存页面</button></template>
    </el-dialog>

    <el-dialog v-model="postDialog" :title="postForm.id ? '编辑内容' : '新建内容'" width="760px">
      <el-form label-position="top"><el-form-item label="标题"><el-input v-model="postForm.title" maxlength="120" /></el-form-item><el-form-item label="封面图"><AssetUploader v-model="postForm.coverUrl" label="上传封面" /></el-form-item><el-form-item label="封面地址"><el-input v-model="postForm.coverUrl" /></el-form-item><el-form-item label="摘要"><el-input v-model="postForm.summary" maxlength="300" /></el-form-item><el-form-item label="内容 HTML"><el-input v-model="postForm.contentHtml" type="textarea" :rows="9" /></el-form-item><div class="form-grid"><el-form-item label="关联商品 ID JSON"><el-input v-model="postForm.productIdsJson" placeholder="[1,2,3]" /></el-form-item><el-form-item label="状态"><el-select v-model="postForm.status"><el-option label="草稿" value="DRAFT" /><el-option label="已发布" value="PUBLISHED" /><el-option label="下线" value="OFFLINE" /></el-select></el-form-item></div></el-form>
      <template #footer><button class="button" type="button" @click="postDialog = false">取消</button><button class="button primary" type="button" @click="savePost">保存内容</button></template>
    </el-dialog>
  </div>
</template>

<style scoped>
.storefront-card { padding: 20px 24px; }
.tab-head { margin-bottom: 16px; display: flex; align-items: center; justify-content: space-between; gap: 20px; }
.tab-head p { margin: 4px 0 0; color: var(--muted); font-size: 12px; }
.banner-grid { display: grid; grid-template-columns: repeat(3, minmax(0,1fr)); gap: 16px; }
.banner-card { overflow: hidden; border: 1px solid rgba(255,255,255,.45); border-radius: 18px; background: rgba(255,255,255,.3); }
.banner-card img { width: 100%; height: 130px; object-fit: cover; }
.banner-card div { padding: 12px; display: grid; gap: 5px; }
.banner-card span { color: var(--muted); font-size: 10px; }
.post-grid { display: grid; grid-template-columns: repeat(3, minmax(0,1fr)); gap: 16px; }
.post-card { padding: 14px; display: grid; gap: 8px; border: 1px solid rgba(255,255,255,.45); border-radius: 18px; background: rgba(255,255,255,.3); }
.post-card img, .post-cover { width: 100%; height: 130px; border-radius: 13px; object-fit: cover; }
.post-cover { display: grid; place-items: center; background: rgba(196,91,60,.12); color: var(--accent); font-family: Georgia, serif; font-size: 44px; }
.post-card h3 { margin: 0; font-size: 15px; }
.post-card p { min-height: 36px; margin: 0; color: var(--muted); font-size: 11px; line-height: 1.6; }
.post-card .status-pill { justify-self: start; }
.form-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 0 16px; }
.builder-meta { grid-template-columns: 1fr 1fr 180px; }
.builder-toolbar { margin-bottom: 12px; display: flex; flex-wrap: wrap; align-items: center; gap: 8px; }
.builder-layout { display: grid; grid-template-columns: minmax(0,1fr) 310px; gap: 18px; }
.builder-editor { max-height: 62vh; overflow: auto; display: grid; gap: 12px; padding-right: 4px; }
.builder-block { padding: 14px; display: grid; gap: 9px; border: 1px solid rgba(255,255,255,.5); border-radius: 16px; background: rgba(255,255,255,.3); }
.block-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
.block-head div { display: flex; gap: 10px; }
.block-fields { display: grid; grid-template-columns: 1fr 130px; gap: 8px; }
.builder-empty { padding: 50px 20px; text-align: center; color: var(--muted); border: 1px dashed rgba(43,31,26,.16); border-radius: 16px; }
.phone-preview { position: sticky; top: 0; align-self: start; padding: 16px; border-radius: 28px; background: #2b1f1a; box-shadow: 0 24px 48px rgba(43,31,26,.18); }
.phone-screen { height: 600px; overflow: auto; padding: 20px 14px; border-radius: 20px; background: #f8e9d9; color: #2b1f1a; }
.phone-screen h3 { margin: 4px 0 16px; font-family: Georgia, 'Songti SC', serif; font-size: 24px; }
.preview-eyebrow { color: #a7462e; font-size: 9px; letter-spacing: .15em; }
.preview-block { margin-bottom: 10px; padding: 12px; display: grid; gap: 5px; border-radius: 14px; background: rgba(255,255,255,.55); font-size: 11px; }
.preview-block img { width: 100%; height: 90px; border-radius: 10px; object-fit: cover; }
.preview-block span { color: #a7462e; font-size: 8px; }
.preview-block p { margin: 0; color: #7d685e; font-size: 10px; line-height: 1.5; }
.danger { color: #9f3f32; }
@media (max-width: 900px) { .banner-grid, .post-grid { grid-template-columns: 1fr 1fr; } }
@media (max-width: 900px) { .builder-layout { grid-template-columns: 1fr; } .phone-preview { position: static; } }
@media (max-width: 650px) { .banner-grid, .post-grid, .form-grid, .builder-meta, .block-fields { grid-template-columns: 1fr; } }
</style>
