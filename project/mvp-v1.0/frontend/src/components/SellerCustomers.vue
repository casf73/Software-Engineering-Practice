<template>
  <AppCard>
    <template #header>
      <div class="section-title">
        <h2>注册客户</h2>
        <el-button @click="router.push({ name: 'seller-orders' })">查看订单管理</el-button>
      </div>
    </template>
    <form class="catalog-filters" @submit.prevent="page = 0; loadCustomers()">
      <el-input v-model="query" maxlength="100" clearable placeholder="搜索用户名或联系电话" aria-label="搜索客户" />
      <el-button native-type="submit" type="primary" :loading="loading">搜索</el-button>
      <el-button :disabled="loading" @click="query = ''; page = 0; loadCustomers()">重置</el-button>
    </form>
    <el-alert v-if="loadError" :title="loadError" type="error" :closable="false" />
    <el-table :data="customers" empty-text="暂无注册客户">
      <el-table-column prop="id" label="编号" width="80" />
      <el-table-column prop="username" label="用户名" min-width="130" />
      <el-table-column prop="phone" label="联系电话" min-width="140" />
      <el-table-column label="注册时间" min-width="170"><template #default="{ row }">{{ formatDate(row.createdAt) }}</template></el-table-column>
    </el-table>
    <div class="pager"><el-button :disabled="page === 0 || loading" @click="page--; loadCustomers()">上一页</el-button><span>共 {{ total }} 位 · 第 {{ page + 1 }} 页</span><el-button :disabled="(page + 1) * 20 >= total || loading" @click="page++; loadCustomers()">下一页</el-button></div>
  </AppCard>
</template>
<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import AppCard from './common/AppCard.vue'
import { sellerApi } from '../api/sellerApi'
import { apiErrorMessage } from '../api/http'
import { formatDate } from '../utils/format'

const router = useRouter()
const query = ref(''), page = ref(0), total = ref(0), customers = ref([]), loading = ref(false), loadError = ref('')
let customerRequest = 0
function handleAuth(error) {
  if ([401, 403].includes(error.response?.status)) router.replace('/seller/login')
}
async function loadCustomers() {
  const request = ++customerRequest
  loading.value = true; loadError.value = ''
  try {
    const { data } = await sellerApi.customers({ q: query.value.trim(), page: page.value, size: 20 })
    if (request !== customerRequest) return
    customers.value = data.items; total.value = data.total
  } catch (error) {
    if (request !== customerRequest) return
    customers.value = []; total.value = 0; handleAuth(error)
    loadError.value = apiErrorMessage(error, '客户列表加载失败')
  } finally { if (request === customerRequest) loading.value = false }
}
onMounted(loadCustomers)
</script>
