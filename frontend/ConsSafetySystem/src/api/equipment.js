import request from '@/utils/request'

export const queryTypeTree = () => request.post('/equipmentType/queryTreeList', {})
export const saveType = (data) => request.post('/equipmentType/save', data)
export const deleteType = (id) => request.post('/equipmentType/delete', { typeId: id })

export const queryLocationTree = () => request.post('/equipmentLocation/queryTreeList', {})
export const saveLocation = (data) => request.post('/equipmentLocation/save', data)
export const deleteLocation = (id) => request.post('/equipmentLocation/delete', { locationId: id })

export const assetList = (data) => request.post('/equipmentAssets/list', data)
export const assetGet = (id) => request.post(`/equipmentAssets/get/${id}`, {})
export const assetSave = (data) => request.post('/equipmentAssets/save', data)
export const assetDelete = (id) => request.post('/equipmentAssets/delete', { assetId: id })
export const assetOptions = (typeId) => request.post('/equipmentAssets/options', { typeId })
export const typeOptions = () => request.post('/equipmentAssets/typeOptions', {})
