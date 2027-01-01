function pad(value) {
  return String(value).padStart(2, '0')
}

function asDate(value) {
  const date = value instanceof Date ? new Date(value.getTime()) : new Date(value)
  return Number.isNaN(date.getTime()) ? null : date
}

function isDateOnly(value) {
  return typeof value === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(value.trim())
}

export function formatDate(value) {
  if (value === null || value === undefined || value === '') return ''
  if (isDateOnly(value)) return value.trim()
  const date = asDate(value)
  if (!date) return String(value)
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}

export function formatDateTime(value, { compact = false, seconds = false } = {}) {
  if (value === null || value === undefined || value === '') return ''
  if (isDateOnly(value)) return value.trim()
  const date = asDate(value)
  if (!date) return String(value).replace('T', ' ').slice(compact ? 5 : 0, seconds ? 19 : 16)
  const datePart = compact
    ? `${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
    : `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
  const timePart = `${pad(date.getHours())}:${pad(date.getMinutes())}${seconds ? ':' + pad(date.getSeconds()) : ''}`
  return `${datePart} ${timePart}`
}
