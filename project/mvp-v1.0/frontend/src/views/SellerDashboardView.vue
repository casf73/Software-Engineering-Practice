<template>
  <div class="seller-content">
      <PageHeader :title="sectionMeta[activeSection].title" :description="sectionMeta[activeSection].description">
        <template #actions><el-button @click="refresh">刷新数据</el-button><el-button @click="logout">退出登录</el-button></template>
      </PageHeader>

      <div v-if="loading" class="loading-panel"><el-skeleton :rows="8" animated /></div>
      <template v-else>
        <div v-if="activeSection === 'overview'" class="dashboard-summary">
          <AppCard class="summary-card"><span class="summary-label">当前商品</span><strong>{{ selectedProduct ? selectedProduct.name : '暂无商品' }}</strong><small>{{ selectedProduct ? productLabel(selectedProduct.status) : '发布后买家即可查看' }}</small></AppCard>
          <AppCard class="summary-card"><span class="summary-label">商品总数</span><strong>{{ productTotal }}<small class="summary-unit"> 件</small></strong><small>支持多商品并行在售与管理</small></AppCard>
          <AppCard class="summary-card"><span class="summary-label">当前库存</span><strong>{{ selectedProduct ? selectedProduct.stock : 0 }}<small class="summary-unit"> 件</small></strong><small>{{ selectedProduct ? '售罄后自动下架，补货可重新上架' : '请先发布或选择商品' }}</small></AppCard>
        </div>
        <el-card v-if="activeSection === 'overview'" shadow="never" class="overview-actions">
          <template #header>快捷操作</template>
          <el-button type="primary" @click="activeSection = 'product'">商品管理</el-button>
          <el-button @click="router.push({ name: 'seller-orders' })">订单管理</el-button>
        </el-card>

      <SellerCustomers v-if="activeSection === 'customers'" />
      <SellerCategories v-if="activeSection === 'categories'" @changed="loadCategories" />
       <el-alert v-if="activeSection === 'product' && !selectedProduct" class="custom-hint" type="info" :closable="false" show-icon
              title="在线定制设置" description="在下方商品列表点「选择商品」，为该商品启用在线定制并配置买家可选择的模板、图案和配色。" />
      <AppCard v-if="['product', 'overview'].includes(activeSection)">
        <template #header><div class="section-title"><h2>商品列表</h2><el-button type="primary" @click="openProductDialog(true)">发布新商品</el-button></div></template>
        <form class="catalog-filters" @submit.prevent="productPage = 0; refresh()"><el-input v-model="productSearch" placeholder="搜索商品" maxlength="100" clearable/><el-button native-type="submit">搜索</el-button><el-button @click="productSearch = ''; productPage = 0; refresh()">重置</el-button></form>
        <el-table :data="productRows" stripe><el-table-column prop="id" label="编号" width="80"/><el-table-column prop="name" label="商品" min-width="120"/><el-table-column prop="categoryName" label="分类"/><el-table-column prop="stock" label="库存" width="90"/><el-table-column label="状态" width="100"><template #default="s"><StatusBadge kind="product" :status="s.row.status" /></template></el-table-column><el-table-column label="在线定制" width="100"><template #default="s"><el-tag v-if="s.row.customizable" size="small" type="success" effect="plain">已启用</el-tag><span v-else class="muted-text">未启用</span></template></el-table-column><el-table-column label="操作"><template #default="s"><el-button link type="primary" :disabled="selectedProductId === s.row.id" @click="chooseProduct(s.row.id)">{{ selectedProductId === s.row.id ? '已选择' : '选择商品' }}</el-button></template></el-table-column></el-table>
        <div class="pager"><el-button :disabled="productPage === 0" @click="productPage--; refresh()">上一页</el-button><span>共 {{ productTotal }} 件 · 第 {{ productPage + 1 }} 页</span><el-button :disabled="(productPage + 1) * 20 >= productTotal" @click="productPage++; refresh()">下一页</el-button></div>
      </AppCard>
      <AppCard v-if="activeSection === 'product' && selectedProduct">
        <SellerCustomization :key="selectedProduct.id" :product-id="selectedProduct.id" />
      </AppCard>
      <AppCard v-if="activeSection === 'product'" class="seller-product-card">
        <template #header>
          <div class="section-title"><h2>{{ selectedProduct ? '选中商品' : '发布商品' }}</h2><StatusBadge v-if="selectedProduct" kind="product" :status="selectedProduct.status" /></div>
        </template>
        <div v-if="selectedProduct" class="seller-product-content">
          <ProductGallery class="seller-product-image" :images="selectedProduct.images" :alt="selectedProduct.name" />
          <div class="seller-product-info"><div class="product-title-row"><h3>{{ selectedProduct.name }}</h3><div class="product-price"><small>¥</small>{{ formatPrice(selectedProduct.price) }}</div></div><p>库存：{{ selectedProduct.stock }} · {{ selectedProduct.categoryName || '未分类' }}</p><div class="rich-description" v-html="safeDescription(selectedProduct.description)" /><small>发布时间：{{ formatDate(selectedProduct.createdAt) }}</small></div>
          <div class="seller-product-actions">
            <el-button v-if="selectedProduct.status === 'DELISTED'" :disabled="selectedProduct.stock <= 0" type="primary" @click="relistProduct">重新上架</el-button>
            <el-button @click="openProductDialog(false)">编辑商品</el-button>
            <el-button @click="router.push({ name: 'seller-agent-products', query: { product: selectedProductId } })">商品智能体信息</el-button>
            <el-button v-if="selectedProduct.status === 'ON_SALE'" type="danger" plain @click="delistDialogVisible = true">商品下架</el-button>
          </div>
        </div>
        <div v-else class="publish-empty"><EmptyState title="暂无上架商品" description="支持同时发布多个商品，上架后买家即可浏览并加入购物车下单。"><el-button type="primary" @click="openProductDialog(true)">发布商品</el-button></EmptyState></div>
      </AppCard>

      <AppCard v-if="activeSection === 'account'">
        <template #header><h2>修改密码</h2></template>
        <el-form ref="passwordFormRef" class="account-form" :model="passwordForm" :rules="passwordRules" label-position="top" @submit.prevent="changePassword">
          <el-form-item label="当前密码" prop="currentPassword"><el-input v-model="passwordForm.currentPassword" type="password" show-password autocomplete="current-password" maxlength="128" /></el-form-item>
          <el-form-item label="新密码" prop="newPassword"><el-input v-model="passwordForm.newPassword" type="password" show-password autocomplete="new-password" maxlength="128" placeholder="请输入至少 8 位新密码" /></el-form-item>
          <el-form-item label="确认新密码" prop="confirmation"><el-input v-model="passwordForm.confirmation" type="password" show-password autocomplete="new-password" maxlength="128" @keyup.enter="changePassword" /></el-form-item>
          <p class="field-hint">修改成功后所有已登录会话失效，请使用新密码重新登录。</p>
          <el-button type="primary" :loading="changingPassword" @click="changePassword">保存新密码</el-button>
        </el-form>
      </AppCard>
      </template>
  </div>

  <AppDialog v-model="productDialogVisible" :title="editingProductId ? '编辑商品' : '发布商品'" width="600px">
    <template #title>{{ editingProductId ? '编辑商品' : '发布商品' }}</template>
    <el-form ref="productFormRef" :model="productForm" :rules="productRules" label-position="top">
      <el-form-item label="商品名称" prop="name"><el-input v-model="productForm.name" maxlength="80" show-word-limit placeholder="例如：机械键盘" /></el-form-item>
      <el-form-item label="商品价格（元）" prop="price"><el-input v-model="productForm.price" placeholder="请输入价格，最多两位小数"><template #prefix>¥</template></el-input></el-form-item>
      <el-form-item label="库存数量"><el-input v-model="productForm.stock" type="number" min="0" max="1000000" step="1" /></el-form-item>
      <el-form-item label="商品分类"><select v-model="productForm.categoryId" class="native-select"><option value="">未分类</option><option v-for="c in categoryOptions" :key="c.id" :value="c.id">{{ c.label }}</option></select></el-form-item>
      <el-form-item label="商品描述"><RichDescriptionEditor ref="descriptionEditor" v-model="productForm.description" /></el-form-item>
      <el-form-item label="商品图片（选填）">
        <div class="image-editor">
          <input ref="imageInputRef" class="visually-hidden" type="file" accept="image/jpeg,image/png" multiple @change="onImageChange">
          <el-button :disabled="imageRows.length >= 9" @click="imageInputRef?.click()">选择图片</el-button>
          <div v-if="imageRows.length" class="image-preview-grid">
            <div v-for="(image, index) in imageRows" :key="image.key" class="image-preview-item">
              <img :src="image.url" :alt="'商品图片 ' + (index + 1)">
              <el-button size="small" :loading="uploadingDescriptionImage" @click="insertDescriptionImage(index)">插入描述</el-button>
              <button type="button" :aria-label="'移除第 ' + (index + 1) + ' 张图片'" @click="removeImage(index)">×</button>
            </div>
          </div>
          <small class="field-hint">最多 9 张 JPG/PNG，每张不超过 5 MB；可以插入描述中。</small>
        </div>
      </el-form-item>
    </el-form>
    <template #footer><el-button @click="closeProductDialog">取消</el-button><el-button type="primary" :loading="savingProduct" @click="saveProduct">保存商品</el-button></template>
  </AppDialog>

  <AppDialog v-model="delistDialogVisible" title="确认商品下架" width="460px">
    <p class="dialog-lead">下架后买家将无法购买该商品。你之后可以随时补货并重新上架。</p>
    <template #footer><el-button @click="delistDialogVisible = false">暂不下架</el-button><el-button type="danger" :loading="delisting" @click="delistProduct">确认下架</el-button></template>
  </AppDialog>
