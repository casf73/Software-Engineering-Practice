<template>
  <main class="purchase-page">
    <div class="content-width purchase-content">
      <PageHeader title="收银台" :description="order ? '订单 #' + order.id + ' · 每笔订单使用一种支付方式。' : '查询订单并完成模拟支付。'">
        <template #actions>
          <el-button @click="router.push({ name: 'customer-orders' })">{{ pending ? '稍后支付' : '返回我的订单' }}</el-button>
        </template>
      </PageHeader>
      <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon />
      <el-skeleton v-if="loading && !order" :rows="5" animated />

      <template v-if="order">
        <el-alert v-if="pending" title="请在 24 小时内完成支付"
          description="超时后订单自动取消，支付成功前订单保持待支付。" type="warning" :closable="false" show-icon />

        <AppCard title="订单信息" class="cashier-card">
          <template #actions>
            <el-tag v-if="pending" type="warning">待支付</el-tag>
            <el-tag v-else-if="order.status === 'CANCELLED'" type="info">已取消</el-tag>
            <el-tag v-else-if="order.payment?.paidAt" type="success">已支付</el-tag>
          </template>
          <dl class="order-summary">
            <div><dt>订单号</dt><dd>#{{ order.id }}</dd></div>
            <div><dt>商品</dt><dd>{{ order.items.map(line => line.name + ' × ' + line.quantity).join('、') }}</dd></div>
            <div><dt>提交时间</dt><dd>{{ formatDateTime(order.createdAt) }}</dd></div>
            <div v-if="pending"><dt>剩余支付时间</dt><dd class="amount">{{ countdown }}</dd></div>
            <div><dt>收货地址</dt><dd>{{ order.delivery ? addressText(order.delivery) : '—' }}</dd></div>
            <div><dt>应付金额</dt><dd class="amount">¥{{ formatPrice(order.total) }}</dd></div>
          </dl>
        </AppCard>

        <AppCard v-if="pending && order.source === 'AGENT' && !order.delivery" title="补全收货地址" class="cashier-card">
          <el-alert title="请先补全收货地址" description="保存地址后方可支付，商品及金额保持下单时的快照。" type="warning" :closable="false" />
          <el-form label-position="top" @submit.prevent="createDelivery">
            <el-form-item label="收货人"><el-input v-model="newAddress.recipient" maxlength="80" /></el-form-item>
            <el-form-item label="手机号"><el-input v-model="newAddress.phone" maxlength="30" /></el-form-item>
            <el-form-item label="所在地区"><el-input v-model="newAddress.region" maxlength="200" /></el-form-item>
            <el-form-item label="详细地址"><el-input v-model="newAddress.detail" maxlength="200" /></el-form-item>
            <el-checkbox v-model="newAddress.primary">保存为默认收货地址</el-checkbox>
            <el-button native-type="submit" :loading="loading">保存新地址并用于订单</el-button>
          </el-form>
          <el-select v-model="selectedAddress" placeholder="选择收货地址"><el-option v-for="address in addresses" :key="address.id" :label="addressText(address)" :value="address.id" /></el-select>
          <el-button :disabled="!selectedAddress || loading" type="primary" @click="attachAddress">保存订单收货地址</el-button>
          <el-button @click="router.push({ name: 'customer-addresses', query: { returnTo: route.fullPath } })">新增或管理收货地址</el-button>
        </AppCard>
        <AppCard v-if="pending && order.source === 'AGENT'" title="订单来源" class="cashier-card"><p>智能体 · 结算会话 {{ order.checkoutSessionId }}</p></AppCard>
        <AppCard v-if="pending" title="选择支付方式" class="cashier-card">
          <template #actions><small class="muted">四选一，不支持组合支付</small></template>
          <div class="payment-choices" role="radiogroup" aria-label="支付方式">
            <label v-for="(label, key) in channels" :key="key" class="payment-choice" :class="{ selected: channel === key }">
              <input v-model="channel" type="radio" name="payment-channel" :value="key" :disabled="loading || expired || (order.source === 'AGENT' && !order.delivery)" />
              <span class="channel-icon" aria-hidden="true">{{ methodInfo[key].icon }}</span>
              <span><strong>{{ label }}</strong><small>{{ methodInfo[key].note }}</small></span>
            </label>
          </div>
          <template v-if="channel === 'BANK_CARD' || channel === 'CREDIT_CARD'">
            <p class="muted">{{ channels[channel] }}支付信息（示例）</p>
            <div class="card-examples">
              <label>持卡人姓名 <el-input model-value="示例持卡人" readonly /></label>
              <label>卡号 <el-input model-value="•••• •••• •••• 0000" readonly /></label>
              <label>有效期 <el-input model-value="09/29" readonly /></label>
              <label>安全码 <el-input model-value="***" readonly /></label>
            </div>
          </template>
          <p class="muted">本页用于模拟支付，无需填写真实支付信息。</p>

          <el-alert v-if="expired" title="支付时间已到，请刷新订单状态" type="warning" :closable="false" show-icon />
          <el-alert v-else-if="order.payment?.lastResult === 'UNCONFIRMED'" title="支付结果确认中"
            description="订单仍为待支付，可以刷新状态或重新支付。" type="warning" :closable="false" show-icon />
          <el-alert v-else-if="order.payment?.lastResult === 'FAILED'" title="支付未完成"
            description="本次模拟支付失败，订单仍为待支付，可以重试。" type="error" :closable="false" show-icon />
          <template #footer>
            <div class="payment-total"><span>应付金额</span><strong class="amount">¥{{ formatPrice(order.total) }}</strong></div>
            <div class="payment-actions">
              <el-button type="primary" :loading="loading" :disabled="expired || (order.source === 'AGENT' && !order.delivery)" @click="pay('SUCCESS')">立即支付 ¥{{ formatPrice(order.total) }}</el-button>
              <el-button :disabled="loading || expired || (order.source === 'AGENT' && !order.delivery)" @click="pay('UNCONFIRMED')">模拟结果未确认</el-button>
              <el-button :disabled="loading || expired || (order.source === 'AGENT' && !order.delivery)" @click="pay('FAILED')">模拟支付失败</el-button>
              <el-button v-if="expired || order.payment?.lastResult === 'UNCONFIRMED'" :disabled="loading" @click="update()">刷新支付状态</el-button>
            </div>
          </template>
        </AppCard>
        <el-alert v-else-if="order.status === 'CANCELLED'" class="cashier-card" title="订单已取消，无法继续支付" type="info" :closable="false" />
        <AppCard v-else-if="order.payment?.paidAt" title="支付结果" class="cashier-card">
          <el-result icon="success" title="支付成功"
            :sub-title="`订单 #${order.id} · ${channels[order.payment.channel]} · ¥${formatPrice(order.total)} · 支付时间 ${formatDateTime(order.payment.paidAt)}`" />
          <p class="muted" style="text-align:center;margin:0 0 16px">模拟支付流水：{{ order.payment.reference }}</p>
          <div class="payment-actions" style="justify-content:center">
            <el-button type="primary" @click="router.push({ name: 'customer-orders' })">查看订单</el-button>
            <el-button @click="router.push({ name: 'storefront' })">继续购物</el-button>
          </div>
        </AppCard>
        <p class="cashier-notice">支付结果以渠道返回为准，退款严格原路退回原支付渠道；支付状态与订单状态保持一致。</p>
      </template>
    </div>
  </main>
