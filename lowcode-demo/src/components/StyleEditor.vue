<!-- 样式编辑器：将尺寸、颜色、边距和边框等编辑转换为 CSS 属性。 -->
<template>
  <div class="style-editor">
    <!-- 【新增】基础尺寸使用步进器，不再要求输入完整CSS字符串。 -->
    <section class="style-section">
      <h4>尺寸</h4>
      <div class="two-columns">
        <div v-for="field in dimensions" :key="field.key" class="field"><span>{{ field.label }}</span><SizeControl :label="field.label" :value="style[field.key]" @change="value=>setValue(field.key,value)" /></div>
      </div>
    </section>
    <section v-for="box in boxes" :key="box.key" class="style-section">
      <h4>{{ box.label }} <small>四边独立调整</small></h4>
      <div class="two-columns">
        <div v-for="side in sides" :key="side.key" class="field"><span>{{ side.label }}</span><SizeControl :label="box.label+side.label" :value="readBox(box.key,side.key)" :min="box.key==='margin' ? -10000 : 0" @change="value=>setBox(box.key,side.key,value)" /></div>
      </div>
      <button type="button" class="section-reset" :aria-label="box.label+'全部重置'" @click="resetBox(box.key)">重置四边</button>
    </section>
    <section class="style-section">
      <h4>圆角</h4>
      <div class="two-columns"><div v-for="corner in corners" :key="corner.key" class="field"><span>{{ corner.label }}</span><SizeControl :label="corner.label+'圆角'" :value="readCss(corner.key)" :units="['px','%','rem','em']" @change="value=>setCorner(corner.key,value)" /></div></div>
      <button type="button" class="section-reset" aria-label="圆角全部重置" @click="resetCorners">重置圆角</button>
    </section>
    <section class="style-section">
      <h4>边框 <small>统一设置四边</small></h4>
      <div class="two-columns"><div class="field"><span>粗细</span><SizeControl label="边框粗细" :value="readCss('borderTopWidth')" :units="['px','rem','em']" @change="setBorder('borderWidth',$event)" /></div><div class="field"><span>线型</span><select aria-label="边框线型" :value="readCss('borderTopStyle') || 'none'" @change="setBorder('borderStyle',($event.target as HTMLSelectElement).value)"><option value="none">无边框</option><option value="solid">实线</option><option value="dashed">虚线</option><option value="dotted">点线</option><option value="double">双线</option></select></div></div>
      <div class="field"><span>边框颜色</span><ColorControl label="边框颜色" :value="readCss('borderTopColor')" @change="setBorder('borderColor',$event)" /></div>
      <button type="button" class="section-reset" aria-label="边框全部重置" @click="resetBorder">重置边框</button>
    </section>
    <section class="style-section">
      <h4>颜色</h4>
      <div v-for="field in colors" :key="field.key" class="field"><span>{{ field.label }}</span><ColorControl :label="field.label" :value="style[field.key]" @change="value=>setValue(field.key,value)" /></div>
    </section>
    <section class="style-section">
      <h4>文字与布局</h4>
      <div class="two-columns"><div v-for="field in extraSizes" :key="field.key" class="field"><span>{{ field.label }}</span><SizeControl :label="field.label" :value="style[field.key]" @change="value=>setValue(field.key,value)" /></div></div>
    </section>
  </div>
