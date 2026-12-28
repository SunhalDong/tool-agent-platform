import { del, get, post, put } from './http'
import type {
  PageResult,
  SkillListVO,
  SkillPageQuery,
  SkillSaveReq,
  SkillUploadResult
} from '@/types/skill'

const SKILL = '/v3/skill'

export function createSkill(data: SkillSaveReq): Promise<number> {
  return post<number>(SKILL, data)
}

export function updateSkill(id: number | string, data: SkillSaveReq): Promise<void> {
  return put<void>(`${SKILL}/${id}`, data)
}

export function publishSkill(id: number | string): Promise<void> {
  return post<void>(`${SKILL}/${id}/publish`)
}

export function getSkillPage(params: SkillPageQuery): Promise<PageResult<SkillListVO>> {
  return get<PageResult<SkillListVO>>(`${SKILL}/page`, {
    ...params
  } as unknown as Record<string, unknown>)
}

export function getSkillDetail(id: number | string): Promise<SkillListVO> {
  return get<SkillListVO>(`${SKILL}/${id}`)
}

export function setSkillPublic(id: number | string, isPublic: boolean): Promise<void> {
  return put<void>(`${SKILL}/${id}/public?isPublic=${isPublic ? 1 : 0}`)
}

export function setSkillStatus(id: number | string, enabled: boolean): Promise<void> {
  return put<void>(`${SKILL}/${id}/status?status=${enabled ? 1 : 0}`)
}

export function deleteSkill(id: number | string): Promise<void> {
  return del<void>(`${SKILL}/${id}`)
}

export function uploadZip(file: File): Promise<SkillUploadResult> {
  const formData = new FormData()
  formData.append('file', file)
  return post<SkillUploadResult>(`${SKILL}/upload-zip`, formData)
}

export function getSkillTags(): Promise<string[]> {
  return get<string[]>(`${SKILL}/tags`)
}
