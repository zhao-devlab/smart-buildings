import request from '@/utils/request'

export const simulationList = () => request.post('/cameraSimulation/list', {})
export const simulationSave = (data) => request.post('/cameraSimulation/save', data)
export const simulationStart = (cameraId) => request.post('/cameraSimulation/start', { cameraId })
export const simulationStop = (cameraId) => request.post('/cameraSimulation/stop', { cameraId })
export const simulationRestart = (cameraId) => request.post('/cameraSimulation/restart', { cameraId })
export const simulationStartAll = () => request.post('/cameraSimulation/startAll', {})
export const simulationStopAll = () => request.post('/cameraSimulation/stopAll', {})
export const simulationSources = () => request.post('/cameraSimulation/sources', {})
export const simulationSystem = () => request.post('/cameraSimulation/system', {})
