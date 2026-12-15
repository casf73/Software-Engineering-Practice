import http from './http'

export const agentApi = {
  settings: () => http.get('/seller/agent/settings'),
  saveSettings: body => http.put('/seller/agent/settings', body),
  rotateKey: () => http.post('/seller/agent/key'),
  calls: () => http.get('/seller/agent/calls'),
  test: () => http.post('/seller/agent/test', {}, { timeout: 70000 }),
  invoke: body => http.post('/seller/agent/request', body, { timeout: 15000 }),
  submit: () => http.post('/seller/agent/submit'),
  information: id => http.get(`/seller/products/${id}/agent-information`),
  preview: id => http.get(`/seller/products/${id}/agent-preview`),
  saveInformation: (id, body) => http.put(`/seller/products/${id}/agent-information`, body),
  chat: body => http.post('/seller/agent/chat', body, { timeout: 15000 }),
  claim: body => http.post('/customer/claim', body),
  address: (id, addressId) => http.put(`/customer/shop-orders/${id}/address`, { addressId }),
  profile: body => http.put('/customer/profile', body),
}
