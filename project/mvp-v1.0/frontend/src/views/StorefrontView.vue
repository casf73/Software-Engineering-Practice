<template>
  <div class="content-width">
    <template v-if="!showDetail">
      <PageHeader
        title="商品"
        description="浏览、搜索商品，提交购买意向，或选择可定制商品设计专属礼品。"
      >
        <template #actions><el-button @click="openQueryDialog()">口令码查询</el-button></template>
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

        <AppCard class="intent-card">
          <template #header>
            <div class="card-heading-copy">
              <h2>{{ product.status === 'ON_SALE' ? '提交购买意向' : productLabel(product.status) }}</h2>
            </div>
          </template>
          <el-alert v-if="product.status !== 'ON_SALE'" :title="product.status === 'MANUALLY_FROZEN' ? '商品已手动冻结' : '商品交易中'" description="暂不接收新的购买意向。仍在排队的买家可以查询、修改联系信息或撤销意向。" type="info" :closable="false" show-icon />
          <template v-else-if="!customerSession.customer">
            <el-alert title="请先登录客户账号" description="商品可以免登录浏览，提交购买意向需要先登录或注册客户账号。" type="info" :closable="false" show-icon />
            <el-button type="primary" size="large" class="full-button" @click="goToCustomerLogin">登录 / 注册后提交</el-button>
          </template>
          <template v-else>
            <p class="form-intro">确认联系信息和交易地点，提交后保存到我的购买记录。</p>
            <el-form ref="intentFormRef" :model="intentForm" :rules="intentRules" label-position="top" @submit.prevent="submitIntent">
              <el-form-item label="姓名" prop="name"><el-input v-model="intentForm.name" placeholder="请输入姓名" size="large" autocomplete="name" /></el-form-item>
              <el-form-item label="联系电话" prop="phone"><el-input v-model="intentForm.phone" placeholder="请输入联系电话" size="large" autocomplete="tel" /></el-form-item>
              <el-form-item label="交易地点" prop="meetingLocation"><el-input v-model="intentForm.meetingLocation" maxlength="200" placeholder="本次交易地点，默认使用注册时填写的地点" /></el-form-item>
              <el-button type="primary" size="large" class="full-button" :loading="submitting" @click="submitIntent">提交购买意向</el-button>
            </el-form>
            <p class="privacy-note">已登录：{{ customerSession.customer.username }}。可在 <RouterLink to="/customer/account">我的购买</RouterLink> 查看记录。</p>
          </template>
        </AppCard>
      </div>

      <el-alert v-if="product" class="store-guidance" title="排队说明" description="商品可免登录浏览；买家登录客户账号后提交意向，系统按有效提交时间排序；卖家开启交易并登记结果。" type="info" :closable="false" show-icon />
    </template>
  </div>

  <AppDialog v-model="queryDialogVisible" title="口令码查询" width="520px">
    <p class="dialog-lead">输入提交意向后获得的口令码，查询排队位置和处理状态。</p>
    <el-input v-model="queryCode" size="large" placeholder="请输入口令码" clearable :disabled="querying || savingContact" @input="queryResult = null; editingContact = false; resolvedCode = ''" @keyup.enter="queryIntent" />
    <div v-if="queryResult" class="query-result">
      <div class="result-header"><strong>{{ queryResult.name }}</strong><StatusBadge :status="queryResult.status" /></div>
      <div class="result-grid">
        <div><small>联系电话</small><strong>{{ queryResult.phone }}</strong></div>
        <div><small>意向状态</small><strong>{{ intentLabel(queryResult.status) }}</strong></div>
        <div><small>当前排位</small><strong>{{ queryResult.position ? '第 ' + queryResult.position + ' 位' : '—' }}</strong></div>
        <div><small>商品状态</small><strong>{{ productLabel(queryResult.productStatus) }}</strong></div>
      </div>
      <p v-if="queryResult.status === 'WAITING' && queryResult.productStatus === 'IN_TRADE'" class="inline-hint">你尚未进入交易，可以修改联系信息或撤销；交易中的买家不能修改或撤销。</p>
    </div>
    <el-form v-if="editingContact && queryResult?.status === 'WAITING'" ref="contactFormRef" :model="contactForm" :rules="intentRules" label-position="top" @submit.prevent="saveContact">
      <el-form-item label="姓名" prop="name"><el-input v-model="contactForm.name" maxlength="80" autocomplete="name" /></el-form-item>
      <el-form-item label="联系电话" prop="phone"><el-input v-model="contactForm.phone" maxlength="30" autocomplete="tel" /></el-form-item>
      <p class="field-hint">保存后保留原口令码和当前排位。</p>
      <el-button type="primary" :loading="savingContact" @click="saveContact">保存联系信息</el-button>
      <el-button :disabled="savingContact" @click="editingContact = false">取消修改</el-button>
    </el-form>
    <template #footer>
      <el-button :disabled="savingContact" @click="queryDialogVisible = false">关闭</el-button>
      <el-button type="primary" :loading="querying" @click="queryIntent">查询</el-button>
      <el-button v-if="queryResult?.status === 'WAITING' && !editingContact" :disabled="querying" @click="openContactEditor">修改联系信息</el-button>
      <el-button v-if="queryResult?.status === 'WAITING'" :disabled="querying || savingContact" type="danger" plain @click="cancelDialogVisible = true">撤销意向</el-button>
    </template>
  </AppDialog>

  <AppDialog v-model="issueDialogVisible" title="意向已提交" width="460px">
    <el-result icon="success" title="提交成功" sub-title="请保存口令码，关闭后不会再次显示。" />
    <div class="passcode-box"><span>{{ issuedPasscode }}</span><el-button text type="primary" @click="copyPasscode">复制</el-button></div>
    <template #footer><el-button type="primary" @click="issueDialogVisible = false; openQueryDialog(issuedPasscode)">查看排队状态</el-button></template>
  </AppDialog>

  <AppDialog v-model="cancelDialogVisible" title="确认撤销意向" width="440px">
    <p class="dialog-lead">撤销后会退出队列，口令码立即失效，后续买家的位置会向前移动。你确定继续吗？</p>
    <template #footer>
      <el-button @click="cancelDialogVisible = false">再想想</el-button>
      <el-button type="danger" :loading="cancelling" @click="cancelIntent">确认撤销</el-button>
    </template>
  </AppDialog>
