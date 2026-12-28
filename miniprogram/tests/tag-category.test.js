/**
 * 小程序标签分类分组测试
 *
 * 运行：node miniprogram/tests/tag-category.test.js
 */
const assert = require('assert')
const path = require('path')
const { groupTags } = require(path.join(__dirname, '..', 'utils', 'tag-groups'))

function tag(id, name, type, categoryId, categoryName, categorySort, sort) {
  return {
    id,
    tagName: name,
    tagType: type,
    categoryId,
    categoryName,
    categorySortOrder: categorySort,
    sortOrder: sort || 0,
    status: 1
  }
}

const interest = [
  tag(1, '人工智能', 1, 1, '科技创新', 10, 10),
  tag(2, 'Python', 1, 1, '科技创新', 10, 20),
  tag(3, '篮球', 1, 5, '体育运动', 50, 10),
  tag(4, '志愿服务', 1, 3, '志愿公益', 30, 10)
]
const skill = [
  tag(5, 'Java', 2, 10, '编程开发', 10, 10),
  tag(6, '数据分析', 2, 11, '数据与人工智能', 20, 10),
  tag(7, '演讲表达', 2, 16, '表达沟通', 70, 10)
]

function testInterestGrouping() {
  const groups = groupTags(interest, '')
  assert.deepStrictEqual(groups.map(g => g.label), ['科技创新', '志愿公益', '体育运动'])
  assert.deepStrictEqual(groups[0].options.map(t => t.id), [1, 2])
  assert.deepStrictEqual(groups[1].options.map(t => t.id), [4])
  assert.deepStrictEqual(groups[2].options.map(t => t.id), [3])
  console.log('PASS 兴趣标签按后端分类及分类顺序分组')
}

function testSkillGroupingAndSearch() {
  const groups = groupTags(skill, '')
  assert.deepStrictEqual(groups.map(g => g.label), ['编程开发', '数据与人工智能', '表达沟通'])
  const filtered = groupTags(skill, '数据')
  assert.strictEqual(filtered.length, 1)
  assert.strictEqual(filtered[0].label, '数据与人工智能')
  assert.deepStrictEqual(filtered[0].options.map(t => t.id), [6])
  assert.strictEqual(groupTags(skill, '不存在').length, 0)
  console.log('PASS 技能标签按分类分组，名称搜索不影响分类')
}

function testUncategorizedFallback() {
  const groups = groupTags([tag(8, '旧标签', 1, null, '', 0, 0)], '')
  assert.strictEqual(groups.length, 1)
  assert.strictEqual(groups[0].label, '未分类')
  assert.deepStrictEqual(groups[0].options.map(t => t.id), [8])
  console.log('PASS 无分类旧标签进入未分类，不丢失')
}

function main() {
  testInterestGrouping()
  testSkillGroupingAndSearch()
  testUncategorizedFallback()
  console.log('全部标签分类分组测试通过')
}

main()
