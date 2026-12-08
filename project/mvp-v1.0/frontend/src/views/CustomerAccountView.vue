<template>
  <div class="content-width customer-account-page">
    <PageHeader title="个人中心" description="查看个人资料，快捷管理收货地址与我的订单。">
      <template #actions>
        <el-button type="primary" @click="router.push({ name: 'customer-orders' })">我的订单</el-button>
        <el-button @click="router.push({ name: 'customer-addresses' })">收货地址</el-button>
        <el-button @click="router.push('/')">继续浏览</el-button>
        <el-button :loading="loggingOut" @click="logout">退出客户账号</el-button>
      </template>
    </PageHeader>
    <AppCard v-if="customerSession.customer">
      <template #header><h2>个人资料</h2></template>
      <dl class="customer-profile-list">
        <div><dt>用户名</dt><dd>{{ customerSession.customer.username }}</dd></div>
        <div><dt>联系电话</dt><dd>{{ customerSession.customer.phone }}</dd></div>
      </dl>
    </AppCard>
  </div>
</template>
<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import AppCard from '../components/common/AppCard.vue'
import PageHeader from '../components/common/PageHeader.vue'
import { customerApi } from '../api/customerApi'
import { apiErrorMessage } from '../api/http'
import { customerSession, loadCustomerSession, clearCustomerSession } from '../stores/customerSession'

const router = useRouter()
const loggingOut = ref(false)
async function load() {
  try {
    if (!await loadCustomerSession(true)) router.replace('/customer/login')
  } catch (error) {
    if (error.response?.status === 401) { clearCustomerSession(); router.replace('/customer/login') }
  }
}
async function logout() {
  if (loggingOut.value) return
  loggingOut.value = true
  try { await customerApi.logout(); clearCustomerSession(); ElMessage.success('已退出客户账号'); router.replace('/') }
  catch (error) { ElMessage.error(apiErrorMessage(error, '退出失败，请重试')) }
  finally { loggingOut.value = false }
}
onMounted(load)
</script>
