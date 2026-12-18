import request from '@/utils/request'

export const monitorAlertList = (data) => request.post('/monitorPointAlert/selectPage', data)
export const handleMonitorAlert = (data) => request.post('/monitorPointAlert/update', data)
export const batchHandleMonitorAlerts = (data) => request.post('/monitorPointAlert/batchUpdate', data)

export const alertCenterSummary = () => request.post('/monitorPointAlert/summary', {})
export const alertStats = (equipmentId) => request.post('/monitorPointAlert/stats', { equipmentId })
export const alertTrend = (equipmentId, days = 7) => request.post('/monitorPointAlert/trend', { equipmentId, days })

export const aiAlertList = (data) => request.post('/aiAlert/selectPage', data)
export const handleAiAlert = (data) => request.post('/aiAlert/update', data)
export const batchHandleAiAlerts = (data) => request.post('/aiAlert/batchUpdate', data)

export const offlineList = (data) => request.post('/equipmentOffline/selectPage', data)

export const cameraList = (data) => request.post('/camera/list', data)
export const cameraUpdate = (data) => request.post('/camera/update', data)
export const refreshCameraStatus = () => request.post('/camera/refreshStatus', {})
export const cameraAiResults = () => request.post('/camera/aiResults', {})