</template>

<script setup>
import SellerCustomization from "../components/SellerCustomization.vue"
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import SellerCustomers from '../components/SellerCustomers.vue'
import SellerCategories from '../components/SellerCategories.vue'
import RichDescriptionEditor from '../components/common/RichDescriptionEditor.vue'
import { safeDescription } from '../utils/richText'
import AppCard from '../components/common/AppCard.vue'
import AppDialog from '../components/common/AppDialog.vue'
import EmptyState from '../components/common/EmptyState.vue'
import PageHeader from '../components/common/PageHeader.vue'
import ProductGallery from '../components/common/ProductGallery.vue'
import StatusBadge from '../components/common/StatusBadge.vue'
import { apiErrorMessage } from '../api/http'
import { sellerApi } from '../api/sellerApi'
import { formatDate, formatPrice } from '../utils/format'
import { productLabel } from '../utils/status'

const router = useRouter()
const activeSection = defineModel('activeSection', { type: String, required: true })
const sectionMeta = {
  overview: { title: '概览', description: '查看当前商品状态与管理快捷入口。' },
  product: { title: '商品管理', description: '发布、编辑或上下架商品。' },
  customers: { title: '客户管理', description: '查看注册客户基本信息。' },
  categories: { title: '分类管理', description: '维护一级和二级商品分类。' },
  account: { title: '账号管理', description: '修改卖家登录密码。' },
}
const productRows = ref([]), productTotal = ref(0), productPage = ref(0), productSearch = ref(''), selectedProductId = ref(null), editingProductId = ref(null)
const selectedProduct = computed(() => productRows.value.find(x => x.id === selectedProductId.value) || null)
const categories = ref([]), descriptionEditor = ref(), uploadingDescriptionImage = ref(false)
const categoryOptions = computed(() => categories.value.filter(c => !c.parentId).flatMap(c => [{ ...c, label: c.name }, ...categories.value.filter(x => x.parentId === c.id).map(x => ({ ...x, label: c.name + ' / ' + x.name }))]))
async function loadCategories() { try { categories.value = (await sellerApi.categories()).data } catch(e) { ElMessage.error(apiErrorMessage(e)) } }
function chooseProduct(id) { selectedProductId.value = id }
async function relistProduct() { try { await sellerApi.relistProduct(selectedProductId.value); ElMessage.success('商品已上架'); await refresh() } catch(e) { ElMessage.error(apiErrorMessage(e)) } }
async function insertDescriptionImage(index) {
  if(uploadingDescriptionImage.value)return
  uploadingDescriptionImage.value = true
  try { const image = imageRows.value[index]; if(image.file){const url = (await sellerApi.uploadImage(image.file)).data.url; URL.revokeObjectURL(image.url); image.url = url; image.file = null;} descriptionEditor.value?.insertImage(image.url) }
  catch(e) { ElMessage.error(apiErrorMessage(e)) } finally { uploadingDescriptionImage.value = false }
}
const loading = ref(true)
const productDialogVisible = ref(false)
const delistDialogVisible = ref(false)
const savingProduct = ref(false)
const delisting = ref(false)
const productFormRef = ref()
const productForm = reactive({ name: '', price: '', description: '', stock: 1, categoryId: '' })
const productRules = {
  name: [{ required: true, message: '请输入商品名称', trigger: 'blur' }],
  price: [{ required: true, message: '请输入商品价格', trigger: 'blur' }, { pattern: /^(?:0|[1-9]\d*)(?:\.\d{1,2})?$/, message: '请输入最多两位小数的价格', trigger: 'blur' }],
}
const imageRows = ref([])
const imageInputRef = ref()
const passwordFormRef = ref()
const changingPassword = ref(false)
const passwordForm = reactive({ currentPassword: '', newPassword: '', confirmation: '' })
const passwordRules = {
  currentPassword: [{ required: true, message: '请输入当前密码', trigger: 'blur' }],
  newPassword: [{ required: true, message: '请输入新密码', trigger: 'blur' }, { min: 8, max: 128, message: '新密码须为 8 至 128 位', trigger: 'blur' }],
  confirmation: [{ required: true, message: '请再次输入新密码', trigger: 'blur' }, {
    validator: (_rule, value, callback) => callback(value === passwordForm.newPassword ? undefined : new Error('两次输入的新密码不一致')),
    trigger: 'blur',
  }],
}

