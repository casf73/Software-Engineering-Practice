<template>
  <section :class="{ 'content-width': !seller }">
    <PageHeader :title="seller ? '售后管理' : '订单售后'"
      :description="seller ? '受理后与客户线下协商；退货或换货须先确认收到包裹。' : '一次为一件商品申请。提交后不能修改或撤销。'">
      <template #actions><el-button @click="router.push(seller ? '/seller/shop-orders' : '/customer/shop-orders')">返回订单</el-button></template>
    </PageHeader>
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <p v-if="loading">正在加载…</p>
    <template v-if="mayApply">
      <p v-if="!hasEligibleItems">该订单没有可申请售后的商品件数，可查看已有售后记录。</p>
      <el-button v-else type="primary" @click="showForm = !showForm" :disabled="busy || loading">{{ showForm ? '关闭申请表' : '申请售后' }}</el-button>
      <el-form v-if="showForm && hasEligibleItems" label-position="top" class="support-form" @submit.prevent="apply">
        <el-form-item label="售后商品（每次一件）">
          <select class="native-select" v-model="form.lineIndex">
            <option v-for="(line, index) in order.items" :key="index" :value="index" :disabled="remaining(line, index) <= 0">{{ line.name }} · 可申请 {{ remaining(line, index) }} 件</option>
          </select>
        </el-form-item>
        <el-form-item label="标题"><el-input v-model="form.title" maxlength="80" /></el-form-item>
        <el-form-item label="问题描述"><el-input v-model="form.description" type="textarea" maxlength="1000" show-word-limit /></el-form-item>
        <el-form-item label="图片（必传 1 至 3 张，每张不超过 1 MB）">
          <input ref="imageInput" type="file" multiple accept="image/png,image/jpeg,image/webp" @change="files = Array.from($event.target.files)" />
        </el-form-item>
        <el-button type="primary" native-type="submit" :loading="busy">提交申请</el-button>
      </el-form>
    </template>
    <p v-if="!loading && !rows.length">暂无售后记录</p>
    <AfterSalesDetails v-for="item in rows" :key="item.id" :item="item">
      <div v-if="seller" class="case-actions">
        <el-button v-if="item.status === 'SUBMITTED'" :disabled="busy" @click="handle(item, 'ACCEPT')">受理并线下协商</el-button>
        <template v-if="item.status === 'NEGOTIATING'">
          <el-button :disabled="busy" @click="handle(item, 'REQUIRE_RETURN')">等待退货包裹</el-button>
          <el-button :disabled="busy" @click="finish(item, 'REFUND')">仅退款</el-button>
        </template>
        <el-button v-if="item.status === 'WAITING_RETURN'" :disabled="busy" @click="handle(item, 'RECEIVE')">确认收到退货</el-button>
        <template v-if="item.status === 'RECEIVED'">
          <el-button :disabled="busy" @click="finish(item, 'RETURN_REFUND')">退货退款</el-button>
          <el-button :disabled="busy" @click="finish(item, 'EXCHANGE')">完成换货</el-button>
        </template>
      </div>
    </AfterSalesDetails>
    <div v-if="seller && total > 10" class="case-actions">
      <el-button :disabled="busy || loading || page === 0" @click="load(page - 1)">上一页</el-button>
      <span>第 {{ page + 1 }} 页</span>
      <el-button :disabled="busy || loading || (page + 1) * 10 >= total" @click="load(page + 1)">下一页</el-button>
    </div>
    <p class="support-notice">{{ seller ? '不设商家响应时限，也没有超时自动同意；退款金额按单件原价计算不可调整。' : '提交后由商家线下协商处理，结果可能为仅退款、退货退款或换货；不设签收后时限或超时自动同意。' }}</p>
  </section>
