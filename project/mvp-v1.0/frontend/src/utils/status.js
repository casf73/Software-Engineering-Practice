const productLabels = { ON_SALE: '在售', DELISTED: '已下架' }

export function productLabel(status) { return productLabels[status] || '暂未上架' }

export function productTagType(status) {
  if (status === 'ON_SALE') return 'success'
  return 'info'
}

