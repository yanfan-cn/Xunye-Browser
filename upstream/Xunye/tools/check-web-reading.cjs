// No network or site scripts. Run the exact production DOM probes in a minimal DOM.
const assert = require('node:assert/strict')
const {readFileSync} = require('node:fs')
const {join} = require('node:path')
const {runInNewContext} = require('node:vm')
const folder = join(__dirname, '../app/src/main/java/io/legado/app/browser/reader')
function script(file, name = 'SCRIPT') {
  const text = readFileSync(join(folder, file + '.kt'), 'utf8')
  const result = text.match(new RegExp('val ' + name + '\\s*=\\s*"""([\\s\\S]*?)"""'))
  assert.ok(result, file)
  return result[1]
}
const discover = script('WebTocDiscoverJs')
const analyze = script('WebPageAnalyzeJs')
const more = script('WebReaderRenderService', 'MORE')
const snapshot = script('WebReaderRenderService', 'SNAPSHOT')
const el = data => ({
  ...data, innerText: data.text || '', children: [], getClientRects: () => [1],
  getAttribute: key => data[key] || null, querySelector: () => null,
  closest: selector => (data.junk && selector.includes('aside') ||
    data.scoped && selector.includes('.chaplist-box') ||
    data.strip && selector.includes('.readerContainer')) ? {} : null
})
function live({url, links = [], pictures = [], strip = false, title = 'Book', body = '', catalog = false}) {
  const location = new URL(url)
  const imgs = pictures.map(el)
  const area = {innerText: '', querySelector: () => null, querySelectorAll: () => imgs.filter(x => x.strip)}
  const document = {
    baseURI: url, title, body: {innerText: body},
    querySelector: s => s.includes('.readerContainer') && strip ? area :
      s.includes('.chaplist-box') && catalog ? {} : null,
    querySelectorAll: s => s === 'img' ? imgs : links.map(el)
  }
  const run = code => JSON.parse(runInNewContext(code, {location, document, URL}, {timeout: 2000}))
  return {toc: run(discover), reading: run(analyze)}
}
if (process.argv.includes('--stdin')) {
  const input = JSON.parse(readFileSync(0, 'utf8'))
  process.stdout.write(JSON.stringify(live(input)))
  process.exit(0)
}
const url = 'https://example.org/Book/529'
const links = [
  {text:'上一回', href:'528'}, {text:'返回详情', href:'../Book/'}, {text:'下一回', href:'530'},
  {text:'下一页', href:'529_2'}, {text:'第1回', href:'/other/1', junk:true},
  {text:'第2回', href:'https://another.example/2'}, {text:'test', href:'javascript:alert(0)'},
  {text:'第3回', href:'https://abc:pass@example.org/3'}
]
const chapter = live({url, links, body:'字'.repeat(300)})
assert.deepEqual(chapter.toc.links.map(x => x[0]), ['上一回','返回详情','下一回','下一页'])
assert.equal(chapter.toc.links[1][1], 'https://example.org/Book/')
assert.equal(chapter.reading.kind, 'novel')
const chapters = Array.from({length:800}, (_,n) => ({text:'第'+(n+1)+'回', href:String(n+1), scoped:true}))
const all = live({url, links:chapters, catalog:true, body:'页'.repeat(500)})
assert.equal(all.toc.links.length, 800)
assert.equal(all.toc.links[528][1], url)
assert.equal(all.toc.links[528][2], true)
assert.equal(all.reading.kind, 'unknown')
const messy = live({url, links:[
  {href:'?book=2&chapter=10', text:'10'}, {href:'?book=3&chapter=10', text:'10'},
  {href:'#/read/2', text:'上'}, {href:'#/read/3', text:'下'},
  {'data-url':'/AC/part', text:'下'}, {href:'/ac/part', text:'上'}
]})
assert.equal(new Set(messy.toc.links.map(x => x[1])).size, 6)
const rec = {src:'https://cdn.example/recommended.jpg', naturalWidth:800, naturalHeight:1200}
const empty = live({url, strip:true, body:'推荐'.repeat(500), pictures:[rec]})
assert.equal(empty.reading.kind, 'manga')
assert.equal(empty.toc.pendingStrip, true)
assert.equal(empty.reading.images.length, 0)
const lazy = {strip:true, src:'loading.gif', 'data-original':'/pages/1.jpg', naturalWidth:1, naturalHeight:1}
const late = live({url, strip:true, pictures:[rec,lazy,lazy,
  {strip:true,'data-src':'/pages/2.webp'}, {strip:true,src:'/ads/3.jpg'}, {strip:true,src:'/pages/4.jpg',junk:true}]})
