<template>
  <section class="content-width agent-cart">
    <PageHeader title="智能体购物车" description="查看购物智能体为你整理的商品和估算金额。" />
    <el-skeleton v-if="loading" :rows="4" animated />
    <el-alert v-else-if="error" :title="error" type="warning" :closable="false" />
    <AppCard v-else title="商品明细">
      <p v-if="!cart.line_items?.length">购物车暂时没有商品。</p>
      <el-table v-else :data="cart.line_items">
        <el-table-column label="商品"><template #default="{ row }"><RouterLink :to="{name:'storefront',query:{product:row.item.id}}">{{ row.item.name }}</RouterLink></template></el-table-column>
        <el-table-column label="单价"><template #default="{ row }">¥{{ money(row.item.unit_amount) }}</template></el-table-column>
        <el-table-column prop="quantity" label="数量" />
        <el-table-column label="小计"><template #default="{ row }">¥{{ money(row.totals?.[0]?.amount) }}</template></el-table-column>
      </el-table>
      <p>估算合计：¥{{ money(cart.totals?.find(t => t.type === 'total')?.amount) }}</p>
      <p class="hint">这是智能体购物车。请返回智能体对话继续下单，或前往商城选择商品。</p>
      <RouterLink to="/">返回商城</RouterLink>
    </AppCard>
  </section>
</template>
<script setup>
import { ref, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import http, { apiErrorMessage } from '../api/http'
import PageHeader from '../components/common/PageHeader.vue'
import AppCard from '../components/common/AppCard.vue'
const route=useRoute(), loading=ref(true), error=ref(''), cart=ref({})
const money=value=>(Number(value || 0)/100).toFixed(2)
onMounted(async()=>{try{cart.value=(await http.get('/public/agent-carts/'+encodeURIComponent(route.params.id))).data}catch(e){error.value=apiErrorMessage(e,'购物车不存在或已过期')}finally{loading.value=false}})
</script>
<style scoped>
.hint { color:#8492a6; }
</style>
