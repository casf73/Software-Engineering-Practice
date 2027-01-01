<template>
  <section class="content-width">
    <PageHeader title="认领智能体订单" description="使用订单号与下单邮箱设置密码，接管后补全收货地址并支付。" />
    <el-alert title="如果智能体下单时未提供邮箱，暂无法通过此页面认领，请联系卖家处理。" type="info" :closable="false" />
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <AppCard>
      <el-form label-position="top" @submit.prevent="claim">
        <el-form-item label="订单号"><el-input v-model="form.orderId" placeholder="订单编号" /></el-form-item>
        <el-form-item label="下单邮箱"><el-input v-model="form.email" type="email" autocomplete="email" /></el-form-item>
        <template v-if="!customerSession.customer">
          <el-form-item label="设置登录密码"><el-input v-model="form.password" type="password" show-password autocomplete="new-password" /></el-form-item>
          <el-form-item label="确认密码"><el-input v-model="confirmation" type="password" show-password autocomplete="new-password" /></el-form-item>
          <p><RouterLink :to="{ name: 'customer-login', query: { redirect: route.fullPath } }">已有账号，登录后绑定订单</RouterLink></p>
        </template>
        <el-button type="primary" native-type="submit" :loading="busy">{{ customerSession.customer ? '绑定订单并继续' : '设置密码并认领订单' }}</el-button>
      </el-form>
      <el-alert v-if="username" :title="'登录用户名为 ' + username + '，可在个人资料中修改。'" type="success" :closable="false" />
    </AppCard>
  </section>
</template>
<script setup>
import { reactive, ref, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { agentApi } from '../api/agentApi'
import { commerceApi } from '../api/commerceApi'
import { customerSession, loadCustomerSession } from '../stores/customerSession'
import { apiErrorMessage } from '../api/http'
import PageHeader from '../components/common/PageHeader.vue'
import AppCard from '../components/common/AppCard.vue'
const route = useRoute(), router = useRouter()
const form = reactive({ orderId: String(route.params.id || route.query.order || ''), email: '', password: '' })
const confirmation = ref(''), error = ref(''), busy = ref(false), username = ref('')
onMounted(async () => {
  await loadCustomerSession(true)
  if (customerSession.customer && /^\d+$/.test(form.orderId)) {
    try { await commerceApi.order(Number(form.orderId)); await router.replace({ name: 'customer-payment', params: { id: form.orderId } }) }
    catch { /* A different signed-in account may bind an unclaimed order using its email. */ }
  }
})
async function claim() {
  if (busy.value) return
  error.value = ''
  if (!/^\d+$/.test(form.orderId) || !form.email.trim()) { error.value = '请填写正确的订单号和下单邮箱'; return }
  if (!customerSession.customer && (form.password.length < 8 || form.password.length > 128 || form.password !== confirmation.value)) { error.value = '密码须为 8 至 128 位，且两次输入一致'; return }
  busy.value = true
  try {
    const { data } = await agentApi.claim({ ...form, orderId: Number(form.orderId) })
    username.value = data.username || ''
    await loadCustomerSession(true)
    if (data.username) ElMessage.success('接管成功，登录用户名为 ' + data.username)
    await router.replace({ name: 'customer-payment', params: { id: data.orderId } })
  } catch (failure) { error.value = apiErrorMessage(failure) }
  finally { busy.value = false }
}
</script>
