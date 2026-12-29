import {renderMarkdown} from './markdown'
import {downloadWikiAttachment, type WikiPageVO} from '@/api/wiki'
import DOMPurify from 'dompurify'

export type Format = 'md'|'html'|'txt'|'docx'|'pdf'
export function stripTokens(text:string) {
  return text.replace(/(\/api\/wiki\/attachments\/\d+\/download)\?token=[^)\s"']*/g,'$1')
}
export function fileStem(title:string) {
  const base=title.replace(/[\\/:*?"<>|\x00-\x1f]/g,'_').slice(0,100).replace(/[. ]+$/,'')
  return !base || /^(con|prn|aux|nul|com\d|lpt\d)$/i.test(base) ? '_'+base : base
}
export function download(file:Blob,name:string) {
  const href=URL.createObjectURL(file)
  const link=document.createElement('a')
  link.href=href
  link.download=name
  link.click()
  setTimeout(()=>URL.revokeObjectURL(href),30000)
}

async function toMarkdown(html:string) {
  const {default:Turndown}=await import('turndown')
  const converter=new Turndown({headingStyle:'atx',codeBlockStyle:'fenced'})
  converter.addRule('table',{
    filter:'table',
    replacement:(_,node)=>{
      const rows=Array.from((node as HTMLTableElement).rows,row=>Array.from(row.cells,cell=>
        (cell.textContent || '').trim().replace(/\|/g,'\\|').replace(/\s+/g,' ')))
      const width=Math.max(0,...rows.map(row=>row.length))
      if (!width) return ''
      rows.splice(1,0,Array(width).fill('---'))
      return '\n\n'+rows.map(row=>'| '+row.concat(Array(width-row.length).fill('')).join(' | ')+' |').join('\n')+'\n\n'
    },
  })
  const safe=DOMPurify.sanitize(html,{USE_PROFILES:{html:true},FORBID_TAGS:['style','form','input','iframe','script'],FORBID_ATTR:['style','srcset']})
  const template=document.createElement('template')
  template.innerHTML=safe
  for(const img of template.content.querySelectorAll('img')){
    if (!/^data:image\/(png|jpeg|gif|webp);base64,/i.test(img.getAttribute('src') || ''))
      img.replaceWith('[图片：'+(img.alt || '外部资源未导入')+']')
  }
  return converter.turndown(template.innerHTML)
}

export async function parseFile(file:File) {
  if (file.size>10*1024*1024) throw new Error('超过 10 MB')
  const extension=file.name.split('.').pop()?.toLowerCase()
  if (!extension || !['docx','md','markdown','html','htm','txt'].includes(extension)) throw new Error('不支持的文件格式')
  const bytes=await file.arrayBuffer()
  let content=''
  if (extension==='docx'){
    const {unzipSync}=await import('fflate')
    let total=0
    unzipSync(new Uint8Array(bytes),{filter(entry){
      total+=entry.originalSize
      if (total>40*1024*1024) throw new Error('Word 解压后超过 40 MB')
      return false
    }})
    const {default:mammoth}=await import('mammoth/mammoth.browser.min.js')
    content=await toMarkdown((await mammoth.convertToHtml({arrayBuffer:bytes})).value)
  } else {
    const text=new TextDecoder('utf-8',{fatal:true}).decode(bytes)
    if(extension==='html'||extension==='htm') content=await toMarkdown(text)
    else if(extension==='txt') content=text.replace(/([\\*_\x60#>\[\]<>~|!+-])/g,'\\$1')
    else content=text
  }
  if (!content.trim()) throw new Error('未找到可导入的正文')
  return stripTokens(content)
}

async function documentBody(page:WikiPageVO) {
  const body=document.createElement('article')
  const title=document.createElement('h1')
  title.textContent=page.title
  const template=document.createElement('template')
  template.innerHTML=DOMPurify.sanitize(renderMarkdown(stripTokens(page.content || '')),{
    FORBID_TAGS:['style','form','input','iframe','video','audio','source','link','base'],
    FORBID_ATTR:['style','srcset']
  })
  for(const img of template.content.querySelectorAll('img')){
    const src=img.getAttribute('src') || ''
    const match=src.match(/^\/api\/wiki\/attachments\/(\d+)\/download$/)
    if(match){
      const file=(await downloadWikiAttachment(Number(match[1]))).data
      img.src=await new Promise<string>((resolve,reject)=>{
        const reader=new FileReader()
        reader.onload=()=>resolve(String(reader.result))
        reader.onerror=()=>reject(reader.error)
        reader.readAsDataURL(file)
      })
    } else if(!/^data:image\/(png|jpeg|webp|gif);base64,/i.test(src)) img.replaceWith(img.alt || '[外部图片]')
    img.style.maxWidth='100%'
  }
  body.append(title,template.content)
  return body
}

async function word(body:HTMLElement) {
  const {Document,Packer,Paragraph,TextRun,Table,TableRow,TableCell,HeadingLevel,ImageRun}=await import('docx')
  const blocks:(InstanceType<typeof Paragraph>|InstanceType<typeof Table>)[]=[]
  const headings=[HeadingLevel.HEADING_1,HeadingLevel.HEADING_2,HeadingLevel.HEADING_3]
  async function append(el:Element) {
    if (el.matches('ul,ol,section,article,div,blockquote') && el.children.length){
      for (const child of el.children) await append(child)
      return
    }
    if(el instanceof HTMLTableElement && el.rows.length){
      blocks.push(new Table({rows:Array.from(el.rows,row=>new TableRow({children:Array.from(row.cells,cell=>
        new TableCell({children:[new Paragraph(cell.textContent || '')]}))}))}))
      return
    }
    const level=Number(el.tagName.slice(1))
    const text=el.textContent || ''
    if (text) blocks.push(new Paragraph({
      heading:/^H[1-6]$/.test(el.tagName)?headings[Math.min(level,3)-1]:undefined,
      bullet:el.tagName==='LI'?{level:0}:undefined,
      children:text.split('\n').map((line,i)=>new TextRun({text:line,break:i?1:0})),
    }))
    for (const img of el.matches('img')?[el as HTMLImageElement]:el.querySelectorAll('img')){
      if(!/^data:image\/(png|jpeg|gif);base64,/i.test(img.src))continue
      await img.decode()
      const width=Math.min(560,img.naturalWidth)
      const data=Uint8Array.from(atob(img.src.split(',')[1]),c=>c.charCodeAt(0))
      blocks.push(new Paragraph({children:[new ImageRun({type:img.src.includes('image/png')?'png':img.src.includes('image/gif')?'gif':'jpg',data,
        transformation:{width,height:Math.round(width*img.naturalHeight/img.naturalWidth)}})]}))
    }
  }
  for(const el of body.children) await append(el)
  return Packer.toBlob(new Document({sections:[{children:blocks}]}))
}

export async function exportPage(page:WikiPageVO,format:Format) {
  const name=fileStem(page.title)+'.'+format
  if(format==='md') return download(new Blob([stripTokens(page.content || '')],{type:'text/markdown;charset=utf-8'}),name)
  const body=await documentBody(page)
  if(format==='docx') return download(await word(body),name)
  if(format==='txt') return download(new Blob(['\ufeff',Array.from(body.children,e=>e.textContent).join('\n\n')],{type:'text/plain;charset=utf-8'}),name)
  if(format==='html'){
    const head='<!doctype html><html lang="zh-CN"><meta charset="utf-8"><meta name="viewport" content="width=device-width"><style>body{max-width:820px;margin:3rem auto;padding:0 5%;font:16px/1.8 system-ui;overflow-wrap:anywhere}td,th{border:1px solid #ccc;padding:6px}table{border-collapse:collapse}pre{white-space:pre-wrap}</style><body>'
    return download(new Blob([head,body.outerHTML,'</body></html>'],{type:'text/html;charset=utf-8'}),name)
  }
  const {default:html2pdf}=await import('html2pdf.js')
  body.style.cssText='color:#183437;background:white;line-height:1.65;overflow-wrap:anywhere'
  body.querySelectorAll('pre').forEach(pre=>pre.style.whiteSpace='pre-wrap')
  const options={filename:name,margin:14,pagebreak:{mode:['css','legacy'],avoid:['tr','img','h1','h2']},
    html2canvas:{scale:1.5},jsPDF:{unit:'mm',format:'a4'}}
  await html2pdf().set(options).from(body).save()
}
