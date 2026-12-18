import request from '@/utils/request'

// 塔机
export const towerList = () => request.post('/tower/selectAllTower', {})
export const towerData = (assetId) => request.post(`/tower/getData/${assetId}`, {})
export const towerAlarm = (assetId) => request.post(`/tower/getTowerAlarmInfo/${assetId}`, {})
export const towerWork = (assetId) => request.post(`/tower/getTowerWorkInfo/${assetId}`, {})

// 升降机
export const elevatorList = () => request.post('/elevator/selectAllElevator', {})
export const elevatorData = (assetId) => request.post(`/elevator/getData/${assetId}`, {})
export const elevatorAlarm = (assetId) => request.post(`/elevator/getElevatorAlarmInfo/${assetId}`, {})

// 高支模 / 深基坑
export const hfList = () => request.post('/hfAndDfp/hfList', {})
export const dfpList = () => request.post('/hfAndDfp/dfpList', {})
export const hfDfpMonitor = (assetId) => request.post(`/hfAndDfp/monitor/${assetId}`, {})
export const hfDfpAlarm = (assetId) => request.post(`/hfAndDfp/alarm/${assetId}`, {})
