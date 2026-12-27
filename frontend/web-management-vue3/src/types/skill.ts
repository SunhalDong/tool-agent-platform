export type SkillSourceType = 'INTERNAL' | 'EXTERNAL'

export interface SkillListVO {
  id: number
  user_id?: number
  name: string
  description?: string
  content?: string
  source_type?: SkillSourceType | string
  package_path?: string | null
  version?: string
  published_version?: string
  published_at?: string
  status?: number
  created_at?: string
  updated_at?: string
  compatibility?: string
  metadata?: string
  example?: string
  isPublic?: boolean | number
  is_public?: boolean | number
  tags?: string[]
}

export interface SkillSaveReq {
  name: string
  description: string
  content?: string
  source_type: SkillSourceType | string
  package_path?: string | null
  version: string
  compatibility?: string
  metadata?: string
  example?: string
  is_public?: boolean
}

export interface SkillPageQuery {
  pageNum: number
  pageSize: number
  keyword?: string
  tag?: string
  filterType?: 'all' | 'public' | 'private' | string
}

export interface PageResult<T> {
  records: T[]
  total: number
  current?: number
  size?: number
  pages?: number
}

export interface SkillTreeItem {
  name: string
  path: string
  isDir: boolean
  size?: number
  children?: SkillTreeItem[]
}

export interface SkillUploadResult {
  package_path: string
  tree: SkillTreeItem[]
  skillMdPath?: string
  skillMdContent?: string
  parsed?: {
    name?: string
    description?: string
    version?: string
    compatibility?: string
    metadata?: string
    example?: string
  }
}
