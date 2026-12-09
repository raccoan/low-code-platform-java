import type { PageMeta } from '../api/client'
import type { ComponentSchema } from '../schema/components'

/** 编辑内容与其服务端基线必须一起恢复，否则旧草稿可能绕过版本冲突检查。 */
export interface WorkspaceSnapshot {
  page: PageMeta | null
  baseline: string
  schema: ComponentSchema[]
}
