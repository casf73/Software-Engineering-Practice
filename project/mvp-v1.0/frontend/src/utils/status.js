const productLabels = { ON_SALE: '在售', DELISTED: '商品下架' }
export function productLabel(status) { return productLabels[status] || '暂未上架' }
export function productTagType(status) { return status === 'ON_SALE' ? 'success' : 'info' }
