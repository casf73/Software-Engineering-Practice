import http from './http'

export async function addOneToCart(productId) {
  const { data } = await commerceApi.cart()
  const item = data.find(row => row.productId === productId)
  return commerceApi.quantity(productId, (item?.quantity ?? 0) + 1)
}

export const commerceApi = {
  // 购物车
  cart: () => http.get('/customer/cart'),
  quantity: (productId, quantity) => http.put(`/customer/cart/${productId}`, { quantity }),
  removeCart: productId => http.delete(`/customer/cart/${productId}`),
  move: productIds => http.post('/customer/cart/favorites', { productIds }),

  // 收藏夹
  favorites: () => http.get('/customer/favorites'),
  favorite: productId => http.put(`/customer/favorites/${productId}`),
  removeFavorite: productId => http.delete(`/customer/favorites/${productId}`),

  // 下单
  checkout: (productIds, requestId, fulfillment) => http.post('/customer/checkout', { requestId, productIds, ...fulfillment }),
  customOrder: (productId, design, requestId, fulfillment) =>
    http.post(`/customer/products/${productId}/custom-orders`, { requestId, design, ...fulfillment }),
  customization: productId => http.get(`/public/products/${productId}/customization`),

  // 卖家定制设置
  sellerCustomization: productId => http.get(`/seller/products/${productId}/customization`),
  configure: (productId, settings) => http.put(`/seller/products/${productId}/customization`, settings),

  addresses: () => http.get('/customer/addresses'),
  addAddress: data => http.post('/customer/addresses', data),
  updateAddress: (id, data) => http.put('/customer/addresses/' + id, data),
  deleteAddress: id => http.delete('/customer/addresses/' + id),
  order: id => http.get('/customer/shop-orders/' + id),
  pay: (id, result, channel) => http.post('/customer/shop-orders/' + id + '/payment', { result, channel }),
  ship: (id, data) => http.put('/seller/shop-orders/' + id + '/shipment', data),
  orderSupport: id => http.get('/customer/shop-orders/' + id + '/after-sales'),
  applySupport: (id, data) => http.post('/customer/shop-orders/' + id + '/after-sales', data),
  sellerSupport: params => http.get('/seller/after-sales', { params }),
  handleSupport: (id, action, resolution) => http.put('/seller/after-sales/' + id, { action, resolution }),

  // 商城订单
  orders: params => http.get('/customer/shop-orders', { params }),
  cancelOrder: id => http.post(`/customer/shop-orders/${id}/cancel`),
  sellerOrders: params => http.get('/seller/shop-orders', { params }),
  advanceSellerOrder: (id, status) => http.put(`/seller/shop-orders/${id}/status`, { status }),
  cancelSellerOrder: id => http.post(`/seller/shop-orders/${id}/cancel`),
}

// 幂等键：后端要求 [A-Za-z0-9_-]{8,64}
export function newOrderRequestId() {
  const bytes = new Uint8Array(16)
  if (globalThis.crypto?.getRandomValues) globalThis.crypto.getRandomValues(bytes)
  else for (let i = 0; i < bytes.length; i++) bytes[i] = Math.floor(Math.random() * 256)
  return Array.from(bytes, byte => byte.toString(16).padStart(2, '0')).join('')
}
