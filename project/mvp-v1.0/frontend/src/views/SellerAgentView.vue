<template>
  <section>
    <PageHeader :title="titles[mode]" :description="descriptions[mode]" />
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <el-skeleton v-if="loading" :rows="5" animated />
    <template v-else>
      <template v-if="mode === 'settings'">
        <AppCard title="接入登记">
          <el-form label-position="top" @submit.prevent="saveSettings">
            <el-form-item label="小组编号"><el-input v-model="settings.group" maxlength="80" /></el-form-item>
            <el-form-item label="商城名称"><el-input v-model="settings.name" maxlength="80" /></el-form-item>
            <el-form-item label="商城公网 HTTPS 地址"><el-input v-model="settings.baseUrl" placeholder="https://shop.example.com" /></el-form-item>
            <dl v-for="(path, label) in endpoints" :key="label"><dt>{{ label }}</dt><dd>{{ settings.baseUrl }}{{ path }}</dd></dl>
            <el-form-item label="API Key"><el-input :model-value="settings.apiKey" type="password" show-password readonly /></el-form-item>
            <el-button @click="copy(settings.apiKey)">复制密钥</el-button>
            <el-button type="danger" plain @click="rotate">重置密钥</el-button>
            <el-form-item label="能力标签"><el-select v-model="settings.capabilities" multiple filterable allow-create><el-option v-for="tag in ['商品咨询','定制','售后','规格细节']" :key="tag" :label="tag" :value="tag" /></el-select></el-form-item>
            <el-button native-type="submit" :loading="busy">保存草稿</el-button>
            <el-button @click="runTest" :loading="testing">测试连接</el-button>
            <el-button type="primary" :disabled="!allPassed || testing || busy" @click="submit">提交接入准备</el-button>
          </el-form>
          <el-alert v-if="settings.submitted" title="本地接入准备已完成，请将登记信息提交到平台商家接入页面。" type="success" :closable="false" />
        </AppCard>
        <AppCard title="连接自测"><p v-if="!checks.length">保存公网地址后执行测试连接。</p><p v-for="check in checks" :key="check.name"><el-tag :type="check.passed ? 'success' : 'danger'">{{ check.passed ? '通过' : '未通过' }}</el-tag> {{ check.name }} · {{ check.elapsed }} ms {{ check.detail }}</p></AppCard>
        <AppCard title="最近调用"><el-table :data="calls"><el-table-column prop="time" label="时间" /><el-table-column prop="endpoint" label="端点" /><el-table-column prop="status" label="状态码" /><el-table-column prop="elapsed" label="耗时 ms" /></el-table></AppCard>
      </template>
      <template v-else-if="mode === 'products'">
        <AppCard title="商品智能体信息">
          <el-form label-position="top" @submit.prevent="saveProduct">
            <el-form-item label="商品"><el-select v-model="productId" @change="loadProduct"><el-option v-for="product in products" :key="product.id" :label="product.name + ' #' + product.id" :value="product.id" /></el-select></el-form-item>
            <el-form-item label="SKU"><el-input v-model="information.sku" maxlength="100" /></el-form-item>
            <el-form-item label="纯文本描述"><el-input v-model="information.description" type="textarea" :rows="5" maxlength="20000" show-word-limit /></el-form-item>
            <h3>结构化属性</h3>
            <div v-for="(attribute, index) in attributes" :key="index" class="attribute-row"><el-input v-model="attribute.key" placeholder="属性名称，例如材质" /><el-input v-model="attribute.value" placeholder="属性内容，多个值可填 JSON 文字数组" /><el-button @click="attributes.splice(index, 1)">删除</el-button></div>
            <el-button @click="attributes.push({ key: '', value: '' })">新增属性</el-button>
            <el-form-item label="公网 HTTPS 图片地址，每行一张"><el-input v-model="imageText" type="textarea" :rows="3" /></el-form-item>
            <el-button type="primary" native-type="submit" :disabled="!productId" :loading="busy">保存</el-button>
            <el-button :disabled="!productId" @click="derive">按既有字段重新派生</el-button>
          </el-form>
        </AppCard>
        <AppCard title="feed 预览"><pre>{{ JSON.stringify(preview, null, 2) }}</pre></AppCard>
      </template>
      <template v-else-if="mode === 'chat'">
        <AppCard title="商家智能体答疑">
          <el-select v-model="chatProduct" clearable placeholder="选择问题涉及的商品"><el-option v-for="product in products" :key="product.id" :label="product.name" :value="String(product.id)" /></el-select>
          <div v-for="(message, index) in history" :key="index" class="chat-message"><strong>{{ message.role === 'user' ? '问题' : '商家智能体' }}</strong><p>{{ message.content }}</p></div>
          <el-form @submit.prevent="ask"><el-input v-model="question" maxlength="2000" placeholder="询问定制、售后或商品规格" /><el-button native-type="submit" type="primary" :loading="busy">发送</el-button></el-form>
        </AppCard>
      </template>
      <template v-else>
        <AppCard title="接入自测与协议对照">
          <p>请求头使用 Authorization: Bearer &lt;API Key&gt; 和 API-Version: 2026-11-19，POST 另带 UUID 格式的 Idempotency-Key。</p>
          <el-button @click="runTest" :loading="testing">执行连接测试</el-button>
          <el-tabs v-model="testTab"><el-tab-pane v-for="(path, name) in endpoints" :key="name" :label="name" :name="name"><pre>{{ settings.baseUrl }}{{ path }}</pre></el-tab-pane></el-tabs>
          <p v-for="check in checks" :key="check.name"><el-tag :type="check.passed ? 'success' : 'danger'">{{ check.passed ? '通过' : '未通过' }}</el-tag> {{ check.name }} {{ check.detail }}</p>
          <el-alert title="执行请求会真实创建、修改或取消智能体资源，请核对请求内容。" type="info" :closable="false" />
          <el-form label-position="top" @submit.prevent="invoke">
            <el-form-item label="方法"><el-select v-model="requestMethod"><el-option v-for="method in ['GET','POST','PUT']" :key="method" :label="method" :value="method" /></el-select></el-form-item>
            <el-form-item label="协议路径"><el-input v-model="requestPath" placeholder="/api/agent/feed?page=1&size=50" /></el-form-item>
            <el-form-item label="幂等键"><el-input v-model="requestKey" /><el-button @click="requestKey = cryptoId()">生成新键</el-button></el-form-item>
            <el-form-item label="JSON 请求体"><el-input v-model="requestBody" type="textarea" :rows="6" /></el-form-item>
            <el-button type="primary" native-type="submit" :loading="busy">执行接口请求</el-button>
          </el-form>
          <pre v-if="requestResult">{{ JSON.stringify(requestResult, null, 2) }}</pre>
          <p>完整下单验收需创建结算会话并完成下单，再用同一幂等键重复提交，核对订单唯一、库存只扣一次，最后在商城补地址和支付。</p>
          <p>服务端错误包含 type、code、message、param，界面会显示具体失败原因。</p>
        </AppCard>
      </template>
    </template>
  </section>
