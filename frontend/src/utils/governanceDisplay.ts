export function riskLabel(level: string) {
  return { LOW: '低风险', MEDIUM: '中风险', HIGH: '高风险' }[level] || level
}

export function riskType(level: string) {
  if (level === 'HIGH') return 'danger'
  if (level === 'MEDIUM') return 'warning'
  return 'success'
}

export function relationLabel(relation: string) {
  return {
    SUBTASK: '子任务',
    DEPENDENT: '下游依赖',
    NEW_DEPENDENCY: '新增前置',
  }[relation] || relation
}

export function signedNumber(value: number) {
  if (!value) return '0'
  return value > 0 ? `+${value}` : String(value)
}

const fieldNames: Record<string, string> = {
  title: '标题',
  description: '描述',
  priority: '优先级',
  dueDate: '截止日期',
  storyPoints: '故事点',
  sprintId: 'Sprint',
  planStartDate: '计划开始',
  planEndDate: '计划结束',
  dependencies: '前置任务',
  acceptanceCriteria: '验收标准',
  userRole: '用户角色',
  userGoal: '用户目标',
  businessValue: '业务价值',
  epic: '史诗',
}

export function fieldLabel(field: string) {
  return fieldNames[field] || field
}

export function displayValue(value: unknown) {
  if (value === null || value === undefined || value === '') return '未设置'
  if (Array.isArray(value)) {
    return value
      .map((item: any) => (item && typeof item === 'object' ? item.text || JSON.stringify(item) : String(item)))
      .join('；')
  }
  if (typeof value === 'object') return JSON.stringify(value)
  return String(value)
}
