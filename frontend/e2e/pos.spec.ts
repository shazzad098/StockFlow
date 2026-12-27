import {test,expect} from '@playwright/test'
const password=process.env.STOCKFLOW_E2E_PASSWORD
test('keyboard cart, shortage and lost response replay',async({page})=>{
  test.skip(!password,'Dedicated demo server required')
  test.setTimeout(60000)
  const key='K'+Date.now()
  async function login(name:string){
    await page.goto('/pos')
    await page.getByLabel('Login ID').fill(name)
    await page.getByLabel('Password',{exact:true}).fill(password!)
    await page.getByRole('button',{name:'Sign in'}).click()
    await expect(page).toHaveURL('/pos')
  }
  await login('lead')
  async function command(path:string,data:unknown,method='POST'){
    const csrf=await (await page.request.get('/api/v1/csrf')).json()
    const r=await page.request.fetch('/api/v1/'+path,{method,data,headers:{
      'X-CSRF-TOKEN':csrf.token,'Idempotency-Key':crypto.randomUUID()}})
    expect(r.ok()).toBeTruthy()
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
  await page.getByRole('button',{name:'Sign out'}).click()
  await expect(page).toHaveURL('/login')
  await login('till-a')
  const search=page.getByRole('searchbox')
  await expect(search).toBeFocused()
  await search.fill('test lamp')
  await search.press('Enter')
  await expect(page.getByRole('button',{name:new RegExp(key+' · Test lamp')})).toBeVisible()
  await search.fill('')
  for(let i=1;i<=2;i++){
    await page.keyboard.type(i===1?key.toLowerCase():key)
    await page.keyboard.press('Enter')
    await expect(page.getByLabel('Quantity')).toHaveValue(String(i))
  }
  await page.getByLabel('Quantity').fill('11')
  await page.getByText('Review sale',{exact:true}).first().click()
  await page.getByRole('button',{name:'Confirm sale'}).click()
  await expect(page.getByRole('alert')).toContainText('Only 10')
  await expect(page.getByLabel('Quantity')).toHaveValue('11')
  await page.getByLabel('Quantity').fill('2')
  await page.getByRole('button',{name:'Review sale'}).click()
  await expect(page.getByRole('dialog')).toContainText('460.00')
  let invoice=''
  let sent=''
  await page.route('**/api/v1/sales',async route=>{
    const result=await route.fetch()
    expect(result.status()).toBe(201)
    invoice=(await result.json()).invoiceNumber
    sent=route.request().headers()['idempotency-key']
    await route.abort()
  },{times:1})
  await page.getByRole('button',{name:'Confirm sale'}).click()
  const replay=page.waitForResponse(r=>r.url().endsWith('/api/v1/sales'))
  await page.getByText('Retry unchanged sale').click()
  const response=await replay
  expect(response.headers()['idempotent-replay']).toBe('true')
  expect(response.request().headers()['idempotency-key']).toEqual(sent)
  await expect(page.getByRole('heading',{name:invoice})).toBeVisible()
  await expect(page.getByText('Outstanding now · BDT 0.00')).toBeVisible()
  const stock=await (await page.request.get('/api/v1/inventory?variantId='+variantId)).json()
  expect(stock.items[0].onHand).toBe(8)
  expect(stock.items[0].averageCost).toBeUndefined()
  await page.getByRole('button',{name:'Sign out'}).click()
  await expect(page).toHaveURL('/login')
  await login('lead')
  await page.goto('/payments?direction=OUT')
  const bill=page.locator('.panel').filter({hasText:key})
  await bill.getByRole('button',{name:'Pay supplier'}).click()
  await expect(page.getByLabel('Amount')).toHaveValue('1600.00')
  page.once('dialog',d=>d.accept())
  await page.getByRole('button',{name:'Record payment'}).click()
  await expect(page.getByText(/Payment #.* recorded/)).toBeVisible()
  await expect(bill).toContainText('Due BDT 0.00')
})

