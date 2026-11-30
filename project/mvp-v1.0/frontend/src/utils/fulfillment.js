export const channels = { BANK_CARD: '银行卡', CREDIT_CARD: '信用卡', ALIPAY: '支付宝', WECHAT: '微信支付' }
export const carriers = {
  SF: { name: '顺丰速运', url: 'https://www.sf-express.com/chn/sc/waybill' },
  JD: { name: '京东物流', url: 'https://www.jdwl.com/' },
  ZTO: { name: '中通快递', url: 'https://www.zto.com/check' },
  YTO: { name: '圆通速递', url: 'https://www.yto.net.cn/ytoExpress/waybill/search/' },
}
export const supportStatuses = {
  SUBMITTED: '待受理', NEGOTIATING: '线下协商中', WAITING_RETURN: '待确认退货收货',
  RECEIVED: '商家已收货', COMPLETED: '已完成', CANCELLED: '订单已取消',
}
export const resolutions = { REFUND: '仅退款', RETURN_REFUND: '退货退款', EXCHANGE: '换货' }
export const addressText = address => [address.recipient, address.phone, address.region, address.detail].join(' · ')
