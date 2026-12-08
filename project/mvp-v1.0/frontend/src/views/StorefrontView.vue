<template>
  <div class="content-width">
    <template v-if="!showDetail">
      <PageHeader
        title="商品"
        description="浏览、搜索商品，加入购物车，或选择可定制商品设计专属礼品。"
      >
      </PageHeader>

      <form class="catalog-filters" @submit.prevent="submitSearch()">
        <div class="search-field" @focusin="openSearchHints" @focusout="closeSearchHintsOnExit"
          @keydown.esc.prevent="searchHintsOpen = false">
          <el-input v-model="search" placeholder="搜索商品名称或描述" maxlength="100" clearable
            autocomplete="off" aria-label="搜索商品" @click="openSearchHints"
            :aria-controls="searchHintsOpen ? 'product-search-hints' : undefined" />
          <div v-if="searchHintsOpen" id="product-search-hints" class="search-hints" role="region" aria-label="商品搜索建议">
            <section aria-labelledby="search-history-title">
              <div class="search-hints-heading">
                <strong id="search-history-title">历史搜索</strong>
                <button v-if="searchHistory.length" class="search-clear" type="button"
                  @mousedown.prevent @click="clearSearchHistory">清空</button>
              </div>
              <p v-if="!searchHistory.length" class="search-hints-empty">暂无搜索记录</p>
              <ul v-else>
                <li v-for="keyword in searchHistory" :key="keyword">
                  <button type="button" @click="submitSearch(keyword)">{{ keyword }}</button>
                </li>
              </ul>
            </section>
            <section aria-labelledby="hot-search-title">
              <strong id="hot-search-title">搜索热点</strong>
              <p v-if="!hotKeywords.length" class="search-hints-empty">{{ hotSearchLoading ? '正在加载…' : '暂时无法加载热点' }}</p>
              <ol v-else>
                <li v-for="(keyword, index) in hotKeywords" :key="keyword">
                  <button type="button" @click="submitSearch(keyword)">
                    <span class="search-rank">{{ index + 1 }}</span>{{ keyword }}
                  </button>
                </li>
              </ol>
            </section>
          </div>
        </div>
        <select v-model="categoryId" class="native-select" aria-label="商品分类" @change="page = 0; loadProduct()"><option value="">全部分类</option><option v-for="c in categoryOptions" :key="c.id" :value="c.id">{{ c.label }}</option></select>
        <el-button native-type="submit" type="primary">搜索</el-button><el-button @click="resetSearch">重置</el-button>
      </form>
      <div class="customization-entry">
        <div><strong>在线定制专区</strong><p>选择标有「可定制」的商品，在详情页点击「开始定制」。</p></div>
        <RouterLink to="/customization">查看可定制商品</RouterLink>
      </div>
      <AppCard>
        <template #header><h2 class="catalog-title">商品列表</h2></template>
        <el-skeleton v-if="loading" :rows="6" animated />
        <EmptyState v-else-if="!items.length"
          :title="appliedSearch ? '没有找到匹配商品' : '暂无在售商品'"
          :description="appliedSearch ? '试试其他关键词，或调整商品分类。' : '卖家上架商品后会显示在这里。'" />
        <template v-else>
          <div class="catalog-grid">
            <RouterLink v-for="item in items" :key="item.id" class="catalog-item"
              :to="{ name: 'storefront', query: { product: item.id } }">
              <img v-if="item.images?.length" :src="item.images[0]" :alt="item.name">
              <span v-else class="catalog-no-image">暂无图片</span>
              <strong>{{ item.name }} <el-tag v-if="item.customizable" size="small" effect="plain">可定制</el-tag></strong>
              <span>¥{{ formatPrice(item.price) }} · 库存 {{ item.stock }}</span>
              <small>{{ item.categoryName || '未分类' }} · {{ productLabel(item.status) }}</small>
            </RouterLink>
          </div>
          <div v-if="total > 12" class="pager">
            <el-button :disabled="page === 0" @click="page--; loadProduct()">上一页</el-button>
            <span>共 {{ total }} 件 · 第 {{ page + 1 }} 页</span>
            <el-button :disabled="(page + 1) * 12 >= total" @click="page++; loadProduct()">下一页</el-button>
          </div>
        </template>
      </AppCard>
    </template>

    <template v-else>
      <nav class="store-breadcrumb" aria-label="当前位置">
        <RouterLink :to="{ name: 'storefront' }">商品列表</RouterLink>
        <span v-if="product"> / {{ product.name }}</span>
      </nav>
      <div v-if="detailLoading" class="loading-panel"><el-skeleton :rows="6" animated /></div>
      <el-alert v-else-if="detailError" :title="detailError" type="error" :closable="false" show-icon />
      <div v-else-if="product" class="store-layout">
        <AppCard class="product-card">
          <ProductGallery :images="product.images" :alt="product.name">
            <template #overlay>
              <div class="image-topline">
                <StatusBadge kind="product" :status="product.status" />
              </div>
            </template>
          </ProductGallery>
          <div class="product-copy">
            <div class="product-title-row">
              <h2>{{ product.name }}</h2>
              <div class="product-price"><small>¥</small>{{ formatPrice(product.price) }}</div>
            </div>
            <p>
              库存 {{ product.stock }} · {{ product.categoryName || '未分类' }}
              <el-tag v-if="product.customizable" size="small" effect="plain">可定制</el-tag>
            </p>
            <div class="rich-description" v-html="safeDescription(product.description)" />
            <ProductCommerce :key="product.id" :product="product" />
          </div>
        </AppCard>

      </div>
    </template>
  </div>