async function changePassword() {
  if (changingPassword.value) return
  const valid = await passwordFormRef.value?.validate().catch(() => false)
  if (!valid) return
  changingPassword.value = true
  try {
    await sellerApi.changePassword({ currentPassword: passwordForm.currentPassword, newPassword: passwordForm.newPassword })
    Object.assign(passwordForm, { currentPassword: '', newPassword: '', confirmation: '' })
    ElMessage.success('密码已修改，请重新登录')
    router.replace('/seller/login')
  } catch (error) {
    if ([401, 403].includes(error.response?.status)) router.replace('/seller/login')
    ElMessage.error(apiErrorMessage(error, '修改密码失败'))
  } finally { changingPassword.value = false }
}

async function refresh() {
  loading.value = true
  try {
    const { data } = await sellerApi.products({ q: productSearch.value, page: productPage.value, size: 20 })
    productRows.value = data.items; productTotal.value = data.total
    if (!data.items.some(x => x.id === selectedProductId.value)) selectedProductId.value = data.items[0]?.id || null
  }
  catch (error) {
    if ([401, 403].includes(error.response?.status)) router.replace('/seller/login')
    else ElMessage.error(apiErrorMessage(error, '无法加载工作台'))
  } finally { loading.value = false }
}
function openProductDialog(create = false) {
  const current = create ? null : selectedProduct.value
  editingProductId.value = current?.id || null
  loadCategories()
  Object.assign(productForm, { name: current?.name || '', price: current?.price ? String(current.price) : '', description: current?.description || '', stock: current?.stock ?? 1, categoryId: current?.categoryId || '' })
  releaseTemporaryPreviews()
  imageRows.value = (current?.images || []).slice(0, 9).map((url) => ({ key: url, url, file: null }))
  productDialogVisible.value = true
}
function onImageChange(event) {
  const files = Array.from(event.target.files || [])
  const remaining = 9 - imageRows.value.length
  if (files.length > remaining) ElMessage.warning('商品图片最多上传 9 张')
  for (const file of files.slice(0, remaining)) {
    if (!['image/jpeg', 'image/png'].includes(file.type)) { ElMessage.warning('只支持 JPG 或 PNG 图片'); continue }
    if (file.size > 5 * 1024 * 1024) { ElMessage.warning('单张图片不能超过 5 MB'); continue }
    const url = URL.createObjectURL(file)
    imageRows.value.push({ key: url, url, file })
  }
  event.target.value = ''
}
function removeImage(index) {
  const [removed] = imageRows.value.splice(index, 1)
  if (removed?.file) URL.revokeObjectURL(removed.url)
}
function releaseTemporaryPreviews() {
  imageRows.value.forEach((image) => { if (image.file) URL.revokeObjectURL(image.url) })
}
function closeProductDialog() {
  productDialogVisible.value = false
  releaseTemporaryPreviews()
  imageRows.value = []
}
async function saveProduct() {
  const valid = await productFormRef.value?.validate().catch(() => false)
  if (!valid) return
  const price = Number(productForm.price)
  if (!Number.isFinite(price) || price <= 0) { ElMessage.warning('商品价格必须大于 0'); return }
  const stock = Number(productForm.stock)
  if(!Number.isInteger(stock) || stock < 0 || stock > 1000000 || String(productForm.stock).trim() === '') { ElMessage.warning('库存须为 0～1000000 的整数'); return }
  if(uploadingDescriptionImage.value) { ElMessage.warning('请等待图片上传完成'); return }
  savingProduct.value = true
  try {
    const images = await Promise.all(imageRows.value.map(async (image) => {
      if (!image.file) return image.url
      return (await sellerApi.uploadImage(image.file)).data.url
    }))
    const payload = { name: productForm.name.trim(), price, description: productForm.description.trim(), images, stock, categoryId: productForm.categoryId || null }
    const response = editingProductId.value ? await sellerApi.updateProduct(editingProductId.value, payload) : await sellerApi.createProduct(payload)
    selectedProductId.value = response.data.id
    if(!editingProductId.value) { productPage.value = 0; productSearch.value = '' }
    ElMessage.success('商品信息已保存')
    productDialogVisible.value = false
    releaseTemporaryPreviews()
    imageRows.value = []
    await refresh()
  } catch (error) { ElMessage.error(apiErrorMessage(error, '保存商品失败')) }
  finally { savingProduct.value = false }
}
async function delistProduct() {
  delisting.value = true
  try { await sellerApi.delistProduct(selectedProductId.value); delistDialogVisible.value = false; ElMessage.success('商品已下架'); await refresh() }
  catch (error) { ElMessage.error(apiErrorMessage(error, '下架失败')) }
  finally { delisting.value = false }
}
async function logout() {
  try { await sellerApi.logout() } catch { /* 登录会话可能已经超时 */ }
  router.replace('/seller/login')
}
onMounted(async () => { await refresh(); await loadCategories() })
</script>
