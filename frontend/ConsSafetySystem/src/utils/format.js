export function fmtTime(value, def = '--') {
  if (!value) return def
  return String(value).replace('T', ' ').slice(0, 19)
}

export function fmtDate(value, def = '--') {
  if (!value) return def
  return String(value).slice(0, 10)
}

export function fmtNum(value, digits = 2, def = '--') {
  if (value === null || value === undefined || value === '') return def
  const n = Number(value)
  if (Number.isNaN(n)) return def
  return n.toFixed(digits)
}

export function fmtInt(value, def = '--') {
  if (value === null || value === undefined || value === '') return def
  const n = Number(value)
  return Number.isNaN(n) ? def : Math.round(n)
}

export function percent(value, total) {
  if (!total) return 0
  return Math.round((Number(value) / Number(total)) * 100)
}

export function statusText(status) {
  return String(status) === '1' ? '在线' : '离线'
}
