import { z } from 'zod'
import { COMPONENT_TYPES, type ComponentSchema } from '../schema/components'
import type { WorkspaceSnapshot } from '../types/workspace'

// 递归描述组件节点的结构，校验草稿中的组件类型和属性。
const nodeSchema: z.ZodType<ComponentSchema> = z.lazy(() => z.object({
  id: z.string().min(1).max(128),
  type: z.enum(COMPONENT_TYPES),
  props: z.record(z.string(), z.json()),
  style: z.record(z.string(), z.union([z.string(), z.number()])).optional(),
  children: z.array(nodeSchema).optional(),
}))

// 检查整份画布的 ID 唯一性、组件数量、嵌套深度和容器规则。
const documentSchema = z.array(nodeSchema).superRefine((nodes, context) => {
  const ids = new Set<string>()
  const stack = nodes.map(node => ({ node, depth: 1 }))
  while (stack.length) {
    const { node, depth } = stack.pop()!
    if (ids.has(node.id) || ids.size >= 2000 || depth > 12) {
      context.addIssue({ code: 'custom', message: '组件 ID 重复、数量或嵌套深度超过限制' })
      return
    }
    ids.add(node.id)
    if (node.children?.length && node.type !== 'row' && node.type !== 'col') {
      context.addIssue({ code: 'custom', message: '只有容器可包含子组件' })
      return
    }
    stack.push(...(node.children ?? []).map(child => ({ node: child, depth: depth + 1 })))
  }
})

const pageSchema = z.object({
  id: z.string().min(1),
  name: z.string(),
  description: z.string(),
  version: z.number().int().positive(),
  createdAt: z.string(),
  updatedAt: z.string(),
})

const baselineSchema = z.string().refine(value => {
  try { return documentSchema.safeParse(JSON.parse(value)).success }
  catch { return false }
}, '草稿的服务端基线不合法')

// 定义草稿存储格式、所属作用域和完整编辑快照。
export const localDraftSchema = z.object({
  formatVersion: z.literal(1),
  id: z.string().min(1),
  scope: z.string().min(1),
  createdAt: z.number().finite(),
  updatedAt: z.number().finite(),
  snapshot: z.object({
    page: pageSchema.nullable(),
    baseline: baselineSchema,
    schema: documentSchema,
  }),
})

export interface LocalDraft {
  formatVersion: 1
  id: string
  scope: string
  createdAt: number
  updatedAt: number
  snapshot: WorkspaceSnapshot
}

export interface DraftList {
  drafts: LocalDraft[]
  unsupportedCount: number
}

export interface DraftRepository {
  list(scope: string): Promise<DraftList>
  get(id: string, scope: string): Promise<LocalDraft | undefined>
  put(draft: LocalDraft): Promise<void>
  remove(id: string, scope: string, expectedSnapshot?: string): Promise<void>
  removeMany(scope: string, drafts: readonly LocalDraft[]): Promise<number>
}
