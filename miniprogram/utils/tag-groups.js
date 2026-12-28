/**
 * 标签按后端一级分类分组。
 *
 * 分类、分类顺序和标签顺序全部由 /api/activity/tag/list 与 /api/student/tag/my
 * 返回的 categoryId/categoryName/categorySortOrder/sortOrder 决定；
 * 前端不再维护硬编码标签名称到分组的映射。
 * 兼容旧数据：没有分类的标签进入「未分类」，不会丢失。
 */

function groupTags(tags, keyword) {
  const text = String(keyword || '').trim().toLowerCase()
  const buckets = {}
  const order = []

  for (let i = 0; i < (tags || []).length; i++) {
    const tag = tags[i]
    const name = (tag && tag.tagName) || ''
    if (text && name.toLowerCase().indexOf(text) < 0) {
      continue
    }
    const categoryId = tag && tag.categoryId
    const categoryName = (tag && tag.categoryName) || ''
    const key = categoryId ? 'category-' + categoryId : 'uncategorized'
    if (!buckets[key]) {
      buckets[key] = {
        key: key,
        label: categoryName || '未分类',
        sortOrder: Number(tag && tag.categorySortOrder) || 9999,
        options: []
      }
      order.push(key)
    }
    buckets[key].options.push(tag)
  }

  return order
    .map(function (key) { return buckets[key] })
    .sort(function (a, b) {
      if (a.sortOrder !== b.sortOrder) {
        return a.sortOrder - b.sortOrder
      }
      return a.label.localeCompare(b.label, 'zh-CN')
    })
}

module.exports = {
  groupTags: groupTags
}