</template>

<script setup>
import ProductCommerce from "../components/ProductCommerce.vue"
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { customerApi } from '../api/customerApi'
import { customerSession, loadCustomerSession, clearCustomerSession } from '../stores/customerSession'
import { ElMessage } from 'element-plus'
import AppCard from '../components/common/AppCard.vue'
import AppDialog from '../components/common/AppDialog.vue'
import EmptyState from '../components/common/EmptyState.vue'
import PageHeader from '../components/common/PageHeader.vue'
import ProductGallery from '../components/common/ProductGallery.vue'
import StatusBadge from '../components/common/StatusBadge.vue'
import { apiErrorMessage } from '../api/http'
import { publicApi } from '../api/publicApi'
import { catalogApi } from '../api/catalogApi'
import { safeDescription } from '../utils/richText'
import { formatPrice } from '../utils/format'
import { intentLabel, productLabel } from '../utils/status'

const route = useRoute()

const router = useRouter()
function goToCustomerLogin() {
  return router.push({ name: 'customer-login', query: { redirect: route.fullPath } })
}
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
const submitting = ref(false)
const querying = ref(false)
const cancelling = ref(false)
const intentFormRef = ref()
const intentForm = reactive({ name: '', phone: '', meetingLocation: '' })
function fillCustomerContact() {
  const customer = customerSession.customer
  Object.assign(intentForm, { name: customer?.username || '', phone: customer?.phone || '', meetingLocation: customer?.defaultLocation || '' })
}
watch(() => customerSession.customer, fillCustomerContact, { immediate: true })
const intentRules = {
  meetingLocation: [{ required: true, whitespace: true, max: 200, message: '请输入不超过 200 字的交易地点', trigger: 'blur' }],
  name: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
  phone: [{ required: true, message: '请输入联系电话', trigger: 'blur' }, { pattern: /^(?=.*[0-9])[0-9+() -]{6,30}$/, message: '请输入有效联系电话', trigger: 'blur' }],
}
const queryDialogVisible = ref(false)
const issueDialogVisible = ref(false)
const cancelDialogVisible = ref(false)
const queryCode = ref('')
const queryResult = ref(null)
const issuedPasscode = ref('')
const resolvedCode = ref('')
const editingContact = ref(false)
const savingContact = ref(false)
const contactFormRef = ref()
const contactForm = reactive({ name: '', phone: '' })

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

