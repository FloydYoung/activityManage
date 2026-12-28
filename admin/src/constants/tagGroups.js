/**
 * 标签展示分组。
 *
 * 标签仍以数据库 tag 表为准（tag_type: 1=兴趣, 2=技能），这里只做展示归类，
 * 不改变保存、推荐、报名资格校验使用的 tag_id。未匹配到分组的标签归入「其他」，
 * 因此后续新增标签不会因为缺少前端配置而消失。
 */
export const TAG_GROUP_DEFS = [
  {
    key: 'programming',
    label: '编程开发',
    names: [
      '编程', '编程开发', '软件开发', '前端开发', '后端开发', 'Web开发', '移动开发',
      '全栈开发', 'Java', 'Python', 'C/C++', 'JavaScript'
    ]
  },
  {
    key: 'ai',
    label: '人工智能',
    names: ['人工智能', '机器学习', '深度学习', '计算机视觉', '自然语言处理', '大模型应用']
  },
  {
    key: 'data',
    label: '数据分析',
    names: ['数据分析', '数据可视化', '数据库', '大数据', 'SQL']
  },
  {
    key: 'algorithm',
    label: '算法竞赛',
    names: ['算法竞赛', '算法设计', '程序设计竞赛', '数学建模']
  },
  {
    key: 'testing',
    label: '软件测试',
    names: ['软件测试', '自动化测试', '性能测试']
  },
  {
    key: 'security',
    label: '网络安全',
    names: ['网络安全', '渗透测试', '安全运维']
  },
  {
    key: 'iot',
    label: '物联网',
    names: ['物联网', '嵌入式开发', '传感器应用']
  },
  {
    key: 'electronics',
    label: '电子设计',
    names: ['电子设计', '单片机', '电路设计', 'FPGA']
  },
  {
    key: 'research',
    label: '科研实践',
    names: ['科研实践', '论文写作', '实验设计']
  },
  {
    key: 'innovation',
    label: '创新创业',
    names: ['创新创业', '项目管理', '商业策划']
  },
  {
    key: 'career',
    label: '就业发展',
    names: ['就业发展', '职业规划', '简历撰写', '面试技巧']
  },
  {
    key: 'teamwork',
    label: '团队协作',
    names: ['团队协作', '沟通协调', '领导力', '团队管理']
  },
  {
    key: 'speech',
    label: '演讲表达',
    names: ['演讲表达', '演讲', '主持', '辩论', '写作', '文学创作']
  },
  {
    key: 'organizing',
    label: '组织策划',
    names: ['组织策划', '活动策划', '组织管理']
  },
  {
    key: 'volunteer',
    label: '志愿服务',
    names: ['志愿服务', '公益实践', '公益活动', '社会实践']
  },
  {
    key: 'arts',
    label: '文体艺术',
    names: ['运动', '音乐', '摄影', '阅读', '视频剪辑', '音乐制作', '体育竞技', '平面设计', '体育运动']
  },
  {
    key: 'language',
    label: '语言能力',
    names: ['英语', '日语']
  }
]

const NAME_TO_GROUP = new Map()
for (const group of TAG_GROUP_DEFS) {
  for (const name of group.names) {
    NAME_TO_GROUP.set(name, group.key)
  }
}

/**
 * 把标签数组按展示分组归类。
 * 优先使用后端 tag_category 返回的 categoryId/categoryName；
 * 旧接口未返回分类时，才回退到上面的名称映射，保证历史数据不丢失。
 *
 * @param {Array<{id:number, tagName:string, categoryId?:number, categoryName?:string, categorySortOrder?:number}>} tags
 * @param {string} keyword 名称搜索关键字（不区分大小写）
 * @returns {Array<{key:string, label:string, options:Array, sortOrder:number}>}
 */
export function groupTags(tags = [], keyword = '') {
  const text = String(keyword || '').trim().toLowerCase()
  const buckets = new Map()
  TAG_GROUP_DEFS.forEach((group, index) => {
    buckets.set(group.key, { key: group.key, label: group.label, options: [], sortOrder: 1000 + index })
  })
  const other = { key: 'other', label: '其他', options: [], sortOrder: 9999 }

  for (const tag of tags || []) {
    const name = tag?.tagName || ''
    if (text && !name.toLowerCase().includes(text)) continue

    let key
    let bucket
    if (tag?.categoryId || tag?.categoryName) {
      key = 'category-' + (tag.categoryId ?? tag.categoryName)
      bucket = buckets.get(key)
      if (!bucket) {
        bucket = {
          key,
          label: tag.categoryName || '未分类',
          options: [],
          sortOrder: Number(tag.categorySortOrder) > 0 ? Number(tag.categorySortOrder) : 500
        }
        buckets.set(key, bucket)
      }
    } else {
      key = NAME_TO_GROUP.get(name) || 'other'
      bucket = key === 'other' ? other : buckets.get(key)
    }
    bucket.options.push(tag)
  }

  return [...buckets.values(), other]
    .filter((group) => group.options.length > 0)
    .sort((a, b) => a.sortOrder - b.sortOrder || a.label.localeCompare(b.label, 'zh-CN'))
    .map(({ sortOrder, ...group }) => group)
}
