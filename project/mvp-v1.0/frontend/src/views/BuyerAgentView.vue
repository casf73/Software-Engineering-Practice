<template>
  <main class="content-width shopping-agent">
    <h1>智能体购物对话</h1><p class="muted">告诉购物助手你的需求，查找商品、了解详情并加入购物车。</p>
    <div class="stages"><span>① 商品可发现</span><span>② 购物车</span><span>③ 结算下单</span><span>④ 商家答疑</span></div>
    <div class="agent-grid">
      <section class="panel"><header><strong>购物智能体 · 对话</strong></header>
        <div class="messages" aria-live="polite">
          <div class="message assistant"><b>AI</b><div><small>购物智能体</small><p>你好！告诉我你想买什么，例如用途、预算或偏好的款式。</p></div></div>
          <div v-for="(msg, i) in messages" :key="i" class="message" :class="msg.role"><b>{{ msg.role === 'user' ? '我' : 'AI' }}</b><div><small>{{ msg.role === 'user' ? '我' : '购物智能体' }}</small><p>{{ msg.content }}</p>
            <div v-for="item in msg.products || []" :key="item.id" class="product"><img v-if="item.images?.length" :src="item.images[0]" :alt="item.name"><div><RouterLink :to="{ name: 'storefront', query: { product: item.id } }"><strong>{{ item.name }}</strong></RouterLink><p>¥{{ Number(item.price).toFixed(2) }} · 库存 {{ item.stock }}</p><el-button size="small" type="primary" @click="add(item)">加入购物车</el-button><el-button size="small" @click="favorite(item)">收藏</el-button><RouterLink v-if="item.customizable" :to="{ name:'customization', query:{ product:item.id } }"><el-button size="small">开始定制</el-button></RouterLink></div></div>
            <div v-if="msg.orderContext" class="order-context"><strong>订单 #{{ msg.orderContext.orderId }} 的售后记录</strong><p v-if="!msg.orderContext.cases.length">该订单暂无售后申请。</p><p v-for="entry in msg.orderContext.cases" :key="entry.id">{{ entry.productName }}：{{ supportStatus(entry.status) }} · {{ entry.title }}</p></div>
            <RouterLink v-if="msg.afterSales" :to="msg.orderContext ? {name:'customer-after-sales',params:{id:msg.orderContext.orderId}} : {name:'customer-orders'}"><el-button size="small" type="primary">{{ msg.orderContext ? '查看或申请售后' : '选择订单申请售后' }}</el-button></RouterLink>
            <p v-if="msg.actionResult" class="action-result">{{ msg.actionResult }}</p>
          </div></div>
          <p v-if="busy" class="muted">正在思考…</p>
        </div>
        <form class="composer" @submit.prevent="send"><el-input v-model="question" maxlength="1000" placeholder="说说你的购物需求" :disabled="busy"/><el-button native-type="submit" type="primary" :loading="busy">发送</el-button></form>
      </section>
      <aside><section class="panel"><header><strong>购物小提示</strong></header><div class="panel-body"><p>可以描述商品用途、预算或规格，也可以继续追问。</p><p>推荐基于商城当前商品信息；价格和库存以下单时为准。</p><RouterLink to="/customer/cart">查看购物车 →</RouterLink></div></section></aside>
    </div>
  </main>
</template>
<script setup>
import { ref, reactive } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import http, { apiErrorMessage } from '../api/http'
import { addOneToCart, commerceApi } from '../api/commerceApi'
const router=useRouter(), question=ref(''), messages=ref([]), busy=ref(false)
async function send(){
  const text=question.value.trim(); if(!text || busy.value) return
  const history=messages.value.slice(-12).map(({role,content})=>({role,content}))
  messages.value.push({role:'user',content:text}); question.value=''; busy.value=true
  try {
    const {data}=await http.post('/customer/shopping-agent/chat',{question:text,history},{timeout:30000})
    const reply=reactive({role:'assistant',content:data.answer,products:data.products,orderContext:data.order_context,afterSales:data.after_sales_requested,actionResult:''})
    messages.value.push(reply)
    for(const action of data.actions || []) {
      const product=(data.products || []).find(item=>item.id===action.product_id)
      if(!product) continue
      try {
        if(action.type==='add_cart') { await addOneToCart(product.id); reply.actionResult='已将「'+product.name+'」加入购物车。' }
        else if(action.type==='add_favorite') { await commerceApi.favorite(product.id); reply.actionResult='已收藏「'+product.name+'」。' }
      } catch(failure) { reply.actionResult='操作未完成：'+apiErrorMessage(failure) }
    }
  }
  catch(e){ if(e.response?.status===401){router.push({name:'customer-login',query:{redirect:'/customer/shopping-agent'}});return} messages.value.push({role:'assistant',content:apiErrorMessage(e,'购物助手暂不可用，请稍后重试')}) }
  finally {busy.value=false}
}
const supportLabels={SUBMITTED:'已提交',NEGOTIATING:'协商中',WAITING_RETURN:'等待退货',RECEIVED:'已收货',COMPLETED:'已完成',CANCELLED:'已取消'}
function supportStatus(status){return supportLabels[status] || status}
async function favorite(item){try{await commerceApi.favorite(item.id);ElMessage.success('已收藏')}catch(e){ElMessage.error(apiErrorMessage(e))}}
async function add(item){try{await addOneToCart(item.id);ElMessage.success('已加入购物车')}catch(e){if(e.response?.status===401)router.push({name:'customer-login',query:{redirect:'/customer/shopping-agent'}});else ElMessage.error(apiErrorMessage(e))}}
</script>
<style scoped>
.shopping-agent h1{margin-bottom:8px}.muted,small{color:#8492a6}.stages{display:flex;gap:10px;margin:20px 0;flex-wrap:wrap}.stages span{background:#edf5ff;color:#409eff;border-radius:20px;padding:7px 14px}.agent-grid{display:grid;grid-template-columns:minmax(0,2fr) minmax(220px,1fr);gap:20px}.panel{background:#fff;border:1px solid #e3e8ef;border-radius:4px}.panel header{padding:18px;border-bottom:1px solid #e3e8ef}.panel-body{padding:20px;line-height:1.7}.messages{min-height:350px;padding:20px}.message{display:flex;gap:12px;margin-bottom:22px}.message>b{border-radius:50%;background:#409eff;color:white;width:36px;height:36px;display:grid;place-items:center;flex:none}.message.user>b{background:#718096}.message p{white-space:pre-wrap;line-height:1.6;margin:7px 0}.message>div{min-width:0}.product{display:flex;gap:12px;border:1px solid #e3e8ef;border-radius:5px;padding:10px;margin:10px 0}.product img{width:74px;height:74px;object-fit:cover}.order-context{padding:10px 12px;background:#f5f7fa;border-radius:5px;margin:10px 0}.action-result{color:#348a44}.composer{border-top:1px solid #e3e8ef;padding:16px;display:flex;gap:10px}@media(max-width:760px){.agent-grid{grid-template-columns:1fr}}
</style>
