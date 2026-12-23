export const STATUS_OPTIONS = [
  { value: 'DRAFT', label: '待编辑' },
  { value: 'UNASSIGNED', label: '未安排' },
  { value: 'ARRANGING', label: '安排中' },
  { value: 'FULL', label: '已排满' },
  { value: 'CONFLICT', label: '存在异常' },
  { value: 'OVER', label: '超额安排' }
]

const TAG_TYPES = {
  DRAFT: 'info',
  UNASSIGNED: 'info',
  ARRANGING: 'primary',
  FULL: 'success',
  CONFLICT: 'danger',
  OVER: 'warning'
}

export function statusTagType(status) {
  return TAG_TYPES[status] || 'info'
}

const CANDIDATE_TYPES = {
  AVAILABLE: 'success',
  ALREADY_ASSIGNED: 'info',
  FULL: 'warning',
  OVER: 'danger',
  LEAVE_CONFLICT: 'danger',
  TIME_CONFLICT: 'danger',
  BATCH_ROOM_CONFLICT: 'warning'
}

export function candidateTagType(status) {
  return CANDIDATE_TYPES[status] || 'info'
}