</template>

<script setup>
import ProductCommerce from "../components/ProductCommerce.vue"
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { customerSession, loadCustomerSession } from '../stores/customerSession'
import { ElMessage } from 'element-plus'
import AppCard from '../components/common/AppCard.vue'
import EmptyState from '../components/common/EmptyState.vue'
import PageHeader from '../components/common/PageHeader.vue'
import ProductGallery from '../components/common/ProductGallery.vue'
import StatusBadge from '../components/common/StatusBadge.vue'
import { apiErrorMessage } from '../api/http'
import { catalogApi } from '../api/catalogApi'
import { safeDescription } from '../utils/richText'
import { formatPrice } from '../utils/format'
import { productLabel } from '../utils/status'

const route = useRoute()

const router = useRouter()
const product = ref(null)
const showDetail = computed(() => route.query.product !== undefined)
const detailLoading = ref(false)
const detailError = ref('')

watch(() => route.query.product, async (id, _previousId, onCleanup) => {
  product.value = null
  detailError.value = ''
  detailLoading.value = false
  if (id === undefined) return
  if (typeof id !== 'string' || !/^[1-9]\d*$/.test(id)) {
    detailError.value = '商品编号无效'
    return
  }

  let current = true
  onCleanup(() => { current = false })
  detailLoading.value = true
  try {
    const { data } = await catalogApi.product(id)
    if (current) product.value = data
  } catch (error) {
    if (current) detailError.value = apiErrorMessage(error, '商品暂不可查看')
  } finally {
    if (current) detailLoading.value = false
  }
}, { immediate: true })
const items = ref([]), total = ref(0), page = ref(0), search = ref(''), categoryId = ref(''), categories = ref([])
const appliedSearch = ref('')
const searchHintsOpen = ref(false)
const searchHistory = ref([])
const hotKeywords = ref([])
const hotSearchLoading = ref(false)
const historyKey = computed(() => `storefront-search-history:${customerSession.customer?.id ?? 'guest'}`)
let catalogVersion = 0

watch(historyKey, key => {
  try {
    const saved = JSON.parse(localStorage.getItem(key) || '[]')
    searchHistory.value = Array.isArray(saved) ? saved.filter(term => typeof term === 'string').slice(0, 8) : []
  } catch { searchHistory.value = [] }
}, { immediate: true })

function saveSearchHistory() {
  try { localStorage.setItem(historyKey.value, JSON.stringify(searchHistory.value)) }
  catch { /* 存储不可用时仍可在当前页面使用历史 */ }
}

function clearSearchHistory() {
  searchHistory.value = []
  saveSearchHistory()
}