</template>
<script setup>
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { agentApi } from '../api/agentApi'
import { sellerApi } from '../api/sellerApi'
import { apiErrorMessage } from '../api/http'
import AppCard from '../components/common/AppCard.vue'
import PageHeader from '../components/common/PageHeader.vue'
const route = useRoute()
const mode = computed(() => route.meta.agentMode || 'settings')
const titles = { settings: '智能体接入', products: '商品智能体信息', chat: '商家智能体答疑', test: '接入自测与协议对照' }
const descriptions = { settings: '保存接口地址与密钥，测试连接后登记平台。', products: '维护商品 SKU、属性、纯文本描述和公网图片。', chat: '根据真实商品与政策回答定制、售后和规格问题。', test: '核对接口响应与协议要求。' }
const endpoints = { '商品 feed': '/api/agent/feed', '购物车': '/carts', '结算会话': '/checkout_sessions', '商家智能体': '/api/agent/chat', '发现文档': '/.well-known/acp.json' }
const settings = ref({ capabilities: [] }), products = ref([]), calls = ref([]), preview = ref({})
const productId = ref(), information = ref({ sku: '', description: '' }), attributes = ref([]), imageText = ref('')
const question = ref(''), chatProduct = ref(''), history = ref([]), sessionId = crypto.randomUUID()
const requestMethod = ref('GET'), requestPath = ref('/api/agent/feed?page=1&size=50'), requestKey = ref(crypto.randomUUID()), requestBody = ref('{}'), requestResult = ref(null)
function cryptoId() { return crypto.randomUUID() }
function invoke() { return operation(async () => {
  const body = JSON.parse(requestBody.value)
  if (!body || Array.isArray(body) || typeof body !== 'object') throw new Error('请求体须为 JSON 对象')
  requestResult.value = (await agentApi.invoke({ method: requestMethod.value, path: requestPath.value, key: requestKey.value, body })).data
}) }
const loading = ref(false), busy = ref(false), testing = ref(false), error = ref(''), testTab = ref('商品 feed')
const checks = computed(() => settings.value.lastTest?.checks || [])
const allPassed = computed(() => checks.value.length === 5 && checks.value.every(check => check.passed))
async function operation(work) {
  if (busy.value) return
  busy.value = true; error.value = ''
  try { await work() } catch (failure) { error.value = apiErrorMessage(failure) } finally { busy.value = false }
}
async function load() {
  loading.value = true; error.value = ''
  try {
    settings.value = (await agentApi.settings()).data
    products.value = (await sellerApi.products({ page: 0, size: 100 })).data.items
    calls.value = (await agentApi.calls()).data
    if (products.value.length) { productId.value = Number(route.query.product) || products.value[0].id; if (mode.value === 'products') await loadProduct() }
  } catch (failure) { error.value = apiErrorMessage(failure) } finally { loading.value = false }
}
async function loadProduct() {
  error.value = ''; preview.value = {}
  try {
    const { data } = await agentApi.information(productId.value)
    information.value = { sku: data.sku || '', description: data.description || '' }
    attributes.value = Object.entries(data.attributes || {}).map(([key, value]) => ({ key, value: Array.isArray(value) ? JSON.stringify(value) : value }))
    imageText.value = (data.images || []).join('\n')
    preview.value = (await agentApi.preview(productId.value)).data
  } catch (failure) { error.value = apiErrorMessage(failure) }
}
function productPayload() {
  const values = {}
  for (const attribute of attributes.value) {
    if (!attribute.key.trim()) throw new Error('请填写属性名称')
    if (Object.hasOwn(values, attribute.key.trim())) throw new Error('属性名称不能重复')
    const text = attribute.value.trim()
    values[attribute.key.trim()] = text.startsWith('[') ? JSON.parse(text) : text
  }
  return { ...information.value, attributes: values, images: imageText.value.split('\n').map(value => value.trim()).filter(Boolean) }
}
function saveProduct() { return operation(async () => { preview.value = (await agentApi.saveInformation(productId.value, productPayload())).data; ElMessage.success('已保存，feed 已更新') }) }
function derive() { return operation(async () => { await agentApi.saveInformation(productId.value, { sku: '', description: '', attributes: {}, images: [] }); await loadProduct() }) }
function saveSettings() { return operation(async () => { settings.value = (await agentApi.saveSettings(settings.value)).data; ElMessage.success('草稿已保存') }) }
async function rotate() {
  try { await ElMessageBox.confirm('重置后原密钥立即失效，需要重新登记平台。', '重置密钥') } catch { return }
  await operation(async () => { settings.value = (await agentApi.rotateKey()).data; ElMessage.success('密钥已重置') })
}
async function copy(value) { try { await navigator.clipboard.writeText(value); ElMessage.success('已复制') } catch { ElMessage.warning('复制失败，请手动复制') } }
async function runTest() {
  if (testing.value || busy.value) return
  testing.value = true; error.value = ''
  try {
    settings.value.lastTest = (await agentApi.test()).data
    calls.value = (await agentApi.calls()).data
  } catch (failure) { error.value = apiErrorMessage(failure) } finally { testing.value = false }
}
function submit() { return operation(async () => { settings.value = (await agentApi.submit()).data; ElMessage.success('本地准备完成，请将同一份信息登记到平台商家接入页面') }) }
function ask() { return operation(async () => {
  if (!question.value.trim()) throw new Error('请填写问题')
  const text = question.value.trim()
  const { data } = await agentApi.chat({ session_id: sessionId, question: text, context: { product_id: chatProduct.value, history: history.value.slice(-20) } })
  history.value.push({ role: 'user', content: text }, { role: 'assistant', content: data.answer })
  question.value = ''
}) }
watch(mode, load, { immediate: true })
</script>
<style scoped>
.el-form { max-width: 860px; }
.el-select { width: 100%; }
.attribute-row { display: flex; gap: 8px; margin-bottom: 10px; }
pre { white-space: pre-wrap; overflow-wrap: anywhere; background: #f5f7fa; padding: 16px; }
dd { overflow-wrap: anywhere; margin: 6px 0 12px; }
.chat-message { padding: 14px; margin: 12px 0; background: #f5f7fa; border-radius: 6px; }
.chat-message p { white-space: pre-wrap; }
</style>
