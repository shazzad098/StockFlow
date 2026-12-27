import {test,expect} from '@playwright/test'
const password=process.env.STOCKFLOW_E2E_PASSWORD
test('manager saves credit and two addresses and cashier sees no limit',async({page})=>{
  test.skip(!password,'Dedicated demo database required')
  test.setTimeout(90000)
  const name='ডেমো '+Date.now()
  const login=async(user:string)=>{
    await page.goto('/customers')
    await page.getByLabel('Login ID').fill(user)
    await page.getByLabel('Password',{exact:true}).fill(password!)
    await page.getByRole('button',{name:'Sign in'}).click()
    await expect(page).toHaveURL('/customers')
  }
  await login('lead')
  await page.getByRole('button',{name:'New customer'}).click()
  await page.getByLabel('Customer name').fill(name)
  await page.getByLabel('Credit limit').fill('800')
  for(let i=0;i<2;i++){
    await page.getByRole('button',{name:'Add address'}).click()
    await page.getByLabel('Street address').nth(i).fill('Test lane '+i)
    await page.getByLabel('Area',{exact:true}).nth(i).fill('North')
    await page.getByLabel('City').nth(i).fill('Demo')
  }
  await page.getByRole('button',{name:'Save customer'}).click()
  const card=page.locator('article').filter({hasText:name})
  await expect(card).toContainText('Test lane 1')
  await expect(card).toContainText('800.00')
  await page.getByRole('button',{name:'Sign out'}).click()
  await expect(page).toHaveURL('/login')
  await login('till-a')
  await expect(card).toContainText('Test lane 0')
  await expect(card).not.toContainText('800.00')
  await card.getByRole('button',{name:'Edit',exact:true}).click()
  await expect(page.getByLabel('Credit limit')).toHaveCount(0)
})

