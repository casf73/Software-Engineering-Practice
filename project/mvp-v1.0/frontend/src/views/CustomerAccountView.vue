<template>
  <div class="content-width customer-account-page">
    <PageHeader title="个人资料" description="查看账号资料并管理收货地址。">
      <template #actions><el-button @click="router.push({ name: 'customer-addresses' })">收货地址</el-button><el-button :loading="loading" @click="load">刷新</el-button><el-button @click="router.push('/')">继续浏览</el-button><el-button :loading="loggingOut" @click="logout">退出客户账号</el-button></template>
    </PageHeader>
    <el-alert v-if="loadError" :title="loadError" type="error" :closable="false" />
    <AppCard v-if="customerSession.customer">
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
const loading = ref(false), loggingOut = ref(false), loadError = ref('')
async function load() {
  if (loading.value) return
  loading.value = true; loadError.value = ''
  try {
    if (!await loadCustomerSession(true)) { router.replace('/customer/login'); return }
  } catch (error) {
    if (error.response?.status === 401) { clearCustomerSession(); router.replace('/customer/login') }
    else loadError.value = apiErrorMessage(error, '资料加载失败，请重试')
  } finally { loading.value = false }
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