</template>
<script setup>
import { computed, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import PageHeader from '../components/common/PageHeader.vue'
import AfterSalesDetails from '../components/AfterSalesDetails.vue'
import { commerceApi } from '../api/commerceApi'
import { apiErrorMessage } from '../api/http'
import { resolutions } from '../utils/fulfillment'
import { formatPrice } from '../utils/format'
const props = defineProps({ seller: Boolean })
const route = useRoute()
const router = useRouter()
const order = ref(null)
const rows = ref([])
const page = ref(0)
const total = ref(0)
const loading = ref(false)
const busy = ref(false)
const error = ref('')
const showForm = ref(false)
const form = reactive({ lineIndex: 0, title: '', description: '' })
const files = ref([])
const imageInput = ref(null)
let version = 0
const remaining = (line, index) => line.quantity - rows.value.filter(item => item.lineIndex === index && item.status !== 'CANCELLED').length
const mayApply = computed(() => !props.seller && order.value?.payment?.paidAt && order.value.status !== 'CANCELLED')
const hasEligibleItems = computed(() => order.value?.items.some((line, index) => remaining(line, index) > 0))
function report(e) {
  if (props.seller && e.response?.status === 401 && route.name === 'seller-after-sales') {
    router.replace({ name: 'seller-login', query: { redirect: route.fullPath } })
  } else error.value = apiErrorMessage(e)
}
async function load(next = 0) {
  const request = ++version
  loading.value = true
  error.value = ''
  try {
    if (props.seller) {
      const { data } = await commerceApi.sellerSupport({ page: next, size: 10 })
      if (request !== version) return
      rows.value = data.items
      total.value = data.total
      page.value = next
    } else {
      const id = route.params.id
      const [detail, cases] = await Promise.all([commerceApi.order(id), commerceApi.orderSupport(id)])
      if (request !== version) return
      order.value = detail.data
      rows.value = cases.data
      form.lineIndex = Math.max(0, order.value.items.findIndex((line, i) => remaining(line, i) > 0))
    }
  } catch (e) { if (request === version) report(e) }
  finally { if (request === version) loading.value = false }
}
function readImage(file) {
  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => resolve(reader.result)
    reader.onerror = () => reject(new Error('无法读取图片'))
    reader.readAsDataURL(file)
  })
}
async function apply() {
  if (busy.value || loading.value) return
  if (!form.title.trim() || !form.description.trim()) { error.value = '请输入标题和问题描述'; return }
  if (!order.value?.items[form.lineIndex] || remaining(order.value.items[form.lineIndex], form.lineIndex) <= 0) {
    error.value = '没有可申请售后的商品件数'; return
  }
  if (!files.value.length || files.value.length > 3 || files.value.some(file =>
    file.size > 1024 * 1024 || !['image/png', 'image/jpeg', 'image/webp'].includes(file.type))) {
    error.value = '请上传 1 至 3 张 PNG、JPEG 或 WebP 图片，每张不超过 1 MB'; return
  }
  busy.value = true
  error.value = ''
  const id = route.params.id
  try {
    const request = { ...form, images: await Promise.all(files.value.map(readImage)) }
    await commerceApi.applySupport(id, request)
    if (route.params.id !== id) return
    if (imageInput.value) imageInput.value.value = ''
    files.value = []
    form.title = ''
    form.description = ''
    showForm.value = false
    ElMessage.success('售后申请已提交')
    await load()
  } catch (e) { if (route.params.id === id) report(e) }
  finally { busy.value = false }
}
async function handle(item, action, resolution) {
  if (busy.value) return
  busy.value = true
  error.value = ''
  try {
    const { data } = await commerceApi.handleSupport(item.id, action, resolution)
    rows.value = rows.value.map(row => row.id === data.id ? data : row)
  } catch (e) { report(e) }
  finally { busy.value = false }
}
async function finish(item, resolution) {
  const amount = resolution === 'EXCHANGE' ? '' : ' 将按原支付渠道模拟退款 ¥' + formatPrice(item.unitPrice) + '。'
  try { await ElMessageBox.confirm('确认记录「' + resolutions[resolution] + '」处理结果？' + amount, '确认售后结果', { type: 'warning' }) }
  catch { return }
  return handle(item, 'FINISH', resolution)
}
watch(() => [props.seller, route.params.id], () => {
  order.value = null
  rows.value = []
  showForm.value = false
  form.title = ''
  form.description = ''
  files.value = []
  load()
}, { immediate: true })
</script>
<style scoped>
.support-form { max-width: 640px; margin: 16px 0; }
.case-actions { display: flex; gap: 8px; align-items: center; flex-wrap: wrap; }
.support-notice { margin: 16px 0 0; font-size: 13px; color: var(--el-text-color-secondary); }
</style>
