<template>
  <main class="purchase-page">
    <div class="content-width purchase-content">
      <PageHeader title="确认订单" description="确认收货地址与商品金额后提交订单，提交后请在 24 小时内完成支付。">
        <template #actions>
          <el-button :disabled="busy" @click="router.push(backToCart)">返回购物车</el-button>
        </template>
      </PageHeader>

      <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon />
      <el-skeleton v-if="loading" :rows="5" animated />
      <el-empty v-else-if="!selectedIds.length || missingItems" description="所选商品已变更，请返回购物车重新勾选">
        <RouterLink :to="backToCart">返回购物车</RouterLink>
      </el-empty>
      <template v-else>
        <AppCard title="收货地址" class="checkout-card">
          <template #actions>
            <el-button text type="primary" :disabled="busy"
              @click="router.push({ name: 'customer-addresses', query: { checkoutItems: selectedIds } })">管理收货地址</el-button>
          </template>
          <CheckoutFulfillment v-model="fulfillment" :disabled="busy" standalone />
        </AppCard>

        <AppCard title="商品清单" class="checkout-card">
          <template #actions><small class="muted">{{ items.length }} 种商品</small></template>
          <el-table :data="items" row-key="productId">
            <el-table-column prop="name" label="商品" min-width="145" />
            <el-table-column label="单价" width="100">
              <template #default="{ row }">¥{{ formatPrice(row.price) }}</template>
            </el-table-column>
            <el-table-column prop="quantity" label="数量" width="75" />
            <el-table-column label="小计" width="108">
              <template #default="{ row }">¥{{ formatPrice(lineCents(row) / 100) }}</template>
            </el-table-column>
          </el-table>
          <template #footer>
            <div class="checkout-footer">
              <span class="muted">合计 <strong>¥{{ formatPrice(totalCents / 100) }}</strong></span>
              <div>
                <el-button :disabled="busy" @click="router.push(backToCart)">返回修改</el-button>
                <el-button type="primary" :loading="busy" :disabled="!fulfillment || !!stockWarning" @click="submit">
                  提交订单并支付
                </el-button>
              </div>
            </div>
          </template>
        </AppCard>
        <el-alert v-if="stockWarning" :title="stockWarning" type="warning" :closable="false" show-icon />
        <el-alert class="checkout-notice" title="库存与支付"
          description="提交时校验库存。支付成功后才扣减库存，待支付订单超过 24 小时自动取消。"
          type="info" :closable="false" show-icon />
      </template>
    </div>
  </main>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import AppCard from '../components/common/AppCard.vue'
import PageHeader from '../components/common/PageHeader.vue'
import CheckoutFulfillment from '../components/CheckoutFulfillment.vue'
import { commerceApi, newOrderRequestId } from '../api/commerceApi'
import { apiErrorMessage } from '../api/http'
import { formatPrice } from '../utils/format'

const route = useRoute()
const router = useRouter()
const rows = ref([])
const fulfillment = ref(null)
const error = ref('')
const busy = ref(false)
const loading = ref(true)
let pendingCheckout

const selectedIds = computed(() => [...new Set([route.query.items].flat().map(Number)
  .filter(id => Number.isSafeInteger(id) && id > 0))].sort((a, b) => a - b))
const items = computed(() => rows.value.filter(row => selectedIds.value.includes(row.productId)))
const missingItems = computed(() => items.value.length !== selectedIds.value.length)
const backToCart = computed(() => ({ name: 'customer-cart', query: { items: selectedIds.value } }))
const lineCents = row => Math.round(Number(row.price) * 100) * row.quantity
const totalCents = computed(() => items.value.reduce((sum, row) => sum + lineCents(row), 0))
const stockWarning = computed(() => {
  const row = items.value.find(item => item.status !== 'ON_SALE' || item.quantity > item.stock)
  return row ? '「' + row.name + '」库存不足或已停售，请返回购物车调整。' : ''
})

onMounted(async () => {
  try { rows.value = (await commerceApi.cart()).data }
  catch (failure) { error.value = apiErrorMessage(failure, '暂时无法读取购物车') }
  finally { loading.value = false }
})

async function submit() {
  if (busy.value || !fulfillment.value || !items.value.length || missingItems.value || stockWarning.value) return
  const ids = selectedIds.value
  const signature = JSON.stringify([ids, fulfillment.value])
  if (pendingCheckout?.signature !== signature) pendingCheckout = { signature, key: newOrderRequestId() }
  busy.value = true
  error.value = ''
  try {
    const { data } = await commerceApi.checkout(ids, pendingCheckout.key, fulfillment.value)
    await router.replace({ name: 'customer-payment', params: { id: data.id } })
  } catch (failure) {
    error.value = apiErrorMessage(failure, '下单失败，请重试')
    window.scrollTo({ top: 0, behavior: 'smooth' })
  } finally { busy.value = false }
}
</script>

<style scoped>
.purchase-page { min-height: calc(100vh - 64px); background: #f3f6f9; }
.purchase-content { padding-bottom: 28px; }
.checkout-card, .checkout-notice { margin-top: 16px; }
.checkout-footer { display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: 12px; }
.checkout-footer strong { color: #b42328; }
.muted { color: var(--el-text-color-secondary); }
</style>
