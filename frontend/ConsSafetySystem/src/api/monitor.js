import request from '@/utils/request'

export const pointList = (data) => request.post('/equipmentMonitorPoint/list', data)
export const pointSave = (data) => request.post('/equipmentMonitorPoint/saveOrUpdate', data)
export const pointDelete = (id) => request.post('/equipmentMonitorPoint/delete', { id })

export const envPointList = () => request.post('/environmentMonitorPoint/list', {})
export const envPointUpdate = (data) => request.post('/environmentMonitorPoint/update', data)
