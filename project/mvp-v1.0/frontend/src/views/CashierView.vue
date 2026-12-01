<template>
  <section class="content-width">
    <PageHeader title="模拟收银台" description="验收演示，不会发起真实扣款。" />
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <p v-if="loading && !order">正在加载订单…</p>
    <AppCard v-if="order">
      <template #header>订单 #{{ order.id }}</template>
      <p v-if="order.items?.length">商品：{{ order.items.map(line => line.name + ' × ' + line.quantity).join('、') }}</p>
      <p>订单金额：¥{{ formatPrice(order.total) }}</p>
      <p v-if="order.payment">支付方式：{{ channels[order.payment.channel] }}</p>
      <p v-if="order.delivery">收货地址：{{ addressText(order.delivery) }}</p>
      <template v-if="order.status === 'PENDING_PAYMENT'">
        <p>支付截止：{{ formatDateTime(order.paymentDueAt) }}</p>
        <el-alert v-if="order.payment?.lastResult === 'UNCONFIRMED'" title="支付结果确认中"
          description="订单仍为待支付。可以刷新支付状态，也可以在支付截止前重试。"
          type="warning" :closable="false" show-icon />
        <el-alert v-else-if="order.payment?.lastResult === 'FAILED'" title="支付未完成"
          description="本次模拟支付失败，订单仍为待支付，可以重试。"
          type="error" :closable="false" show-icon />
        <el-button :disabled="loading" type="primary" @click="pay('SUCCESS')">模拟支付成功</el-button>
        <el-button :disabled="loading" @click="pay('UNCONFIRMED')">模拟结果未确认</el-button>
        <el-button :disabled="loading" @click="pay('FAILED')">模拟支付失败</el-button>
        <el-button v-if="order.payment?.lastResult === 'UNCONFIRMED'" :loading="loading" @click="update()">
          刷新支付状态
        </el-button>
      </template>
      <p v-else-if="order.status === 'CANCELLED'">订单已取消，无法继续支付。</p>
      <template v-else-if="order.payment?.paidAt">
        <el-alert title="支付成功" type="success" :closable="false" show-icon />
        <p>支付时间：{{ formatDateTime(order.payment.paidAt) }} · 流水号：{{ order.payment.reference }}</p>
        <RouterLink :to="{ name: 'storefront' }">继续购物</RouterLink>
      </template>
    </AppCard>
    <p><RouterLink to="/customer/shop-orders">返回我的订单</RouterLink></p>
  </section>
</template>
<script setup>
import { ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { commerceApi } from '../api/commerceApi'
import { apiErrorMessage } from '../api/http'
import { formatDateTime, formatPrice } from '../utils/format'
import { channels, addressText } from '../utils/fulfillment'
import PageHeader from '../components/common/PageHeader.vue'
import AppCard from '../components/common/AppCard.vue'
const route = useRoute()
const order = ref(null)
const loading = ref(false)
const error = ref('')
let version = 0
async function update(result) {
  const id = route.params.id
  const request = ++version
  loading.value = true
  error.value = ''
  try {
    const { data } = result ? await commerceApi.pay(id, result) : await commerceApi.order(id)
    if (request === version) order.value = data
  } catch (e) {
    if (request === version) error.value = apiErrorMessage(e)
  } finally { if (request === version) loading.value = false }
}
function pay(result) { if (!loading.value) update(result) }
watch(() => route.params.id, () => { order.value = null; update() }, { immediate: true })
</script>
