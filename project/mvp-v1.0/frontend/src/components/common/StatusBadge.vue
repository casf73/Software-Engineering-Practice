<template><el-tag :type="tagType" effect="plain">{{ label }}</el-tag></template>
<script setup>
import { computed } from 'vue'
import { productLabel, productTagType } from '../../utils/status'
const props = defineProps({ status: { type: String, required: true }, kind: { type: String, default: 'product' } })
const label = computed(() => productLabel(props.status))
const tagType = computed(() => productTagType(props.status))
</script>

