import request from './request'
import type {
  PageResult,
  SkillListVO,
  SkillPageQuery,
  SkillSaveReq
} from '@/types/skill'

export function createSkill(data: SkillSaveReq): Promise<number> {
  return request.post('/skill', data)
}

export function updateSkill(id: number | string, data: SkillSaveReq): Promise<void> {
  return request.put(`/skill/${id}`, data)
}

export function publishSkill(id: number | string): Promise<void> {
  return request.post(`/skill/${id}/publish`)
}

export function getSkillPage(params: SkillPageQuery): Promise<PageResult<SkillListVO>> {
  return request.get('/skill/page', { params })
}

export function getSkillDetail(id: number | string): Promise<SkillListVO> {
  return request.get(`/skill/${id}`)
}

export function setSkillPublic(id: number | string, isPublic: boolean): Promise<void> {
  return request.put(`/skill/${id}/public`, null, {
    params: { isPublic: isPublic ? 1 : 0 }
  })
}

export function deleteSkill(id: number | string): Promise<void> {
  return request.delete(`/skill/${id}`)
}

export function uploadZip(file: File) {
  const formData = new FormData()
  formData.append('file', file)
  return request.post('/skill/upload-zip', formData, {
    headers: { 'Content-Type': 'multipart/form-data' }
  })
}

export function getSkillTags(): Promise<string[]> {
  return request.get('/skill/tags')
}

