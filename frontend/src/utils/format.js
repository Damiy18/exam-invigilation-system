export function formatDate(value) {
  return value || '—'
}

export function formatTime(value) {
  if (!value) return '—'
  return value.slice(0, 5)
}

export function formatDateTime(value) {
  if (!value) return '—'
  return value.replace('T', ' ').slice(0, 16)
}

export function formatTimeRange(startTime, endTime) {
  if (!startTime || !endTime) return '—'
  return `${formatTime(startTime)} - ${formatTime(endTime)}`
}

export function formatDateRange(startDate, endDate) {
  if (!startDate || !endDate) return '—'
  if (startDate === endDate) return startDate
  return `${startDate} 至 ${endDate}`
}

export function progressPercent(assigned, need) {
  if (!need || need <= 0) return 0
  return Math.min(100, Math.round((assigned / need) * 100))
}

export function parseLocalDate(value) {
  if (!value) return null
  const [year, month, day] = value.split('-').map(Number)
  return new Date(year, month - 1, day)
}

export function classroomOptionLabel(room) {
  if (!room) return ''
  const parts = [room.name]
  if (room.code) parts.push(`编号 ${room.code}`)
  if (room.building) parts.push(`${room.building}楼`)
  if (room.roomType) parts.push(room.roomType)
  parts.push(room.capacity != null ? `容量 ${room.capacity}` : '容量待补充')
  parts.push(`默认 ${room.needCount} 人`)
  return parts.join(' · ')
}

export function booleanText(value) {
  if (value === true) return '是'
  if (value === false) return '否'
  return '—'
}
