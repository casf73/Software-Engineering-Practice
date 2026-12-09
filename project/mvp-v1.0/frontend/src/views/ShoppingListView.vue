<template>
  <main class="content-width">
    <PageHeader :title="cart ? '购物车' : '收藏夹'"
      :description="cart ? '勾选需要结算的商品，其余商品会保留在购物车。' : '下架和无货商品仍保留在收藏夹中，方便日后辨认。'">
      <template #actions>
        <el-button @click="router.push({ name: cart ? 'customer-favorites' : 'customer-cart' })">
          {{ cart ? '去收藏夹' : '去购物车' }}
        </el-button>
        <el-button @click="router.push({ name: 'storefront' })">继续购物</el-button>
      </template>
    </PageHeader>
    <el-alert v-if="cart" class="list-alert" title="结算只会处理勾选的商品；未勾选的商品、库存与收藏关系保持不变。" type="info" :closable="false" show-icon />
    <el-alert v-if="error" class="list-alert" :title="error" type="error" :closable="false" />
    <AppCard class="list-card">
      <template #header>
        <div class="section-title">
          <h2>{{ cart ? '购物车商品' : '收藏的商品' }}</h2>
          <small class="muted-text">共 {{ rows.length }} 种</small>
        </div>
      </template>
      <el-skeleton v-if="loading" :rows="4" animated />
      <EmptyState v-else-if="!rows.length && !error" :title="cart ? '购物车为空' : '收藏夹为空'"
        :description="cart ? '去逛逛商品，把心仪商品加入购物车。' : '在商品详情页点击收藏，商品会显示在这里。'">
        <el-button type="primary" @click="router.push('/')">浏览商品</el-button>
      </EmptyState>
      <ul v-else class="shopping-list">
        <li v-for="row in rows" :key="row.productId" :class="{ selected: cart && selected.includes(row.productId) }">
          <input v-if="cart" v-model="selected" type="checkbox" :value="row.productId" :disabled="busy" :aria-label="'选择 ' + row.name" />
          <ProductImage class="shopping-thumbnail" :src="row.thumbnailUrl || ''" :alt="row.name" />
          <div class="item-main">
            <RouterLink class="item-title" :to="{ name: 'storefront', query: { product: row.productId } }">{{ row.name }}</RouterLink>
            <div class="item-meta">
              <span class="item-price">¥{{ formatPrice(row.price) }}</span>
              <el-tag size="small" :type="row.status === 'ON_SALE' && row.stock > 0 ? 'success' : 'info'" effect="plain">
                {{ row.status !== 'ON_SALE' ? (row.stock === 0 ? '已下架 · 无货' : '已下架') : (row.stock === 0 ? '无货' : '在售 · 库存 ' + row.stock) }}
              </el-tag>
            </div>
          </div>
          <label v-if="cart" class="qty-control">
            <span>数量</span>
            <input type="number" min="1" step="1" :value="row.quantity" :disabled="busy" @change="quantity(row, $event)" />
          </label>
          <span v-if="cart" class="item-subtotal">小计 ¥{{ formatPrice(lineTotalCents(row) / 100) }}</span>
          <div class="item-actions">
            <el-button v-if="!cart" text type="primary" @click="router.push({ name: 'storefront', query: { product: row.productId } })">查看详情</el-button>
            <el-button v-if="!cart" type="primary" plain size="small" :disabled="busy || row.status !== 'ON_SALE' || row.stock < 1"
              @click="addFavoriteToCart(row)">加入购物车</el-button>
            <el-button size="small" :disabled="busy" @click="remove(row)">{{ cart ? '移除' : '取消收藏' }}</el-button>
          </div>
        </li>
      </ul>
      <template v-if="cart && rows.length" #footer>
        <div class="shopping-actions">
          <span>已选 {{ selected.length }} 种 · <strong class="summary-price">¥{{ formatPrice(totalCents / 100) }}</strong></span>
          <div class="footer-btns">
            <el-button :disabled="busy || !selected.length" @click="move">所选商品转收藏</el-button>
            <el-button type="primary" :disabled="busy || !selectedRows.length" @click="router.push({ name: 'customer-checkout', query: { items: selectedRows.map(row => row.productId) } })">结算所选商品</el-button>
          </div>
        </div>
      </template>
    </AppCard>
    <p class="list-notice">{{ cart ? '转收藏为单向操作：商品从购物车移除并加入收藏夹，不会自动回到购物车。' : '收藏夹不占用库存，也不参与结算；需要购买时可加入购物车或前往商品详情页。' }}</p>
  </main>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import AppCard from '../components/common/AppCard.vue'
