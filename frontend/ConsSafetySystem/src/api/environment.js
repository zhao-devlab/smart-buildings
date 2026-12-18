import request from '@/utils/request'

export const getEnvironmentInfo = () => request.post('/environmentValue/getEnvironmentInfo', {})
export const environmentList = (data) => request.post('/environmentValue/list', data)
export const environmentDaily = (pointCode = 'pm25', days = 7, startDate = null, endDate = null) =>
  request.post('/environmentValue/dailySeries', { pointCode, days, startDate, endDate })