async function submitIntent() {
  if (!customerSession.customer) {
    ElMessage.warning('请先登录客户账号')
    await goToCustomerLogin()
    return
  }
  if (submitting.value || !intentFormRef.value || product.value?.status !== 'ON_SALE') return
  const valid = await intentFormRef.value.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    const body = { name: intentForm.name.trim(), phone: intentForm.phone.trim() }
    const { data } = await customerApi.submitIntent(product.value.id, { ...body, meetingLocation: intentForm.meetingLocation.trim() })
    issuedPasscode.value = data.passcode
    issueDialogVisible.value = true
    fillCustomerContact()
  } catch (error) {
    if (error.response?.status === 401) {
      clearCustomerSession()
      ElMessage.warning('客户登录已失效，请重新登录')
      await goToCustomerLogin()
    } else ElMessage.error(apiErrorMessage(error, '提交失败'))
  }
  finally { submitting.value = false }
}

function openQueryDialog(code = '') {
  queryCode.value = code
  resolvedCode.value = ''
  editingContact.value = false
  queryResult.value = null
  queryDialogVisible.value = true
  if (code) queryIntent()
}

async function queryIntent() {
  if (!queryCode.value.trim()) { ElMessage.warning('请先输入口令码'); return }
  querying.value = true
  editingContact.value = false
  const code = queryCode.value.trim()
  try {
    const { data } = await publicApi.getIntent(code)
    resolvedCode.value = code
    queryResult.value = data
  } catch (error) {
    queryResult.value = null
    ElMessage.error(apiErrorMessage(error, '口令码无效或已失效'))
  } finally { querying.value = false }
}

function openContactEditor() {
  if (!resolvedCode.value || queryResult.value?.status !== 'WAITING') return
  Object.assign(contactForm, { name: queryResult.value.name, phone: queryResult.value.phone })
  editingContact.value = true
}

async function saveContact() {
  const code = resolvedCode.value
  if (!code || savingContact.value || queryResult.value?.status !== 'WAITING') return
  const valid = await contactFormRef.value?.validate().catch(() => false)
  if (!valid) return
  savingContact.value = true
  try {
    const { data } = await publicApi.updateIntent(code, { name: contactForm.name.trim(), phone: contactForm.phone.trim() })
    queryResult.value = data
    editingContact.value = false
    ElMessage.success('联系信息已更新，口令码和排位保持不变')
  } catch (error) {
    ElMessage.error(apiErrorMessage(error, '修改失败'))
    if ([404, 409].includes(error.response?.status)) await queryIntent()
  } finally { savingContact.value = false }
}

async function cancelIntent() {
  if (!resolvedCode.value) return
  cancelling.value = true
  try {
    await publicApi.cancelIntent(resolvedCode.value)
    cancelDialogVisible.value = false
    queryDialogVisible.value = false
    queryResult.value = null
    queryCode.value = ''
    ElMessage.success('意向已撤销，口令码已失效')
  } catch (error) { ElMessage.error(apiErrorMessage(error, '撤销失败')) }
  finally { cancelling.value = false }
}

async function copyPasscode() {
  try {
    await navigator.clipboard.writeText(issuedPasscode.value)
    ElMessage.success('口令码已复制')
  } catch { ElMessage.warning('复制失败，请手动保存口令码') }
}

onMounted(async () => {
  await loadCustomerSession(true).catch(() => {})
  if (typeof route.query.passcode === 'string') openQueryDialog(route.query.passcode)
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
