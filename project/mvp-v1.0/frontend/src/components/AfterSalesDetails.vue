<template>
  <article class="case">
    <div class="case-head">
      <h3>售后 #{{ item.id }} · {{ item.productName }}</h3>
      <el-tag size="small" :type="item.status === 'COMPLETED' ? 'success' : (item.status === 'CANCELLED' ? 'info' : 'warning')" effect="plain">
        {{ supportStatuses[item.status] }}
      </el-tag>
    </div>
    <p class="case-meta">订单 #{{ item.orderId }} · 客户：{{ item.customer }}</p>
    <p><strong>{{ item.title }}</strong></p>
    <p class="description">{{ item.description }}</p>
    <div class="evidence">
      <a v-for="(url, i) in item.images" :key="i" :href="url" :download="'售后凭证-' + (i + 1)"><img :src="url" :alt="'售后凭证 ' + (i + 1)" loading="lazy" /></a>
    </div>
    <p v-if="item.resolution">处理结果：{{ resolutions[item.resolution] }}</p>
    <p v-if="item.refundAmount != null">模拟退款 ¥{{ formatPrice(item.refundAmount) }} · 原路退回{{ channels[item.refundChannel] }}</p>
    <ol class="steps"><li v-for="(step, i) in item.timeline" :key="i">{{ supportStatuses[step.status] }} · {{ formatDateTime(step.time) }}</li></ol>
    <slot />
  </article>
</template>
<script setup>
import { channels, resolutions, supportStatuses } from '../utils/fulfillment'
import { formatDateTime, formatPrice } from '../utils/format'
defineProps({ item: { type: Object, required: true } })
</script>
<style scoped>
.case { border: 1px solid var(--el-border-color-light); padding: 14px; margin: 10px 0; border-radius: 6px; overflow-wrap: anywhere; background: #fff; }
.case-head { display: flex; align-items: center; justify-content: space-between; gap: 10px; flex-wrap: wrap; }
.case-meta { color: var(--el-text-color-secondary); font-size: 13px; }
.case h3, .case p { margin: 6px 0; }
.description { white-space: pre-wrap; }
.evidence { display: flex; gap: 8px; flex-wrap: wrap; }
.evidence img { width: 84px; height: 84px; object-fit: contain; border: 1px solid var(--el-border-color-light); }
.steps { padding-inline-start: 24px; color: var(--el-text-color-secondary); }
</style>
