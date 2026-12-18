import request from '@/utils/request'

// 图片危险源识别（FormData：file + type[]）
export const aiDetect = (formData) => request.post('/ai/detect', formData)

// 塔吊安全预测（crane_data 恰好 20 条）
export const aiCraneSafety = (data) => request.post('/ai/craneSafety', data)

// AI 服务健康检查
export const aiHealth = () => request.post('/ai/health', {})
