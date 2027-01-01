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
    <AppCard v-if="customerSession.customer" title="账号资料">
      <el-form label-position="top" @submit.prevent="saveProfile">
        <el-form-item label="用户名"><el-input v-model="profile.username" maxlength="32" /></el-form-item>
        <el-form-item label="联系电话"><el-input v-model="profile.phone" maxlength="30" /></el-form-item>
        <el-form-item label="邮箱"><el-input v-model="profile.email" type="email" maxlength="254" /></el-form-item>
        <el-button native-type="submit" type="primary" :loading="savingProfile">保存账号资料</el-button>
      </el-form>
    </AppCard>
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
import { onMounted, ref, reactive } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import AppCard from '../components/common/AppCard.vue'
import PageHeader from '../components/common/PageHeader.vue'
import { customerApi } from '../api/customerApi'
import { agentApi } from '../api/agentApi'
import { apiErrorMessage } from '../api/http'
import { customerSession, loadCustomerSession, clearCustomerSession } from '../stores/customerSession'

const router = useRouter()
const profile = reactive({ username: '', phone: '', email: '' }), savingProfile = ref(false)
async function saveProfile() {
  if (savingProfile.value) return
  savingProfile.value = true
  try { await agentApi.profile(profile); await loadCustomerSession(true); ElMessage.success('账号资料已更新') }
  catch (failure) { ElMessage.error(apiErrorMessage(failure)) }
  finally { savingProfile.value = false }
}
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
