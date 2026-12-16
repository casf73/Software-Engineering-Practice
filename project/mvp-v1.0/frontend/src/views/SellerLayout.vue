<template>
  <div class="content-width seller-layout">
    <aside class="seller-sidebar" aria-label="卖家后台目录">
      <div class="seller-sidebar-title">卖家工作台</div>
      <el-menu :default-active="activeMenu" @select="selectMenu">
        <el-menu-item v-for="item in menuItems" :key="item.key" :index="item.key">{{ item.label }}</el-menu-item>
      </el-menu>
    </aside>
    <div class="seller-content">
      <RouterView v-slot="{ Component }">
        <component :is="Component" v-if="route.name !== 'seller-dashboard'" />
        <component :is="Component" v-else v-model:active-section="activeSection" />
      </RouterView>
    </div>
  </div>
</template>

<script setup>
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'

const menuItems = [
  { key: 'overview', label: '概览' },
  { key: 'product', label: '商品管理' },
  { key: 'agent-products', label: '商品智能体信息' },
  { key: 'categories', label: '分类管理' },
  { key: 'customers', label: '客户管理' },
  { key: 'orders', label: '订单与发货' },
  { key: 'after-sales', label: '售后管理' },
  { key: 'account', label: '账号管理' },
  { key: 'agent', label: '智能体接入' },
  { key: 'agent-test', label: '接口联调' },
  { key: 'agent-chat', label: '商家智能体答疑' },
]

const route = useRoute()
const router = useRouter()
const activeSection = ref('overview')
const pages = { agent: 'seller-agent', 'agent-products': 'seller-agent-products', 'agent-test': 'seller-agent-test', 'agent-chat': 'seller-agent-chat', orders: 'seller-orders', 'after-sales': 'seller-after-sales' }
const activeMenu = computed(() => Object.keys(pages).find(key => pages[key] === route.name) || activeSection.value)

function selectMenu(key) {
  if (pages[key]) return router.push({ name: pages[key] })
  activeSection.value = key
  if (route.name !== 'seller-dashboard') return router.push({ name: 'seller-dashboard' })
}
</script>
