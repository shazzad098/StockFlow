import {test,expect,type Page} from '@playwright/test'

const password=process.env.STOCKFLOW_E2E_PASSWORD
const people=[
  ['owner','/dashboard','Dashboard'],
  ['lead','/dashboard','Dashboard'],
  ['till-a','/pos','Point of sale'],
  ['rider-a','/my-deliveries','My deliveries'],
] as const

async function login(page:Page,name:string){
  await page.getByLabel('Login ID').fill(name)
  await page.getByLabel('Password',{exact:true}).fill(password!)
  await page.getByRole('button',{name:'Sign in'}).click()
}
test.describe('demo API',()=>{
  test.skip(!password,'Dedicated demo database required')
  test.setTimeout(60000)
  for(const [name,path,heading] of people){
    test(name+' landing, deep links and logout',async({page})=>{
      await page.goto('/')
      await login(page,name)
      await expect(page).toHaveURL(path)
      await expect(page.getByRole('heading',{name:heading,exact:true})).toBeVisible()
      await page.goto('/admin/users')
      await expect(page).toHaveURL(name==='owner'?'/admin/users':path)
      if(name!=='owner')await expect(page.getByText('Staff accounts')).toHaveCount(0)
      await page.getByRole('button',{name:'Sign out'}).click()
      await expect(page).toHaveURL('/login')
      await expect(page.locator('nav')).toHaveCount(0)
      await page.goto(path)
      await expect(page).toHaveURL('/login')
    })
  }
  test('rejects incorrect password without losing login',async({page})=>{
    await page.goto('/login')
    await login(page,'missing-user')
    await expect(page.getByRole('alert')).toBeVisible()
    await expect(page.getByLabel('Login ID')).toHaveValue('missing-user')
    await expect(page.getByLabel('Password',{exact:true})).toHaveValue('')
    await expect(page.getByLabel('Password',{exact:true})).toBeFocused()
  })
})
for(const width of [360,768,1280,1440]){
  test('shell at '+width,async ({page})=>{
    await page.route('**/api/v1/sessions/current',route=>route.fulfill({json:{
      id:4,login:'rider-a',name:'পরীক্ষামূলক পরিবহন কর্মী',roles:['DRIVER'],capabilities:['my-deliveries','profile'],
    }}))
    await page.route('**/api/v1/deliveries**',route=>route.fulfill({json:{items:[],totalPages:0}}))
    await page.setViewportSize({width,height:800})
    await page.goto('/admin/users')
    await expect(page.getByRole('heading',{name:'My deliveries'})).toBeVisible()
    if(width<1280){
      const open=page.getByRole('button',{name:'Open menu'})
      await page.keyboard.press('Tab')
      await expect(open).toBeFocused()
      await page.keyboard.press('Enter')
      await expect(page.getByRole('dialog')).toBeVisible()
      await page.keyboard.press('Escape')
      await expect(open).toBeFocused()
    }else await expect(page.getByRole('complementary')).toHaveCSS('width','232px')
    expect(await page.evaluate(()=>document.documentElement.scrollWidth)).toBe(width)
  })
}

