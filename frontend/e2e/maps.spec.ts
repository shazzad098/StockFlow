import {test,expect} from '@playwright/test'
const password=process.env.STOCKFLOW_E2E_PASSWORD
test('manual pin survives denied location and tile outage',async({page})=>{
  test.skip(!password,'Dedicated demo server required')
  test.setTimeout(60000)
  const name='Map'+Date.now()
  await page.addInitScript(()=>Object.defineProperty(navigator,'geolocation',{value:{
    getCurrentPosition:(_:unknown,deny:()=>void)=>deny(),
  }}))
  await page.route('https://tile.openstreetmap.org/**',r=>r.abort())
  await page.goto('/customers')
  await page.getByLabel('Login ID').fill('lead')
  await page.getByLabel('Password',{exact:true}).fill(password!)
  await page.getByRole('button',{name:'Sign in'}).click()
  await expect(page).toHaveURL('/customers')
  const csrf=await (await page.request.get('/api/v1/csrf')).json()
  const created=await page.request.post('/api/v1/customers',{headers:{'X-CSRF-TOKEN':csrf.token},
    data:{name,type:'RETAIL',addresses:[{address:'Test lane',area:'South',city:'Demo'}]}})
  expect(created.status()).toBe(201)
  const person=await created.json()
  await page.reload()
  const row=page.locator('article').filter({hasText:name})
  await expect(row).toContainText('Manual dispatch')
  await row.getByText('Edit location').click()
  await row.getByText('Use device location').click()
  await expect(row).toContainText('Location unavailable')
  await row.getByText('Show map').click()
  await expect(row).toContainText('Map tiles unavailable')
  await expect(row.getByRole('link',{name:'OpenStreetMap',exact:true})).toBeVisible()
  await row.getByLabel('Latitude').fill('23.812345')
  await row.getByLabel('Longitude').fill('90.412345')
  await row.getByText('Save pin').click()
  await expect(row).toContainText('23.812345, 90.412345')
  await expect(row).toContainText('Test lane')
  const token=await (await page.request.get('/api/v1/csrf')).json()
  const stale=await page.request.put('/api/v1/customers/'+person.id+'/location',{headers:{'X-CSRF-TOKEN':token.token},
    data:{version:person.version,addressId:person.addresses[0].id,latitude:20,longitude:90}})
  expect(stale.status()).toBe(409)
})