import EmptyState from '../components/common/EmptyState.vue'
import PageHeader from '../components/common/PageHeader.vue'
import ProductImage from '../components/common/ProductImage.vue'
import { addOneToCart, commerceApi } from '../api/commerceApi'
import { apiErrorMessage } from '../api/http'
import { formatPrice } from '../utils/format'

const route = useRoute()
const router = useRouter()
const cart = computed(() => route.name === 'customer-cart')
const rows = ref([])
const selected = ref([])
const loading = ref(false)
const busy = ref(false)
const error = ref('')
const selectedRows = computed(() => rows.value.filter(row => selected.value.includes(row.productId)))
const lineTotalCents = row => Math.round(Number(row.price) * 100) * row.quantity
const totalCents = computed(() => selectedRows.value.reduce((sum, row) => sum + lineTotalCents(row), 0))
let loadVersion = 0

async function load() {
  const version = ++loadVersion
  loading.value = true
  error.value = ''
  try {
    const { data } = await (cart.value ? commerceApi.cart() : commerceApi.favorites())
    if (version !== loadVersion) return
    rows.value = data
    selected.value = selected.value.filter(id => rows.value.some(row => row.productId === id))
  } catch (e) { if (version === loadVersion) error.value = apiErrorMessage(e) }
  finally { if (version === loadVersion) loading.value = false }
}

async function act(action) {
  if (busy.value) return
  busy.value = true
  try { await action(); await load() }
  catch (e) { ElMessage.error(apiErrorMessage(e)) }
  finally { busy.value = false }
}

function quantity(row, event) {
  const value = Number(event.target.value)
  if (!Number.isInteger(value) || value < 1 || value > 2147483647) {
    event.target.value = row.quantity
    ElMessage.warning('请输入正整数')
    return
  }
  event.target.value = row.quantity
  return act(() => commerceApi.quantity(row.productId, value))
}

function addFavoriteToCart(row) {
  return act(async () => {
    await addOneToCart(row.productId)
    ElMessage.success('已加入购物车')
  })
}

function remove(row) {
  return act(() => cart.value ? commerceApi.removeCart(row.productId) : commerceApi.removeFavorite(row.productId))
}

function move() { return act(() => commerceApi.move([...selected.value])) }

watch(cart, isCart => {
  rows.value = []
  const items = [route.query.items].flat()
  selected.value = isCart ? items.map(Number).filter(id => Number.isSafeInteger(id) && id > 0) : []
  load()
}, { immediate: true })
</script>

<style scoped>
.list-alert { margin-bottom: 16px; }
.shopping-list { list-style: none; padding: 0; margin: 0; }
.shopping-list li { display: flex; gap: 14px; align-items: center; flex-wrap: wrap; padding: 14px 8px; border-bottom: 1px solid #e1e5ec; }
.shopping-list li:last-child { border-bottom: 0; }
.shopping-list li.selected { background: #f7faff; border-radius: 6px; }
.item-main { flex: 1 1 200px; min-width: 0; display: grid; gap: 6px; }
.item-title { font-weight: 600; color: var(--el-text-color-primary); }
.item-title:hover { color: var(--el-color-primary); }
.item-meta { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; }
.item-price { color: var(--el-color-danger); font-weight: 600; }
.qty-control { display: inline-flex; align-items: center; gap: 6px; font-size: 13px; color: var(--el-text-color-secondary); }
.qty-control input[type="number"] { width: 78px; padding: 4px 8px; border: 1px solid var(--el-border-color); border-radius: 4px; }
.item-subtotal { min-width: 110px; font-weight: 600; color: var(--el-text-color-primary); }
.item-actions { display: flex; gap: 8px; align-items: center; margin-left: auto; }
.shopping-actions { display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: 12px; }
.footer-btns { display: flex; gap: 8px; flex-wrap: wrap; }
.summary-price { color: #b42328; font-size: 18px; }
.list-notice { margin: 14px 0 0; font-size: 13px; color: var(--el-text-color-secondary); }
.shopping-thumbnail.product-image { flex: 0 0 68px; width: 68px; height: 68px; min-height: 0; aspect-ratio: 1; border-radius: 4px; }
.shopping-thumbnail :deep(img) { object-fit: contain; }
.shopping-thumbnail :deep(.product-image-placeholder) { padding: 4px; font-size: 12px; text-align: center; }
</style>
