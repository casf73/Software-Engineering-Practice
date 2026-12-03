<template>
  <el-form label-position="top" @submit.prevent="save">
    <el-form-item label="收货人"><el-input v-model="form.recipient" maxlength="80" /></el-form-item>
    <el-form-item label="手机号"><el-input v-model="form.phone" maxlength="30" /></el-form-item>
    <el-form-item label="所在地区"><el-input v-model="form.region" maxlength="200" /></el-form-item>
    <el-form-item label="详细地址"><el-input v-model="form.detail" maxlength="200" /></el-form-item>
    <el-checkbox v-if="allowDefault" v-model="form.primary" :disabled="address?.primary">设为默认地址</el-checkbox>
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <div class="address-submit"><el-button native-type="submit" type="primary" :loading="busy">保存地址</el-button></div>
  </el-form>
</template>
<script setup>
import { reactive, ref, watch } from 'vue'
import { commerceApi } from '../api/commerceApi'
import { apiErrorMessage } from '../api/http'
const props = defineProps({ address: Object, allowDefault: Boolean })
const emit = defineEmits(['saved'])
const form = reactive({})
const busy = ref(false)
const error = ref('')
watch(() => props.address, value => {
  const { recipient = '', phone = '', region = '', detail = '', primary = false } = value || {}
  Object.assign(form, { recipient, phone, region, detail, primary })
  error.value = ''
}, { immediate: true })
async function save() {
  if (busy.value) return
  if (!['recipient','phone','region','detail'].every(key => form[key].trim())) {
    error.value = '请填写完整的收货地址'
    return
  }
  busy.value = true
  error.value = ''
  try {
    const { data } = props.address?.id ? await commerceApi.updateAddress(props.address.id, form) : await commerceApi.addAddress(form)
    emit('saved', data)
  } catch (e) { error.value = apiErrorMessage(e) }
  finally { busy.value = false }
}
</script>
<style scoped>.address-submit { margin-top: 12px; }</style>
