<template>
  <section>
    <PageHeader :title="titles[mode]" :description="descriptions[mode]">
      <template #actions><el-button v-if="mode !== 'settings'" @click="$router.push('/seller/agent')">接入设置</el-button><el-button v-if="mode === 'settings'" @click="$router.push('/seller/agent-test')">接口联调</el-button><el-button v-if="mode === 'settings'" type="primary" :loading="testing" @click="runTest">测试连接</el-button></template>
    </PageHeader>
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <el-skeleton v-if="loading" :rows="5" animated />
    <template v-else>
      <template v-if="mode === 'settings'">
        <div class="stats"><div><small>接入检查</small><strong>{{ checks.filter(c => c.passed).length }} / 5</strong><small>最近一次自测</small></div><div><small>最近调用</small><strong>{{ calls.length }}</strong><small>已记录的调用</small></div><div><small>接入状态</small><strong>{{ settings.submitted ? '已准备' : '待准备' }}</strong><small>需在平台登记</small></div></div>
        <AppCard title="阶段进度"><div class="stages"><span>① 商品可发现</span><span>② 购物车</span><span>③ 结算下单</span><span>④ 商家智能体</span></div><p class="hint">可按需进行本机接口自测；各阶段以实际验收结果为准。</p></AppCard>
        <AppCard title="接入登记">
          <el-alert title="本机自测使用本地地址；接入老师的平台时填写可访问的 HTTPS 地址。" type="info" :closable="false" show-icon />
          <el-form label-position="top" @submit.prevent="saveSettings">
            <el-form-item label="小组编号"><el-input v-model="settings.group" maxlength="80" /></el-form-item>
            <el-form-item label="商城名称"><el-input v-model="settings.name" maxlength="80" /></el-form-item>
            <el-form-item label="商城对外 HTTPS 地址（本机测试可留空）"><el-input v-model="settings.baseUrl" placeholder="https://你的临时公网地址" /></el-form-item>
            <dl v-for="(path, label) in endpoints" :key="label"><dt>{{ label }}</dt><dd>{{ settings.baseUrl || 'http://localhost:8080' }}{{ path }}</dd></dl>
            <el-form-item label="API Key"><el-input :model-value="settings.apiKey" type="password" show-password readonly /></el-form-item>
            <el-button @click="copy(settings.apiKey)">复制密钥</el-button>
            <el-button type="danger" plain @click="rotate">重置密钥</el-button>
            <el-form-item label="能力标签"><el-select v-model="settings.capabilities" multiple filterable allow-create><el-option v-for="tag in ['商品咨询','定制','售后','规格细节']" :key="tag" :label="tag" :value="tag" /></el-select></el-form-item>
            <el-button native-type="submit" :loading="busy">保存草稿</el-button>
            <el-button @click="runTest" :loading="testing">测试连接</el-button>
            <el-button type="primary" :disabled="!allPassed || testing || busy" @click="submit">提交接入准备</el-button>
          </el-form>
          <el-alert v-if="settings.submitted" title="本地接入准备已完成，可查看和使用本机接口。" type="success" :closable="false" />
        </AppCard>
        <AppCard title="连接自测"><p v-if="!checks.length">尚无本机测试结果。重启后端后，点击“测试连接”重新检查。</p><p v-for="check in checks" :key="check.name"><el-tag :type="check.passed ? 'success' : 'danger'">{{ check.passed ? '通过' : '未通过' }}</el-tag> {{ check.name }} · {{ check.elapsed }} ms {{ check.detail }}</p></AppCard>
        <AppCard title="最近调用"><el-table :data="calls"><el-table-column prop="time" label="时间" /><el-table-column prop="endpoint" label="端点" /><el-table-column prop="status" label="状态码" /><el-table-column prop="elapsed" label="耗时 ms" /></el-table></AppCard>
      </template>
      <template v-else-if="mode === 'products'">
        <el-alert title="信息越完整，越便于智能体检索和回答；图片可使用本机上传路径或 HTTPS 地址。" type="info" :closable="false" show-icon />
        <div class="product-grid"><div><AppCard title="基本信息">
          <el-form label-position="top" @submit.prevent="saveProduct">
            <el-form-item label="商品"><el-select v-model="productId" @change="loadProduct"><el-option v-for="product in products" :key="product.id" :label="product.name + ' #' + product.id" :value="product.id" /></el-select></el-form-item>
            <el-form-item label="SKU"><el-input v-model="information.sku" maxlength="100" /></el-form-item>
            <el-form-item label="纯文本描述"><el-input v-model="information.description" type="textarea" :rows="5" maxlength="20000" show-word-limit /></el-form-item>
            <h3 class="subheading">结构化属性</h3>
            <div v-for="(attribute, index) in attributes" :key="index" class="attribute-row"><el-input v-model="attribute.key" placeholder="属性名称，例如材质" /><el-input v-model="attribute.value" placeholder="属性内容，多个值可填 JSON 文字数组" /><el-button @click="attributes.splice(index, 1)">删除</el-button></div>
            <el-button @click="attributes.push({ key: '', value: '' })">新增属性</el-button>
            <el-form-item label="图片地址（本机上传路径或 HTTPS 地址，每行一张）"><el-input v-model="imageText" type="textarea" :rows="3" /></el-form-item>
            <el-button type="primary" native-type="submit" :disabled="!productId" :loading="busy">保存</el-button>
            <el-button :disabled="!productId" @click="derive">按既有字段重新派生</el-button>
          </el-form>
        </AppCard></div>
        <div><AppCard title="feed 预览"><pre>{{ JSON.stringify(preview, null, 2) }}</pre></AppCard><AppCard title="字段要求"><p>商品编号、名称、价格和库存由商城维护。</p><p>描述使用纯文本，图片可使用本机上传路径或 HTTPS 地址。</p><p>结构化属性用于帮助智能体理解商品。</p></AppCard></div></div>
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
          <el-tabs v-model="testTab"><el-tab-pane v-for="(path, name) in endpoints" :key="name" :label="name" :name="name"><pre>http://localhost:8080{{ path }}</pre><p>{{ protocolNotes[name] }}</p></el-tab-pane><el-tab-pane label="错误码" name="错误码"><el-table :data="errorCodes"><el-table-column prop="status" label="HTTP"/><el-table-column prop="code" label="code"/><el-table-column prop="description" label="含义"/></el-table></el-tab-pane></el-tabs>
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
const descriptions = { settings: '查看本机接口和密钥，按需执行接口自测。', products: '维护商品 SKU、属性、纯文本描述和公网图片。', chat: '根据真实商品与政策回答定制、售后和规格问题。', test: '核对接口响应与协议要求。' }
const endpoints = { '商品 feed': '/api/agent/feed', '购物车': '/carts', '结算会话': '/checkout_sessions', '商家智能体': '/api/agent/chat', '发现文档': '/.well-known/acp.json' }
const protocolNotes = { '商品 feed': 'GET：获取在售商品，价格单位为分。', '购物车': 'POST 创建购物车；可查询、更新和取消。', '结算会话': 'POST 创建和完成结算会话，下单使用幂等键。', '商家智能体': 'POST 提交问题和上下文，返回商家答复。', '发现文档': 'GET 获取协议版本及端点信息。' }
const errorCodes = [{status:401,code:'UNAUTHORIZED',description:'鉴权失败'},{status:400,code:'INVALID_PARAMS',description:'参数不合法'},{status:404,code:'PRODUCT_NOT_FOUND',description:'商品不存在'},{status:409,code:'STOCK_NOT_ENOUGH',description:'库存不足'},{status:404,code:'CART_NOT_FOUND',description:'购物车不存在或已过期'},{status:404,code:'SESSION_NOT_FOUND',description:'结算会话不存在'},{status:500,code:'INTERNAL_ERROR',description:'服务内部错误'}]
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
const checks = computed(() => settings.value.lastTest?.target === 'local' ? settings.value.lastTest.checks || [] : [])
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
function submit() { return operation(async () => { settings.value = (await agentApi.submit()).data; ElMessage.success('本地准备完成，可使用本机接口') }) }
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
.stats {display:grid;grid-template-columns:repeat(3,1fr);gap:12px;margin-bottom:16px}.stats>div{background:#fff;border:1px solid #e4e8ef;border-radius:4px;padding:14px;display:flex;flex-direction:column;gap:8px}.stats small,.hint{color:#9099a8}.stats strong{font-size:18px}.stages{display:flex;gap:8px;flex-wrap:wrap}.stages span{background:#edf5ff;color:#409eff;border-radius:20px;padding:7px 12px}.product-grid{display:grid;grid-template-columns:1.2fr 1fr;gap:16px;margin-top:16px;align-items:start}.subheading{border-top:1px solid #e4e8ef;padding-top:20px;margin-top:24px}@media(max-width:900px){.product-grid,.stats{grid-template-columns:1fr}}

.el-form { max-width: 860px; }
.el-select { width: 100%; }
.attribute-row { display: flex; gap: 8px; margin-bottom: 10px; }
pre { white-space: pre-wrap; overflow-wrap: anywhere; background: #f5f7fa; padding: 16px; }
dd { overflow-wrap: anywhere; margin: 6px 0 12px; }
.chat-message { padding: 14px; margin: 12px 0; background: #f5f7fa; border-radius: 6px; }
.chat-message p { white-space: pre-wrap; }
</style>
