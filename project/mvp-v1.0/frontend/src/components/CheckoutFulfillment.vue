<template>
  <fieldset class="fulfillment">
    <legend>收货与支付</legend>
    <p v-if="loading">正在加载收货地址…</p>
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <label v-if="addresses.length" class="choice">收货地址
      <select class="native-select" v-model="addressId" :disabled="disabled" @change="publish">
        <option v-for="address in addresses" :key="address.id" :value="address.id">
          {{ address.primary ? '默认 · ' : '' }}{{ addressText(address) }}
        </option>
      </select>
    </label>
    <small v-if="addresses.length">改选地址只用于本笔订单，账号默认地址保持原值。</small>
    <el-button v-if="!loading && !adding" :disabled="disabled" @click="startAdding">{{ addresses.length ? '新增其他地址' : '新增收货地址' }}</el-button>
    <div v-if="adding" class="inline-address">
      <AddressForm @saved="addressSaved" />
      <el-button text @click="stopAdding">关闭新增地址</el-button>
    </div>
    <label class="choice">支付方式
      <select class="native-select" v-model="channel" :disabled="disabled" @change="publish">
        <option v-for="(label, key) in channels" :key="key" :value="key">{{ label }}</option>
      </select>
    </label>
    <small>提交后进入待支付，须在 24 小时内完成模拟支付。</small>
  </fieldset>
</template>
<script setup>
import { onMounted, ref } from 'vue'
import { commerceApi } from '../api/commerceApi'
import { apiErrorMessage } from '../api/http'
import { addressText, channels } from '../utils/fulfillment'
import AddressForm from './AddressForm.vue'
defineProps({ disabled: Boolean })
const emit = defineEmits(['update:modelValue'])
const addresses = ref([])
const loading = ref(true)
const adding = ref(false)
const error = ref('')
const addressId = ref(null)
const channel = ref('ALIPAY')
function publish() { emit('update:modelValue', !adding.value && addressId.value ? { addressId: addressId.value, channel: channel.value } : null) }
function startAdding() { adding.value = true; publish() }
function stopAdding() { adding.value = false; publish() }
function addressSaved(address) {
  addresses.value.push(address)
  addressId.value = address.id
  error.value = ''
  stopAdding()
}
onMounted(async () => {
  publish()
  try {
    addresses.value = (await commerceApi.addresses()).data
    addressId.value = (addresses.value.find(address => address.primary) || addresses.value[0])?.id ?? null
    publish()
  } catch (e) { error.value = apiErrorMessage(e) }
  finally { loading.value = false }
})
</script>
<style scoped>
.fulfillment { min-width: 0; margin: 16px 0; padding: 12px; border: 1px solid var(--el-border-color); border-radius: 6px; }
.choice { display: grid; gap: 6px; margin: 10px 0; }
.inline-address { margin: 12px 0; }
</style>
