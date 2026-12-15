<template>
  <section :class="{ 'content-width': !seller }">
    <PageHeader :title="seller ? '订单管理' : '我的订单'"
      :description="seller ? '查看客户订单，按顺序处理订单状态。' : '查看付款、物流和售后进度；未发货订单可在此取消。'">
      <template #actions>
        <el-button :disabled="loading || busyId !== 0" @click="reload">刷新</el-button>
        <el-button v-if="seller" @click="router.push({ name: 'seller-after-sales' })">售后管理</el-button>
        <template v-else>
          <el-button @click="router.push({ name: 'customer-addresses' })">收货地址</el-button>
          <el-button @click="router.push({ name: 'customer-cart' })">返回购物车</el-button>
        </template>
      </template>
    </PageHeader>

    <el-tabs v-if="!seller" v-model="orderFilter"><el-tab-pane v-for="(label, value) in orderFilters" :key="value" :label="label" :name="value" /></el-tabs>
    <el-alert v-if="!seller && orders.some(order => order.source === 'AGENT' && !order.delivery && order.status === 'PENDING_PAYMENT')" title="有智能体订单缺少收货地址，请补全地址后支付。" type="warning" :closable="false" />
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <p v-if="loading">正在加载…</p>
    <p v-else-if="!filteredOrders.length && !error">暂无订单。<RouterLink v-if="!seller" to="/">去逛逛</RouterLink></p>

    <ul v-else class="order-list">
      <li v-for="order in filteredOrders" :key="order.id">
        <div class="order-head">
          <strong>订单 #{{ order.id }}</strong>
          <el-tag effect="plain">{{ order.source === 'AGENT' ? '智能体' : 'Web' }}</el-tag>
          <el-tag v-if="order.source === 'AGENT' && !order.delivery && order.status === 'PENDING_PAYMENT'" type="warning">缺地址</el-tag>
          <el-button v-if="!seller && order.source === 'AGENT' && order.status === 'PENDING_PAYMENT'" type="danger" plain @click="router.push({ name: 'customer-payment', params: { id: order.id } })">{{ order.delivery ? '去支付' : '补全地址并支付' }}</el-button>
          <el-tag :type="tagType(order.status)">{{ statusLabel(order.status) }}</el-tag>
          <span>合计 ¥{{ formatPrice(order.total) }}</span>
          <span class="muted">{{ formatDateTime(order.createdAt) }}</span>
          <span v-if="seller" class="muted">客户：{{ order.customer }}</span>
          <el-button v-if="seller && nextOrderStatus[order.status]" size="small" type="primary"
            :disabled="busyId !== 0 || loading" @click="advance(order)">
            {{ nextOrderAction[order.status] }}
          </el-button>
          <el-button
            v-if="canCancel(order.status)"
            size="small"
            :loading="busyId === order.id"
            :disabled="busyId !== 0 || loading"
            @click="cancel(order)"
          >取消订单</el-button>
        </div>

        <p v-if="order.source === 'AGENT'" class="order-extra">结算会话：{{ order.checkoutSessionId }}</p>
        <div v-if="order.payment" class="order-extra">
          <span>支付方式：{{ channels[order.payment.channel] }}</span>
          <span v-if="order.status === 'PENDING_PAYMENT'">剩余支付时间：<strong class="countdown">{{ remainingTime(order.paymentDueAt) }}</strong>（截止 {{ formatDateTime(order.paymentDueAt) }}）</span>
          <span v-if="order.payment.paidAt">模拟支付流水：{{ order.payment.reference }}</span>
          <span v-if="Number(order.payment.refundedAmount) > 0">
            模拟退款 ¥{{ formatPrice(order.payment.refundedAmount) }} · 原路退回
          </span>
          <RouterLink v-if="!seller && order.status === 'PENDING_PAYMENT'" class="pay-link"
            :to="{ name: 'customer-payment', params: { id: order.id } }">去支付</RouterLink>
          <RouterLink v-if="!seller && order.payment.paidAt" :to="{ name: 'customer-after-sales', params: { id: order.id } }">{{ order.status === 'CANCELLED' ? '查看售后' : '申请／查看售后' }}</RouterLink>
        </div>
        <p v-if="order.delivery" class="order-extra">收货地址：{{ addressText(order.delivery) }}</p>
        <div v-if="order.shipment" class="order-extra">
          <span>{{ carriers[order.shipment.carrier].name }} · 运单号 {{ order.shipment.trackingNumber }}</span>
          <span>商家已发货：{{ formatDateTime(order.shipment.shippedAt) }}</span>
          <el-button size="small" type="primary" plain @click="openLogistics(order)">查看物流</el-button>
          <el-button v-if="!seller" size="small" @click="copyTrackingNumber(order.shipment.trackingNumber)">复制运单号</el-button>
          <a :href="carriers[order.shipment.carrier].url" target="_blank" rel="noopener noreferrer">到快递官网查询轨迹</a>
        </div>
        <ul class="order-lines">
          <li v-for="(line, index) in order.items" :key="index" class="order-line">
            <ProductImage v-if="!seller" class="order-thumbnail" :src="line.thumbnailUrl || ''" :alt="line.name" />
            <div class="order-line-body">
              <div>
                {{ line.name }} × {{ line.quantity }} · ¥{{ formatPrice(line.unitPrice) }}
                <el-tag v-if="line.design" size="small" effect="plain" style="margin-left:6px">定制</el-tag>
                <span v-if="line.artisanName" class="muted" style="margin-left:6px">匠人：{{ line.artisanName }}</span>
              </div>
              <div v-if="line.design" class="order-design-box">
                <GiftPreview class="order-gift-preview" :design="line.design" />
                <span class="design">定制：{{ designLabel(line.design) }}</span>
              </div>
            </div>
          </li>
        </ul>

        <p v-if="order.timeline?.length" class="timeline">
          <span v-for="(event, index) in order.timeline" :key="index">
            {{ statusLabel(event.status) }} · {{ formatDateTime(event.time) }}
          </span>
        </p>
      </li>
    </ul>

    <div v-if="orders.length < total" class="more">
      <el-button :disabled="loading || busyId !== 0" @click="loadMore">加载更多</el-button>
    </div>
    <p class="order-notice">订单状态：待支付 → 已支付 → 商家确认 → 备货完成 → 已发货 → 交易完成。待支付超过 24 小时自动取消；已支付订单取消时按原渠道退款并回补库存。</p>
    <AppDialog v-model="logisticsOpen" title="物流查询" width="min(560px, 92vw)">
      <div v-if="logisticsOrder?.shipment" class="logistics-detail">
        <dl class="logistics-dl">
          <div><dt>订单号</dt><dd>#{{ logisticsOrder.id }}</dd></div>
          <div><dt>物流服务商</dt><dd>{{ carriers[logisticsOrder.shipment.carrier].name }}</dd></div>
          <div><dt>运单号</dt><dd>{{ logisticsOrder.shipment.trackingNumber }}</dd></div>
          <div><dt>发货时间</dt><dd>{{ formatDateTime(logisticsOrder.shipment.shippedAt) }}</dd></div>
          <div v-if="logisticsOrder.delivery"><dt>收货地址</dt><dd>{{ addressText(logisticsOrder.delivery) }}</dd></div>
        </dl>
        <p class="logistics-note">系统仅展示已录入物流信息与官网查询入口，物流状态以物流服务商返回为准，不做超时异常预警。</p>
      </div>
      <template #footer>
        <el-button v-if="logisticsOrder?.shipment" @click="copyTrackingNumber(logisticsOrder.shipment.trackingNumber)">复制运单号</el-button>
        <a v-if="logisticsOrder?.shipment" class="el-button el-button--primary" :href="carriers[logisticsOrder.shipment.carrier].url" target="_blank" rel="noopener noreferrer">到快递官网查询</a>
        <el-button @click="logisticsOpen = false">关闭</el-button>
      </template>
    </AppDialog>
    <AppDialog v-model="shippingOpen" title="订单发货" width="min(520px, 92vw)">
      <div v-if="shippingOrder">
        <p><strong>订单 #{{ shippingOrder.id }}</strong> · 客户：{{ shippingOrder.customer }}</p>
        <p v-if="shippingOrder.payment">支付方式：{{ channels[shippingOrder.payment.channel] }} · ¥{{ formatPrice(shippingOrder.total) }}</p>
        <p v-if="shippingOrder.delivery">收货地址：{{ addressText(shippingOrder.delivery) }}</p>
        <ul class="order-lines" aria-label="待发货商品">
          <li v-for="(line, index) in shippingOrder.items" :key="index">
            {{ line.name }} × {{ line.quantity }} · ¥{{ formatPrice(line.unitPrice) }} / 件
          </li>
        </ul>
      </div>
      <el-form label-position="top" @submit.prevent="confirmShipment">
        <el-form-item label="物流服务商">
          <select v-model="shipForm.carrier" class="native-select" aria-label="物流服务商">
            <option v-for="(carrier, key) in carriers" :key="key" :value="key">{{ carrier.name }}</option>
          </select>
        </el-form-item>
        <el-form-item label="运单号"><el-input v-model="shipForm.trackingNumber" maxlength="64" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button :disabled="busyId !== 0" @click="shippingOpen = false">返回</el-button>
        <el-button :loading="busyId !== 0" type="primary" @click="confirmShipment">确认发货</el-button>
      </template>
    </AppDialog>
  </section>
