export const tables = [
  { key:'activityProcess', title:'活动流程', fields:{ stage:'环节', time:'时间', content:'内容' } },
  { key:'staffing', title:'人员分工', fields:{ role:'角色', responsibility:'职责' } },
  { key:'materials', title:'物资准备', fields:{ item:'物资', quantity:'数量', note:'备注' } },
  { key:'budgetSuggestions', title:'经费预算建议', fields:{ item:'项目', quantity:'数量', amount:'金额（元）', note:'备注' } }
]
export const paragraphs = {
  promotionPlan:'宣传方案', riskAndEmergencyPlan:'风险及应急预案', evaluationMethod:'活动效果评估方式'
}
export function present(value) {
  return value != null && (typeof value === 'string' ? value.trim().length > 0 :
    typeof value === 'boolean' || Number.isFinite(value))
}
function amount(value) {
  return present(value) && typeof value !== 'boolean' && Number.isFinite(Number(value)) ? Number(value) : null
}
function cleanRows(rows, fields) {
  const keys = Object.keys(fields)
  return (Array.isArray(rows) ? rows : []).map(row => Object.fromEntries(keys.map(key => {
    const v = row?.[key]
    if (key === 'amount') return [key, amount(v)]
    const placeholder = ['item', 'quantity'].includes(key) && ['—', '待确认'].includes(String(v).trim())
    return [key, present(v) && !placeholder ? v : '']
  }))).filter(row => keys.some(k => present(row[k])))
}
export function cleanPlan(source) {
  const result = { ...source, timeAndLocation:{ ...source.timeAndLocation } }
  for (const {key, fields} of tables) result[key] = cleanRows(source[key], fields)
  return result
}
export function budgetAmountText(value) {
  const n = amount(value)
  return n == null ? '待确认' : '¥' + n.toLocaleString('zh-CN', { minimumFractionDigits:2, maximumFractionDigits:2 })
}
export function budgetSummary(rows) {
  const items = cleanRows(rows, tables.find(t => t.key === 'budgetSuggestions').fields)
  if (!items.length) return ''
  const known = items.filter(i => i.amount != null)
  if (!known.length) return '预算合计待确认'
  const sum = known.reduce((cents,i) => cents + Math.round(i.amount * 100), 0)
  const pending = items.length - known.length
  return (pending ? '已知小计 ' : '预算合计 ') + budgetAmountText(sum / 100) + (pending ? '，另有 ' + pending + ' 项待确认' : '')
}
export function defaultChapters() {
  return [
    { key:'basic', title:'基本信息', type:'basic', required:true },
    { key:'backgroundAndPurpose', title:'背景与目的', type:'text' },
    { key:'activityDescription', title:'活动简介', type:'text' },
    ...tables.map(t => ({ ...t, type:'table' })),
    ...Object.entries(paragraphs).map(([key,title]) => ({key,title,type:'text'}))
  ].map(c => ({ ...c, visible:true }))
}

export function listItems(text) {
  return text.split(/\r?\n/).map(line => line.trim()).filter(present)
}

export function hasContent(p,c) {
  if (c.required) return [p.activityName,p.targetAudience,p.timeAndLocation.time,p.timeAndLocation.location].some(present)
  if (c.type === 'table') return cleanRows(p[c.key], c.fields).length > 0
  return present(c.custom ? c.body : p[c.key])
}

export function visibleChapters(p, chapters, editing=false) {
  return chapters.filter(c => c.visible && (editing || c.required || hasContent(p,c)))
}

export function transferPlan(source, chapters) {
  const p = cleanPlan(source)
  for (const c of chapters) {
    if (!c.visible && !c.custom && !c.required) p[c.key] = c.type === 'table' ? [] : ''
  }
  return p
}

export function planToText(source, chapters=defaultChapters()) {
  const p = cleanPlan(source)
  return visibleChapters(p, chapters).map((c,index) => {
    const lines = [(index+1) + '. ' + c.title]
    const add = (title,value) => { if (present(value)) lines.push(title + '：' + value) }
    if (c.required) {
      add('活动名称',p.activityName)
      add('活动对象',p.targetAudience)
      add('时间与地点建议',[p.timeAndLocation.time,p.timeAndLocation.location].filter(present).join(' · '))
    } else if (c.type === 'table') {
      for (const row of p[c.key]) {
        const parts = Object.keys(c.fields).map(k => k === 'amount' ? budgetAmountText(row[k]) : row[k])
        lines.push('- ' + parts.filter(present).join(' · '))
      }
      if (c.key === 'budgetSuggestions') lines.push(budgetSummary(p[c.key]))
    } else if (c.type === 'list') {
      lines.push(...listItems(c.body).map(item => '- ' + item))
    } else {
      lines.push(c.custom ? c.body : p[c.key])
    }
    return lines.join('\n')
  }).join('\n\n')
}
