import { createRouter, createWebHistory } from 'vue-router'
import { loadCustomerSession } from '../stores/customerSession'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/agent/cart/:id', name: 'agent-cart-view', component: () => import('../views/AgentCartView.vue') },
    { path: '/customer/shopping-agent', name: 'buyer-agent', component: () => import('../views/BuyerAgentView.vue'), meta: { customerOnly: true } },
    { path: '/customer/claim', name: 'agent-claim', component: () => import('../views/AgentClaimView.vue') },
    { path: '/customer/shop-orders/:id', name: 'agent-order-link', component: () => import('../views/AgentClaimView.vue') },
    { path: '/', name: 'storefront', component: () => import('../views/StorefrontView.vue') },
    { path: '/customization', name: 'customization', component: () => import('../views/CustomizationView.vue') },
    { path: '/customer/login', name: 'customer-login', component: () => import('../views/CustomerAuthView.vue') },
    { path: '/customer/register', name: 'customer-register', component: () => import('../views/CustomerAuthView.vue') },
    { path: '/customer/account', name: 'customer-account', component: () => import('../views/CustomerAccountView.vue'), meta: { customerOnly: true } },
    { path: '/customer/cart', name: 'customer-cart', component: () => import('../views/ShoppingListView.vue'), meta: { customerOnly: true } },
    { path: '/customer/checkout', name: 'customer-checkout', component: () => import('../views/CheckoutView.vue'), meta: { customerOnly: true } },
    { path: '/customer/favorites', name: 'customer-favorites', component: () => import('../views/ShoppingListView.vue'), meta: { customerOnly: true } },
    { path: '/customer/shop-orders', name: 'customer-orders', component: () => import('../views/ShopOrdersView.vue'), meta: { customerOnly: true } },
    { path: '/customer/addresses', name: 'customer-addresses', component: () => import('../views/ShippingAddressesView.vue'), meta: { customerOnly: true } },
    { path: '/customer/shop-orders/:id/pay', name: 'customer-payment', component: () => import('../views/CashierView.vue'), meta: { customerOnly: true } },
    { path: '/customer/shop-orders/:id/after-sales', name: 'customer-after-sales', component: () => import('../views/AfterSalesView.vue'), meta: { customerOnly: true } },
    { path: '/seller/login', name: 'seller-login', component: () => import('../views/SellerLoginView.vue'), meta: { sellerArea: true } },
    {
      path: '/seller',
      component: () => import('../views/SellerLayout.vue'),
      meta: { sellerArea: true },
      children: [
        { path: 'agent', name: 'seller-agent', component: () => import('../views/SellerAgentView.vue'), meta: { agentMode: 'settings' } },
        { path: 'agent-products', name: 'seller-agent-products', component: () => import('../views/SellerAgentView.vue'), meta: { agentMode: 'products' } },
        { path: 'agent-test', name: 'seller-agent-test', component: () => import('../views/SellerAgentView.vue'), meta: { agentMode: 'test' } },
        { path: 'agent-chat', name: 'seller-agent-chat', component: () => import('../views/SellerAgentView.vue'), meta: { agentMode: 'chat' } },
        { path: 'dashboard', name: 'seller-dashboard', component: () => import('../views/SellerDashboardView.vue') },
        { path: 'shop-orders', name: 'seller-orders', component: () => import('../views/ShopOrdersView.vue'), props: { seller: true } },
        { path: 'after-sales', name: 'seller-after-sales', component: () => import('../views/AfterSalesView.vue'), props: { seller: true } },
      ],
    },
  ],
  scrollBehavior: () => ({ top: 0 }),
})
router.beforeEach(async to => {
  if (!to.meta.customerOnly) return true
  try { if (await loadCustomerSession(true)) return true } catch { /* 登录页允许重新建立会话 */ }
  return { name: 'customer-login', query: { redirect: to.fullPath } }
})
export default router