</template>
<script setup lang="ts">
import SizeControl from './style/SizeControl.vue'
import ColorControl from './style/ColorControl.vue'
const props=defineProps<{ style: Record<string,any> }>()
const emit=defineEmits<{ (e:'update:style',value:Record<string,any>):void }>()
const dimensions=[{key:'width',label:'宽度'},{key:'height',label:'高度'},{key:'minWidth',label:'最小宽度'},{key:'minHeight',label:'最小高度'}]
const boxes=[{key:'padding',label:'内边距'},{key:'margin',label:'外边距'}]
const sides=[{key:'Top',label:'上'},{key:'Right',label:'右'},{key:'Bottom',label:'下'},{key:'Left',label:'左'}]
const corners=[{key:'borderTopLeftRadius',label:'左上'},{key:'borderTopRightRadius',label:'右上'},{key:'borderBottomRightRadius',label:'右下'},{key:'borderBottomLeftRadius',label:'左下'}]
const colors=[{key:'backgroundColor',label:'背景颜色'},{key:'color',label:'文字颜色'}]
const extraSizes=[{key:'fontSize',label:'字号'},{key:'gap',label:'布局间距'}]
// 【新增】一次用户操作只发送一次完整样式，避免深度监听往返触发。
function setValue(key:string,value:unknown) { const next={...props.style}; if(value===undefined)delete next[key];else next[key]=value;emit('update:style',next) }
// 用浏览器CSS解析器读取旧的简写（如 padding:12px 8px、border:1px solid #ccc）。
function declaration() { const el=document.createElement('div');Object.assign(el.style,props.style);return el.style }
function readCss(key:string):string { return (declaration() as any)[key] || '' }
function readBox(box:string,side:string) { return readCss(box+side) }
function setBox(box:string,side:string,value:string|undefined) {
  const css=declaration(), next={...props.style}
  // 展开简写后再改单边，不丢失另外三边。
  delete next[box]
  for(const item of sides){const key=box+item.key;const old=(css as any)[key];if(old)next[key]=old}
  if(value===undefined)delete next[box+side];else next[box+side]=value
  emit('update:style',next)
}
function resetBox(box:string){const next={...props.style};delete next[box];for(const side of sides)delete next[box+side.key];emit('update:style',next)}
function setCorner(key:string,value:string|undefined){
 const next={...props.style},css=declaration();delete next.borderRadius
 for(const corner of corners){const old=(css as any)[corner.key];if(old)next[corner.key]=old}
 if(value===undefined)delete next[key];else next[key]=value
 emit('update:style',next)
}
function resetCorners(){const next={...props.style};delete next.borderRadius;for(const corner of corners)delete next[corner.key];emit('update:style',next)}
// 【新增】统一边框配置直接使用合法CSS简写，避免新旧长短属性互相覆盖。
function setBorder(key:string,value:string|undefined){
 const css=declaration(),next={...props.style}
 const width=key==='borderWidth' ? value || '0px' : css.borderTopWidth || '1px'
 const line=key==='borderStyle' ? value || 'none' : (!css.borderTopStyle || css.borderTopStyle==='none' ? 'solid' : css.borderTopStyle)
 const color=key==='borderColor' ? value || 'currentColor' : css.borderTopColor || '#d9d9d9'
 for(const k of Object.keys(next))if(/^border(Top|Right|Bottom|Left)?(Width|Style|Color)?$/.test(k))delete next[k]
 next.border=width+' '+line+' '+color
 emit('update:style',next)
}
function resetBorder(){const next={...props.style};for(const k of Object.keys(next))if(/^border(Top|Right|Bottom|Left)?(Width|Style|Color)?$/.test(k))delete next[k];emit('update:style',next)}
</script>
<style scoped>
.style-editor{width:100%}.style-section{padding-bottom:14px;margin-bottom:17px;border-bottom:1px solid #f0edf6}.style-section h4{font-size:12px;color:#777087;margin:0 0 12px;font-weight:500}.style-section small{font-size:9px;color:#aaa3b7;margin-left:5px}.two-columns{display:grid;grid-template-columns:minmax(0,1fr) minmax(0,1fr);gap:10px}.field{min-width:0;margin-bottom:10px}.field>span{display:block;font-size:10px;color:#9490a3;margin-bottom:6px}.field>select{width:100%;height:32px;border:1px solid #e5e2ef;background:#fff;border-radius:7px;color:#777;font-size:12px}.section-reset{border:0;background:none;padding:0;font-size:10px;color:#a398b8;cursor:pointer}
</style>