</template>

<script setup>
import { computed, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { commerceApi } from '../api/commerceApi'
import { agentApi } from '../api/agentApi'
import { apiErrorMessage } from '../api/http'
import { formatDateTime, formatPrice } from '../utils/format'
import { channels, addressText } from '../utils/fulfillment'
import PageHeader from '../components/common/PageHeader.vue'
import AppCard from '../components/common/AppCard.vue'

const methodInfo = {
  BANK_CARD: { icon: '卡', note: '储蓄卡模拟支付' },
  CREDIT_CARD: { icon: '信', note: '信用卡模拟支付' },
  ALIPAY: { icon: '支', note: '支付宝模拟支付' },
  WECHAT: { icon: '微', note: '微信模拟支付' },
}
const route = useRoute()
const router = useRouter()
const order = ref(null)
const loading = ref(false)
const error = ref('')
const channel = ref('ALIPAY')
const addresses = ref([]), selectedAddress = ref()
const newAddress = reactive({ recipient: '', phone: '', region: '', detail: '', primary: false })
async function createDelivery() {
  if (loading.value) return
  if (!newAddress.recipient.trim() || !newAddress.region.trim() || !newAddress.detail.trim() || !/(?=.*[0-9])^[0-9+() -]{6,30}$/.test(newAddress.phone)) { error.value = '请填写收货人、有效手机号、地区和详细地址'; return }
  loading.value = true; error.value = ''
  try {
    const { data } = await commerceApi.addAddress(newAddress)
    selectedAddress.value = data.id
    addresses.value = (await commerceApi.addresses()).data
    order.value = (await agentApi.address(route.params.id, data.id)).data
  } catch (failure) { error.value = apiErrorMessage(failure) }
  finally { loading.value = false }
}
const now = ref(Date.now())
const pending = computed(() => order.value?.status === 'PENDING_PAYMENT')
const deadline = computed(() => new Date(order.value?.paymentDueAt).getTime())
const expired = computed(() => Number.isFinite(deadline.value) && deadline.value <= now.value)
const countdown = computed(() => {
  if (!Number.isFinite(deadline.value)) return '—'
  const seconds = Math.max(0, Math.ceil((deadline.value - now.value) / 1000))
  return [Math.floor(seconds / 3600), Math.floor(seconds / 60) % 60, seconds % 60]
    .map(value => String(value).padStart(2, '0')).join(':')
})
let timer
let version = 0
onMounted(() => { timer = setInterval(() => { now.value = Date.now() }, 1000) })
onUnmounted(() => { clearInterval(timer); version++ })

async function update(result) {
  const id = route.params.id
  const request = ++version
  loading.value = true
  error.value = ''
  try {
    const { data } = result ? await commerceApi.pay(id, result, channel.value) : await commerceApi.order(id)
    if (request !== version) return
    order.value = data
    if (data.source === 'AGENT' && !data.delivery) {
      addresses.value = (await commerceApi.addresses()).data
      selectedAddress.value = addresses.value.find(address => address.primary)?.id || addresses.value[0]?.id
    }
    channel.value = data.payment?.channel || 'ALIPAY'
  } catch (failure) {
    if (request === version) error.value = apiErrorMessage(failure)
  } finally { if (request === version) loading.value = false }
}

async function attachAddress() {
  if (loading.value || !selectedAddress.value) return
  loading.value = true; error.value = ''
  try { order.value = (await agentApi.address(route.params.id, selectedAddress.value)).data }
  catch (failure) { error.value = apiErrorMessage(failure) }
  finally { loading.value = false }
}
function pay(result) {
  if (order.value?.source === 'AGENT' && !order.value?.delivery) { error.value = '请先补全收货地址'; return }
  if (!loading.value && pending.value && !expired.value) update(result)
}
watch(() => route.params.id, () => { order.value = null; update() }, { immediate: true })
</script>

<style scoped>
.purchase-page { min-height: calc(100vh - 64px); background: #f3f6f9; }
.purchase-content { padding-bottom: 28px; }
.cashier-card { margin-top: 16px; }
.cashier-notice { margin: 14px 0 0; font-size: 13px; color: var(--el-text-color-secondary); }
.order-summary, .payment-choices, .card-examples { display: grid; gap: 16px; }
.order-summary { grid-template-columns: repeat(3, minmax(0, 1fr)); margin: 0; }
.order-summary dt, .muted, .payment-choice small { color: var(--el-text-color-secondary); }
.order-summary dd { margin: 5px 0 0; overflow-wrap: anywhere; }
.payment-choices { grid-template-columns: repeat(4, minmax(0, 1fr)); }
.payment-choice { display: flex; align-items: center; gap: 8px; padding: 12px; border: 1px solid var(--el-border-color); border-radius: 4px; cursor: pointer; }
.payment-choice.selected { border-color: var(--el-color-primary); background: var(--el-color-primary-light-9); }
.channel-icon { padding: 5px 7px; border-radius: 4px; background: var(--el-fill-color-light); }
.payment-choice small { display: block; }
.card-examples { grid-template-columns: repeat(2, minmax(0, 1fr)); }
.card-examples label { display: grid; gap: 5px; }
.payment-total { display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px; }
.amount { color: #b42328; font-weight: 600; }
.payment-total strong { font-size: 24px; }
.payment-actions { display: flex; flex-wrap: wrap; gap: 8px; }
.payment-actions :deep(.el-button) { margin-left: 0; }
@media (max-width: 760px) {
  .order-summary, .payment-choices { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
@media (max-width: 420px) {
  .payment-choices, .card-examples { grid-template-columns: 1fr; }
}
</style>