async function openSearchHints() {
  if (searchHintsOpen.value) return
  searchHintsOpen.value = true
  if (hotSearchLoading.value) return
  hotSearchLoading.value = true
  try { hotKeywords.value = (await catalogApi.hotSearches()).data }
  catch { /* 保留已有热点，搜索仍可使用 */ }
  finally { hotSearchLoading.value = false }
}

function closeSearchHintsOnExit(event) {
  if (!event.currentTarget.contains(event.relatedTarget)) searchHintsOpen.value = false
}

function submitSearch(value = search.value) {
  const keyword = value.trim()
  search.value = keyword
  appliedSearch.value = keyword
  searchHintsOpen.value = false
  page.value = 0
  if (keyword) {
    searchHistory.value = [keyword, ...searchHistory.value.filter(term => term.toLowerCase() !== keyword.toLowerCase())].slice(0, 8)
    saveSearchHistory()
  }
  return loadProduct(Boolean(keyword))
}

function resetSearch() {
  search.value = ''
  categoryId.value = ''
  return submitSearch()
}

const categoryOptions = computed(() => categories.value.filter(c => !c.parentId).flatMap(c => [{ ...c, label: c.name }, ...categories.value.filter(x => x.parentId === c.id).map(x => ({ ...x, label: c.name + ' / ' + x.name }))]))
const loading = ref(true)
async function loadProduct(recordSearch = false) {
  const version = ++catalogVersion
  const category = categoryId.value || undefined
  loading.value = true
  try {
    const { data } = await (recordSearch
      ? catalogApi.searchProducts(appliedSearch.value, category)
      : catalogApi.products({ q: appliedSearch.value, categoryId: category, page: page.value, size: 12 }))
    if (version !== catalogVersion) return
    items.value = data.items; total.value = data.total
  } catch (error) {
    if (version !== catalogVersion) return
    ElMessage.error(apiErrorMessage(error, '暂时无法加载商品'))
  } finally { if (version === catalogVersion) loading.value = false }
}

onMounted(async () => {
  await loadCustomerSession(true).catch(() => {})
})

async function loadCatalog() {
  await loadProduct()
  try { categories.value = (await catalogApi.categories()).data } catch (e) { ElMessage.error(apiErrorMessage(e, '分类加载失败')) }
}

watch(showDetail, isDetail => {
  if (!isDetail && loading.value) loadCatalog()
}, { immediate: true })
</script>

<style scoped>
.catalog-title { margin: 0; font-size: 20px; }
.catalog-item { text-decoration: none; color: inherit; }
.store-breadcrumb { margin-bottom: 16px; color: var(--el-text-color-secondary); }
.customization-entry { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 12px; border-block: 1px solid #e1e5ec; padding: 16px 0; margin-bottom: 20px; }
.customization-entry p { margin: 5px 0 0; color: #64748b; font-size: 14px; }
.search-field { flex: 1 1 260px; min-width: 0; position: relative; }
.search-field :deep(.el-input) { min-width: 0; }
.search-hints { position: absolute; top: calc(100% + 6px); inset-inline: 0; z-index: 10; padding: 12px; background: var(--el-bg-color); border: 1px solid var(--el-border-color-light); border-radius: 6px; box-shadow: var(--el-box-shadow-light); }
.search-hints section + section { margin-top: 10px; padding-top: 10px; border-top: 1px solid var(--el-border-color-lighter); }
.search-hints-heading { display: flex; justify-content: space-between; align-items: center; }
.search-hints ul, .search-hints ol { margin: 4px 0 0; padding: 0; list-style: none; }
.search-hints button { cursor: pointer; border: 0; border-radius: 4px; background: transparent; color: inherit; font: inherit; }
.search-hints li button { width: 100%; padding: 5px 8px; text-align: left; overflow-wrap: anywhere; }
.search-hints button:hover, .search-hints button:focus-visible { background: var(--el-fill-color-light); }
.search-hints .search-clear { padding: 3px 6px; color: var(--el-color-primary); }
.search-hints-empty { margin: 4px 8px; color: var(--el-text-color-secondary); }
.search-rank { display: inline-block; min-width: 1.5em; color: var(--el-color-primary); font-weight: 600; }
</style>
