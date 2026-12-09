// src/store/editor.ts
import { defineStore } from 'pinia'
import { nanoid } from 'nanoid'
import type { ComponentSchema } from '../schema/components'
import { deepClone } from '../utils/deepClone'

interface EditorState {
  components: ComponentSchema[]
  selectedId: string
  // 历史记录
  history: ComponentSchema[][]
  historyIndex: number
  // 复制缓存
  copyCache: ComponentSchema | null
  // 防抖计时器
  _historyTimer: number | null
}

export const useEditorStore = defineStore('editor', {
  state: (): EditorState => ({
    components: [],
    selectedId: '',
    history: [[]], // 初始保存空状态
    historyIndex: 0,
    copyCache: null,
    _historyTimer: null
  }),

  getters: {
    // 当前选中的组件（递归查找）
    currentComponent(state) {
      const find = (list: ComponentSchema[]): ComponentSchema | undefined => {
        for (const item of list) {
          if (item.id === state.selectedId) return item
          if (item.children?.length) {
            const found = find(item.children)
            if (found) return found
          }
        }
      }
      return find(state.components)
    },
    // 获取组件路径（面包屑用）
    getComponentPath: (state) => (id: string) => {
      const path: ComponentSchema[] = []
      const find = (list: ComponentSchema[], ancestors: ComponentSchema[]): boolean => {
        for (const item of list) {
          if (item.id === id) {
            path.push(...ancestors, item)
            return true
          }
          if (item.children?.length) {
            if (find(item.children, [...ancestors, item])) return true
          }
        }
        return false
      }
      find(state.components, [])
      return path
    }
  },

  actions: {
    // 【新增 2026-10-30】加载/恢复服务端页面时重建撤销基线，取消旧页面待执行快照。
    loadDocument(document: ComponentSchema[]) {
      if (this._historyTimer !== null) window.clearTimeout(this._historyTimer)
      this._historyTimer = null
      this.components = deepClone(document)
      this.history = [deepClone(document)]
      this.historyIndex = 0
      this.selectedId = ''
      this.copyCache = null
    },
    // 保存当前状态到历史记录 避免重复保存相同状态 且限制历史记录长度（保留最近50步） 防抖处理 作用是：
    // 1. 避免频繁保存导致历史记录过长
    // 2. 避免重复保存相同状态
    // 3. 限制历史记录长度（保留最近50步） 防止占用过多内存
    saveHistory() {
      if (this._historyTimer !== null) window.clearTimeout(this._historyTimer)
      this._historyTimer = window.setTimeout(() => this.flushHistory(), 100)
    },

    // 【修复】立即撤销前先落本次编辑；相同快照不截断重做分支。
    flushHistory() {
      if (this._historyTimer !== null) window.clearTimeout(this._historyTimer)
      this._historyTimer = null
      const snapshot = deepClone(this.components)
      if (JSON.stringify(snapshot) === JSON.stringify(this.history[this.historyIndex])) return
      this.history = this.history.slice(0, this.historyIndex + 1)
      this.history.push(snapshot)
      if (this.history.length > 50) this.history.shift()
      this.historyIndex = this.history.length - 1
    },

    // 撤销
    undo() {
      this.flushHistory()
      if (this.historyIndex > 0) {
        this.historyIndex--
        this.components = deepClone(this.history[this.historyIndex])
        this.selectedId = ''
      }
    },

    // 重做
    redo() {
      this.flushHistory()
      if (this.historyIndex < this.history.length - 1) {
        this.historyIndex++
        this.components = deepClone(this.history[this.historyIndex])
        this.selectedId = ''
      }
    },

    // 选中组件
    selectComponent(id: string) {
      this.selectedId = id
    },

    // 清空选中
    clearSelected() {
      this.selectedId = ''
    },

    // 添加组件（根级别）
    addComponent(component: ComponentSchema) {
      this.components.push(component)
      this.saveHistory()
    },

    // 删除组件（递归删除）
    deleteComponent(id: string) {
      const deleteById = (list: ComponentSchema[]): boolean => {
        const index = list.findIndex(item => item.id === id)
        if (index !== -1) {
          list.splice(index, 1)
          return true
        }
        for (const item of list) {
          if (item.children && deleteById(item.children)) return true
        }
        return false
      }
      deleteById(this.components)
      if (this.selectedId && !this.currentComponent) this.selectedId = ''
      this.saveHistory()
    },

    // 复制组件（返回深拷贝）
    copyComponent(id: string): ComponentSchema | null {
      const find = (list: ComponentSchema[]): ComponentSchema | null => {
        for (const item of list) {
          if (item.id === id) return deepClone(item)
          if (item.children) {
            const found = find(item.children)
            if (found) return found
          }
        }
        return null
      }
      return find(this.components)
    },

    // 粘贴组件
    pasteComponent(copied: ComponentSchema, parentId?: string) {
      // 深拷贝一份，并重新生成所有 id
      const newComp = deepClone(copied)
      const regenerateIds = (comp: ComponentSchema) => {
        comp.id = nanoid()
        if (comp.children) {
          comp.children.forEach(child => regenerateIds(child))
        }
      }
      regenerateIds(newComp)

      if (parentId) {
        // 查找父组件并插入 children
        const findAndPush = (list: ComponentSchema[]): boolean => {
          for (const item of list) {
            if (item.id === parentId) {
              // 【修复】带空children的按钮/文本不是容器。
              if (item.type !== 'row' && item.type !== 'col') return false
              if (!item.children) item.children = []
              item.children.push(newComp)
              return true
            }
            if (item.children && findAndPush(item.children)) return true
          }
          return false
        }
        if (!findAndPush(this.components)) {
          // 父组件不存在，添加到根
          this.components.push(newComp)
        }
      } else {
        this.components.push(newComp)
      }
      // 可选：选中新粘贴的组件
      this.selectComponent(newComp.id)
      this.saveHistory()
    },

    // 刷新当前选中（用于拖拽后重新高亮）
    refreshSelectedId() {
      const currentId = this.selectedId
      if (currentId) {
        this.selectedId = ''
        import('vue').then(({ nextTick }) => {
          nextTick(() => {
            this.selectedId = currentId
          })
        })
      }
    }
  }
})
