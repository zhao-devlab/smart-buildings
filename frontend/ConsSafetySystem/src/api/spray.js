import request from '@/utils/request'

export const sprayRecords = (data) => request.post('/spraySystem/list', data)
export const sprayTasks = (data) => request.post('/spraySystem/taskList', data)
export const saveSprayTask = (data) => request.post('/spraySystem/update', data)
export const deleteSprayTask = (id) => request.post('/spraySystem/delete', { id })
export const controlSpray = (data) => request.post('/spraySystem/control', data)
export const sprayLastStatus = (equipmentId) => request.post('/spraySystem/lastStatus', { equipmentId })
