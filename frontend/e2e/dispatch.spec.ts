import {test,expect} from '@playwright/test'
const password=process.env.STOCKFLOW_E2E_PASSWORD
test('assign pinned stop and enforce driver scope',async({page})=>{
  test.skip(!password,'Dedicated demo server required')
  test.setTimeout(60000)
  const key='K'+Date.now()
  async function login(name:string){
    await page.goto('/pos')
    await page.getByLabel('Login ID').fill(name)
    await page.getByLabel('Password',{exact:true}).fill(password!)
    await page.getByRole('button',{name:'Sign in'}).click()
    await expect(page).toHaveURL(name==='lead'?'/pos':'/my-deliveries')
  }
  await login('lead')
  async function command(path:string,data:unknown,method='POST'){
    const csrf=await (await page.request.get('/api/v1/csrf')).json()
    const r=await page.request.fetch('/api/v1/'+path,{method,data,headers:{
      'X-CSRF-TOKEN':csrf.token,'Idempotency-Key':crypto.randomUUID()}})
    expect(r.ok(),path+" "+r.status()).toBeTruthy()
    return r.json()
  }
  const category=await command('categories',{name:key})
  const item=await command('products',{name:'Test lamp',categoryId:category.id,variants:[
    {sku:key,label:'18 W',unit:'pc',purchaseCost:'160.00',retailPrice:'230.00',wholesalePrice:'200.00'}]})
  const variantId=item.variants[0].id
  const supplier=await command('suppliers',{company:key,contact:'Demo',phone:'TEST',leadDays:2})
  const order=await command('purchases',{supplierId:supplier.id,supplierInvoiceNo:key,items:[{variantId,quantity:10,unitCost:'160.00'}]})
  await command('purchases/'+order.id,{state:'ORDERED',version:0},'PATCH')
  await command('purchases/'+order.id+'/receipts',{warehouseId:1,items:[{purchaseItemId:order.items[0].id,quantity:10}]})
const buyer=await command('customers',{name:key,type:'RETAIL',creditLimit:'1000.00',addresses:[
    {label:'Home',address:'Lane A',city:'Demo',area:key,isDefault:true}]})
  const addressId=buyer.addresses[0].id
  await command('customers/'+buyer.id+'/location',{version:buyer.version,addressId,latitude:23.8,longitude:90.4},'PUT')
  const {quoteId}=await command('deliveries/quote',{addressId,method:'MANUAL',manualFee:'80.00'})
  const cart={customerId:buyer.id,deliveryQuoteId:quoteId,items:[{variantId,quantity:1}],method:'CASH',paid:'310.00'}
  const {previewId}=await command('sales/preview',cart)
  const {deliveryId}=await command('sales',{...cart,previewId})
  const read=(path:string)=>page.request.get('/api/v1/'+path)
  await page.route('https://tile.openstreetmap.org/**',route=>route.abort())
  await page.goto('/dispatch')
  await page.getByLabel('District / area').fill(key)
  await page.getByText('Apply filters').click()
  await page.getByText('Show map').click()
  const pin=page.locator('.dispatch-dot[title="'+key+'"]')
  await pin.click()
  await expect(page.getByText(/Map tiles unavailable/)).toBeVisible()
  await page.getByLabel('Assign to').selectOption({label:'rider-a'})
  await page.getByText('Confirm assignment').click()
  await expect(page.getByText('Stop '+deliveryId+' · assigned')).toBeVisible()
  await expect(pin).toBeVisible()
  const switchTo=async(name:string)=>{
    await page.getByRole('button',{name:'Sign out'}).click()
    await expect(page).toHaveURL('/login')
    await login(name)
  }
  await switchTo('rider-b')
  for(const path of ['deliveries','map/deliveries']){
    expect((await (await read(path+'?district='+key)).json()).items).toHaveLength(0)
  }
  expect((await read('deliveries/'+deliveryId)).status()).toBe(404)
  expect((await read('map/customers')).status()).toBe(403)
  await switchTo('rider-a')
  const stop=await (await read('deliveries/'+deliveryId)).json()
  expect(stop.name).toBe(key)
  expect(stop).not.toHaveProperty('total')
  expect((await (await read('map/deliveries?bbox=90,23,91,24&district='+key)).json()).items).toEqual([stop])
  expect((await (await read('map/deliveries?bbox=10,10,20,20&district='+key)).json()).items).toHaveLength(0)
  await page.setViewportSize({width:360,height:800})
  const card=page.locator('#row-'+deliveryId)
  await card.getByRole('button').first().click()
  await page.getByText('Accept pickup').click()
  await expect(page.getByText('Stop '+deliveryId+' · out for delivery')).toBeVisible()
  await card.getByRole('button').first().click()
  expect(await page.evaluate(()=>document.documentElement.scrollWidth)).toBe(360)
  await page.screenshot({path:'../docs/evidence/driver-360.png',fullPage:true})
  page.once('dialog',d=>d.accept())
  await page.getByText('Mark delivered').click()
  await expect(page.getByText('Stop '+deliveryId+' · delivered')).toBeVisible()
  await expect(card).toHaveCount(0)
  expect((await read('deliveries/'+deliveryId)).status()).toBe(404)
})
