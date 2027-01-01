<template>
  <section class="content-width">
    <PageHeader title="收货地址" description="可维护多个收货地址，其中一个为默认地址；下单时默认带出，也可临时改选。">
      <template #actions>
        <el-button type="primary" :disabled="busy" @click="open()">新增地址</el-button>
        <el-button v-if="$route.query.checkoutItems" @click="router.push({ name: 'customer-checkout', query: { items: $route.query.checkoutItems } })">返回确认订单</el-button>
        <el-button v-else @click="router.push({ name: 'customer-account' })">返回个人中心</el-button>
      </template>
    </PageHeader>
    <p><RouterLink v-if="$route.query.returnTo && String($route.query.returnTo).startsWith('/customer/shop-orders/')" :to="String($route.query.returnTo)">返回收银台选择地址</RouterLink></p>
    <el-alert v-if="error" class="addr-alert" :title="error" type="error" :closable="false" />
    <EmptyState v-if="!rows.length" title="暂无收货地址" description="新增收货地址后，结算下单时将自动选中默认地址。">
      <el-button type="primary" :disabled="busy" @click="open()">新增收货地址</el-button>
    </EmptyState>
    <div v-else class="address-grid">
      <div v-for="row in rows" :key="row.id" class="address-card" :class="{ 'is-default': row.primary }">
        <div class="address-card-head">
          <strong>{{ row.recipient }}</strong>
          <span class="addr-phone">{{ row.phone }}</span>
          <el-tag v-if="row.primary" size="small" type="success" effect="plain">默认地址</el-tag>
        </div>
        <p class="addr-detail">{{ row.region }} {{ row.detail }}</p>
        <div class="address-card-actions">
          <span v-if="row.primary" class="addr-muted">当前默认</span>
          <el-button v-else text type="primary" :disabled="busy" @click="setDefault(row)">设为默认</el-button>
          <el-button text :disabled="busy" @click="open(row)">编辑</el-button>
          <el-button text type="danger" :disabled="busy" @click="remove(row)">删除</el-button>
        </div>
      </div>
    </div>
    <p class="addr-notice">删除默认地址后系统会自动指定其他地址为默认；下单时改选其他地址不改变默认设置。</p>
    <AppDialog v-model="dialog" :title="editing ? '编辑收货地址' : '新增收货地址'" width="min(520px, 92vw)">
      <AddressForm :address="editing" allow-default @saved="saved" />
      <template #footer><el-button @click="dialog = false">关闭</el-button></template>
    </AppDialog>
  </section>
</template>
<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import EmptyState from '../components/common/EmptyState.vue'
import PageHeader from '../components/common/PageHeader.vue'
import AppDialog from '../components/common/AppDialog.vue'
import AddressForm from '../components/AddressForm.vue'
import { commerceApi } from '../api/commerceApi'
import { apiErrorMessage } from '../api/http'
const router = useRouter()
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
.addr-alert { margin-bottom: 16px; }
.address-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(280px, 1fr)); gap: 16px; }
.address-card { display: flex; flex-direction: column; gap: 10px; padding: 16px; border: 1px solid var(--el-border-color-light); border-radius: 6px; background: #fff; }
.address-card.is-default { border-color: var(--el-color-primary-light-5); background: #f8fbff; }
.address-card-head { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.addr-phone, .addr-muted, .addr-notice { color: var(--el-text-color-secondary); font-size: 13px; }
.addr-detail { margin: 0; line-height: 1.6; overflow-wrap: anywhere; }
.address-card-actions { display: flex; align-items: center; gap: 6px; margin-top: auto; padding-top: 8px; border-top: 1px solid var(--el-border-color-lighter); }
.addr-notice { margin: 16px 0 0; }
</style>