assert.deepEqual(late.reading.images.map(x => x.url),['https://example.org/pages/1.jpg','https://example.org/pages/2.webp'])
assert.equal(late.reading.images[0].strip, true)
assert.equal(live({url,body:'正文'.repeat(500),pictures:[rec,rec,rec]}).reading.kind,'novel')
let clicks = 0
const button = text => el({text,click:()=>clicks++})
const click = nodes => runInNewContext(more, {document:{querySelectorAll:()=>nodes}}, {timeout:500})
assert.equal(click([button('登录后查看更多章节'),button('加载更多推荐'),button('购买本章')]),'')
assert.equal(click([button('大人，更多话点这里')]),'yes')
assert.equal(clicks,1)
assert.equal(runInNewContext(snapshot, {document:{body:null}}),'')
assert.ok(!/\.click\(|scrollBy|location\s*=/.test(discover+analyze))
// The live chapter may be linked from a non-anchor. Numeric option values are IDs,
// not evidence of a real URL. An image-only catalog icon can carry its label in alt.
const routes = live({url,links:[
  {'data-href':'/Book/11',text:'下一章'}, {'data-link':'/Book/9',text:'上一章'},
  {tagName:'OPTION',value:'13',text:'第13章'}, {'data-link':'14',text:'第14章'}, {'data-url':'https://other.test/x',text:'目录'}
]})
assert.deepEqual(routes.toc.links.map(x=>x[1]),['https://example.org/Book/11','https://example.org/Book/9'])
const numericNav = [{'data-link':'530',text:'下一章'}]
assert.equal(live({url,links:numericNav}).toc.links[0][1],'https://example.org/Book/530')
assert.equal(live({url:'https://example.org/Book/view?cid=529',links:numericNav}).toc.links.length,0)
const dir = discover.replace('const directory = false;', 'const directory = true;')
const captured = JSON.parse(runInNewContext(dir,{
  location:new URL(url),URL,
  document:{baseURI:url,title:'',querySelector:()=>null,querySelectorAll:()=>[
    el({text:'首页',href:'/'}),el({text:'第87话',href:'87',scoped:true}),el({text:'第88话',href:'88',scoped:true}),
    el({text:'第89话',href:'https://other.test/89',scoped:true})
  ]}
}))
assert.deepEqual(captured.links.map(x=>x[0]),['第87话','第88话'])

// The site attaches its listener to the button, not the surrounding div.
const hit=[]
const inner={...button('大人，更多话点这里'),tagName:'BUTTON',dataset:{},click:()=>hit.push('button')}
const outer={...inner,tagName:'DIV',children:[inner],querySelector:s=>s.includes('button')?inner:null,click:()=>hit.push('div')}
assert.equal(click([outer,inner]),'yes')
assert.equal(click([outer,inner]),'')
assert.deepEqual(hit,['button'])
const adScript=readFileSync(join(folder,'../engine/BrowserShieldJs.kt'),'utf8')
  .match(/fun cosmeticPopupScript\(\): String = """([\s\S]*?)"""/)[1]
let style, rerun
const shell = (text, isDirectory=false) => ({
  textContent:text, dataset:{}, flag:false, closest:()=>null,
  querySelector:s=>isDirectory&&s.includes('catalog')?{}:null,
  setAttribute(){this.flag=true},removeAttribute(){this.flag=false},hasAttribute(){return this.flag}
})
const picker=shell('',true),delayedMenu=shell(''),tools=shell('返回 目录 设置'),promo=shell('立即领取')
const nodes=[picker,delayedMenu,tools,promo]
const context={
  document:{
    getElementById:()=>style,createElement:()=>({}),head:{appendChild:s=>style=s},
    documentElement:{},querySelectorAll:()=>nodes
  },
  window:{getComputedStyle:()=>({position:'fixed',zIndex:'10'})},
  setTimeout:f=>{rerun=f;return 1},MutationObserver:class{observe(){}}
}
runInNewContext(adScript,context)
assert.equal(picker.flag,false)
assert.equal(tools.flag,false)
assert.equal(promo.flag,true)
assert.equal(delayedMenu.flag,true)
delayedMenu.textContent='章节目录 第一章 第二章'
rerun()
assert.equal(delayedMenu.flag,false)
assert.ok(style.textContent.includes('advertise') && style.textContent.includes('doubleclick'))
assert.ok(!style.textContent.includes('[class*="popup"'))
console.log('PASS 12 groups: navigation, 800 rows, routes, empty strip, lazy order, article, isolated more, read-only DOM, data links, tab directory, nested button, reader overlays')