</template>

<script setup>
import { onMounted, onUnmounted, reactive, ref, computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import PageHeader from '../components/common/PageHeader.vue'
import ProductImage from '../components/common/ProductImage.vue'
import AppDialog from '../components/common/AppDialog.vue'
import GiftPreview from '../components/GiftPreview.vue'
import { addressText, carriers, channels } from '../utils/fulfillment'
import { commerceApi } from '../api/commerceApi'
import { apiErrorMessage } from '../api/http'
import { formatDateTime, formatPrice } from '../utils/format'

const props = defineProps({ seller: Boolean })
const route = useRoute()
const router = useRouter()
const orders = ref([])
const orderFilter = ref('ALL')
const orderFilters = { ALL: '全部', PENDING_PAYMENT: '待支付', PAID: '已支付', SHIPPING: '已发货', COMPLETED: '已完成' }
const filteredOrders = computed(() => orderFilter.value === 'ALL' ? orders.value : orders.value.filter(order => order.status === orderFilter.value))
const total = ref(0)
const page = ref(0)
const loading = ref(false)
const busyId = ref(0)
const error = ref('')
const shippingOpen = ref(false)
const shippingOrder = ref(null)
const shipForm = reactive({ carrier: 'SF', trackingNumber: '' })
const logisticsOpen = ref(false)
const logisticsOrder = ref(null)
const now = ref(Date.now())
let timer
function openLogistics(order) { logisticsOrder.value = order; logisticsOpen.value = true }
function remainingTime(dueAt) {
  const deadline = new Date(dueAt).getTime()
  if (!Number.isFinite(deadline)) return '—'
  const seconds = Math.max(0, Math.ceil((deadline - now.value) / 1000))
  return [Math.floor(seconds / 3600), Math.floor(seconds / 60) % 60, seconds % 60]
    .map(value => String(value).padStart(2, '0')).join(':')
}

const statusLabels = {
  PLACED: '客户下单', PENDING_PAYMENT: '待支付', PAID: '已支付', CONFIRMED: '商家确认', PREPARED: '备货完成',
  SHIPPING: '已发货', COMPLETED: '交易完成', CANCELLED: '已取消',
}
const statusTags = {
  PLACED: 'primary', PENDING_PAYMENT: 'warning', PAID: 'success', CONFIRMED: 'primary', PREPARED: 'warning',
  SHIPPING: 'warning', COMPLETED: 'success', CANCELLED: 'info',
}
const templates = { classic: '经典留白', modern: '现代简约', craft: '手作纸纹' }
const motifs = { none: '无', heart: '爱心', star: '星星', leaf: '枝叶' }
const colors = { ink: '墨蓝', rose: '玫瑰红', forest: '森林绿' }

const statusLabel = status => statusLabels[status] || '状态未知'
const tagType = status => statusTags[status] || 'info'
const nextOrderStatus = { PLACED: 'CONFIRMED', PAID: 'CONFIRMED', CONFIRMED: 'PREPARED', PREPARED: 'SHIPPING', SHIPPING: 'COMPLETED' }
const nextOrderAction = { PLACED: '确认订单', PAID: '确认订单', CONFIRMED: '备货完成', PREPARED: '开始发货', SHIPPING: '完成交易' }
const canCancel = status => status === 'PENDING_PAYMENT' || (Boolean(nextOrderStatus[status]) && (props.seller || status !== 'SHIPPING'))

function redirectExpiredSeller(e) {
  if (!props.seller || e.response?.status !== 401) return false
  if (route.name === 'seller-orders') {
    router.replace({ name: 'seller-login', query: { redirect: route.fullPath } })
  }
  return true
}
const designLabel = design => [
  templates[design.template],
  design.motifLabel || (Object.hasOwn(motifs, design.motif) ? motifs[design.motif] : design.motif),
  design.colorLabel || colors[design.color] || design.color,
  design.text,
].filter(Boolean).join(' / ')

async function fetchPage(next) {
  if (loading.value || busyId.value) return
  loading.value = true
  error.value = ''
  try {
    const getOrders = props.seller ? commerceApi.sellerOrders : commerceApi.orders
    const { data } = await getOrders({ page: next, size: 20 })
    orders.value = next === 0 ? data.items : [...orders.value, ...data.items]
    total.value = data.total
    page.value = next
  } catch (e) {
    if (!redirectExpiredSeller(e)) error.value = apiErrorMessage(e)
  } finally {
    loading.value = false
  }
}

const reload = () => fetchPage(0)
const loadMore = () => fetchPage(page.value + 1)

async function updateOrder(order, action, successMessage) {
  if (busyId.value || loading.value) return
  busyId.value = order.id
  try {
    const { data } = await action()
    const index = orders.value.findIndex(row => row.id === order.id)
    if (index >= 0) orders.value[index] = data
    ElMessage.success(successMessage)
    return true
  } catch (e) {
    if (!redirectExpiredSeller(e)) ElMessage.error(apiErrorMessage(e))
  } finally {
    busyId.value = 0
  }
}

function advance(order) {
  if (!props.seller || !nextOrderStatus[order.status]) return
  if (order.status === 'PREPARED' && order.payment) {
    shippingOrder.value = order
    Object.assign(shipForm, { carrier: 'SF', trackingNumber: '' })
    shippingOpen.value = true
    return
  }
  return updateOrder(order, () => commerceApi.advanceSellerOrder(order.id, nextOrderStatus[order.status]), '订单状态已更新')
}

async function confirmShipment() {
  if (!shippingOrder.value || busyId.value) return
  const trackingNumber = shipForm.trackingNumber.trim()
  if (!/^[A-Za-z0-9-]{4,64}$/.test(trackingNumber)) { ElMessage.warning('请输入有效运单号'); return }
  const order = shippingOrder.value
  if (await updateOrder(order, () => commerceApi.ship(order.id, { carrier: shipForm.carrier, trackingNumber }), '已登记发货'))
    shippingOpen.value = false
}

async function cancel(order) {
  if (busyId.value || loading.value || !canCancel(order.status)) return
  try {
    const rule = order.status === 'PENDING_PAYMENT' ? '该订单未支付，取消不会影响库存。'
      : order.payment?.paidAt ? '剩余款项将按原支付渠道模拟退回。' : '取消后库存会退回。'
    await ElMessageBox.confirm(`确认取消订单 #${order.id}？${rule}`, '取消订单', { type: 'warning' })
  } catch {
    return
  }
  const cancelOrder = props.seller ? commerceApi.cancelSellerOrder : commerceApi.cancelOrder
  return updateOrder(order, () => cancelOrder(order.id), '订单已取消')
}

async function copyTrackingNumber(number) {
  try {
    await navigator.clipboard.writeText(number)
    ElMessage.success('运单号已复制')
  } catch {
    ElMessage.warning('无法自动复制，请手动复制运单号')
  }
}

onMounted(() => {
  timer = setInterval(() => { now.value = Date.now() }, 1000)
  reload()
})
onUnmounted(() => { clearInterval(timer) })
</script>

<style scoped>
.order-list { list-style: none; padding: 0; display: grid; gap: 14px; }
.order-list > li { border: 1px solid #e1e5ec; border-radius: 6px; padding: 14px; }
.order-head { display: flex; flex-wrap: wrap; gap: 12px; align-items: center; }
.order-head .muted, .order-lines .muted { color: #7b8494; }
.order-extra { display: flex; flex-wrap: wrap; gap: 8px 14px; margin: 8px 0; overflow-wrap: anywhere; }
.pay-link {
  display: inline-flex;
  align-self: center;
  align-items: center;
  min-height: 32px;
  padding: 2px 11px;
  border: 1px solid #c42b2b;
  border-radius: 4px;
  background: #fff;
  color: #a51f24;
  font-weight: 600;
  text-decoration: none;
}
.pay-link:hover { background: #fff1f1; }
.pay-link:focus-visible { outline: 2px solid #a51f24; outline-offset: 2px; }
.order-lines { list-style: none; padding: 8px 0 0; display: grid; gap: 6px; }
.order-line { display: flex; align-items: center; gap: 12px; }
.order-thumbnail.product-image {
  flex: 0 0 72px;
  width: 72px;
  height: 72px;
  min-height: 0;
  aspect-ratio: 1;
  border-radius: 4px;
}
.order-thumbnail :deep(img) { object-fit: contain; }
.order-thumbnail :deep(.product-image-placeholder) { padding: 4px; font-size: 12px; text-align: center; }
.order-lines .design { color: #7b8494; font-size: 13px; }
.order-line-body { display: grid; gap: 6px; min-width: 0; }
.order-design-box { display: flex; flex-wrap: wrap; align-items: center; gap: 10px; }
.order-gift-preview { max-width: 240px; }
.countdown { color: #b42328; }
.order-notice { margin: 16px 0 0; font-size: 13px; color: var(--el-text-color-secondary); }
.logistics-dl { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; margin: 0 0 12px; }
.logistics-dl dt { font-size: 12px; color: var(--el-text-color-secondary); margin-bottom: 4px; }
.logistics-dl dd { margin: 0; font-weight: 500; overflow-wrap: anywhere; }
.logistics-note { margin: 0; font-size: 12px; color: var(--el-text-color-secondary); }
.timeline { display: flex; flex-wrap: wrap; gap: 12px; margin: 10px 0 0; color: #7b8494; font-size: 13px; }
.more { display: flex; justify-content: center; padding-top: 16px; }
</style>
