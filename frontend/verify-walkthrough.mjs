import {chromium,expect} from '@playwright/test'
import {readFile} from 'node:fs/promises'
const browser=await chromium.launch({channel:process.env.STOCKFLOW_BROWSER||'chrome'})
try{
  const page=await browser.newPage({viewport:{width:720,height:480}})
  await page.goto(new URL('../docs/StockFlow.webm',import.meta.url).href)
  const player=page.locator('video')
  await player.waitFor()
  const meta=await player.evaluate(async v=>{
    if(v.readyState<1)await new Promise(resolve=>v.addEventListener('loadedmetadata',resolve,{once:true}))
    v.pause()
    return {width:v.videoWidth,height:v.videoHeight,duration:v.duration}
  })
  console.log('Chrome playback',meta)
  expect(meta.duration).toBeGreaterThan(25)
  expect(Number.isFinite(meta.duration)).toBe(true)
  expect(meta.width).toBe(1440)
  for(const fraction of [0.15,0.5,0.91]){
    await player.evaluate(async(v,f)=>{
      const seek=new Promise(resolve=>v.addEventListener('seeked',resolve,{once:true}))
      v.currentTime=v.duration*f
      await seek
      if(v.error)throw Error('Video decode failed')
    },fraction)
    await page.screenshot({path:'../.tools/frame-'+fraction+'.png'})
  }
  const result=JSON.parse(await readFile('../docs/evidence/classroom.json','utf8'))
  expect(result).toMatchObject({replayed:true,otherDriverStatus:404,stockAfterFailure:6,invoiceCount:1,
    invoice:{total:'983.00',paid:'600.00',due:'383.00',discount:'60.00',vat:'43.00',deliveryFee:'80.00'}})
  console.log('Three seek positions decoded. Sale and stock evidence matched.')
}finally{await browser.close()}
