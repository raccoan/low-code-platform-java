// 复制画布或快照，隔离后续修改对原对象的影响。
export function deepClone<T>(obj: T): T {
  return JSON.parse(JSON.stringify(obj))
}