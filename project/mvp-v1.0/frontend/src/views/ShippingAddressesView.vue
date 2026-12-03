<template>
  <section class="content-width">
    <PageHeader title="收货地址" description="可保存多个地址；下单默认使用默认地址，也可以临时改选。">
      <template v-if="$route.query.checkoutItems" #actions>
        <RouterLink :to="{ name: 'customer-checkout', query: { items: $route.query.checkoutItems } }">返回确认订单</RouterLink>
      </template>
    </PageHeader>
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <el-button type="primary" :disabled="busy" @click="open()">新增地址</el-button>
    <p v-if="!rows.length">暂无收货地址</p>
    <ul class="address-list">
      <li v-for="row in rows" :key="row.id">
        <span>{{ addressText(row) }}</span>
        <el-tag v-if="row.primary">默认</el-tag>
        <el-button v-else :disabled="busy" @click="setDefault(row)">设为默认</el-button>
        <el-button :disabled="busy" @click="open(row)">编辑</el-button>
        <el-button :disabled="busy" @click="remove(row)">删除</el-button>
      </li>
    </ul>
    <AppDialog v-model="dialog" title="收货地址" width="min(520px, 92vw)">
      <AddressForm :address="editing" allow-default @saved="saved" />
      <template #footer><el-button @click="dialog = false">关闭</el-button></template>
    </AppDialog>
  </section>
</template>
<script setup>
import { onMounted, ref } from 'vue'
import { ElMessageBox } from 'element-plus'
import PageHeader from '../components/common/PageHeader.vue'
import AppDialog from '../components/common/AppDialog.vue'
import AddressForm from '../components/AddressForm.vue'
import { commerceApi } from '../api/commerceApi'
import { apiErrorMessage } from '../api/http'
import { addressText } from '../utils/fulfillment'
const rows = ref([])
const error = ref('')
const dialog = ref(false)
const editing = ref(null)
const busy = ref(false)
function open(row = null) { editing.value = row; dialog.value = true }
async function refresh(action) {
  busy.value = true
  error.value = ''
  try { if (action) await action(); rows.value = (await commerceApi.addresses()).data }
  catch (e) { error.value = apiErrorMessage(e) }
  finally { busy.value = false }
}
function saved() { dialog.value = false; refresh() }
function setDefault({ id, recipient, phone, region, detail }) {
  return refresh(() => commerceApi.updateAddress(id, { recipient, phone, region, detail, primary: true }))
}
async function remove(row) {
  try { await ElMessageBox.confirm('确认删除这个地址？已下单的地址不会改变。', '删除地址', { type: 'warning' }) }
  catch { return }
  return refresh(() => commerceApi.deleteAddress(row.id))
}
onMounted(() => refresh())
</script>
<style scoped>
.address-list { list-style: none; padding: 0; }
.address-list li { display: flex; gap: 12px; align-items: center; flex-wrap: wrap; padding: 12px 0; border-bottom: 1px solid var(--el-border-color-light); }
</style>
