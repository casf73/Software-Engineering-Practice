<template>
  <el-form ref="formRef" :model="form" :rules="rules" label-position="top" @submit.prevent="save">
    <el-form-item label="收货人" prop="recipient"><el-input v-model="form.recipient" maxlength="80" /></el-form-item>
    <el-form-item label="手机号" prop="phone"><el-input v-model="form.phone" type="tel" maxlength="30" /></el-form-item>
    <el-form-item label="所在地区" prop="region"><el-input v-model="form.region" maxlength="200" /></el-form-item>
    <el-form-item label="详细地址" prop="detail"><el-input v-model="form.detail" maxlength="200" /></el-form-item>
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
const formRef = ref()
const rules = {
  recipient: [{ required: true, whitespace: true, message: '请填写收货人姓名', trigger: 'blur' }],
  phone: [
    { required: true, whitespace: true, message: '请填写手机号', trigger: 'blur' },
    { pattern: /^(?=.*[0-9])[0-9+() -]{6,30}$/, message: '手机号格式不正确，请检查号码（例如 13800138000）', trigger: 'blur' },
  ],
  region: [{ required: true, whitespace: true, message: '请填写所在地区', trigger: 'blur' }],
  detail: [{ required: true, whitespace: true, message: '请填写详细地址', trigger: 'blur' }],
}
const busy = ref(false)
const error = ref('')
watch(() => props.address, value => {
  const { recipient = '', phone = '', region = '', detail = '', primary = false } = value || {}
  Object.assign(form, { recipient, phone, region, detail, primary })
  error.value = ''
  formRef.value?.clearValidate()
}, { immediate: true })
async function save() {
  if (busy.value) return
  busy.value = true
  error.value = ''
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) {
    busy.value = false
    return
  }
  try {
    const { data } = props.address?.id ? await commerceApi.updateAddress(props.address.id, form) : await commerceApi.addAddress(form)
    emit('saved', data)
  } catch (e) { error.value = apiErrorMessage(e) }
  finally { busy.value = false }
}
</script>
<style scoped>.address-submit { margin-top: 12px; }</style>
