import request from '@/utils/request'

export const getDashboardData = () => request.post('/dashboard/getDashboardData', {})
export const getBuildOverview = () => request.post('/buildView/overview', {})
