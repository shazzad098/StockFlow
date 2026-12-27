import {test,expect} from '@playwright/test'
const password=process.env.STOCKFLOW_E2E_PASSWORD
test('manager dashboard and empty period',async({page})=>{
  test.skip(!password,'Dedicated demo database required')
  test.setTimeout(60000)
  await page.goto('/dashboard')
  await page.getByLabel('Login ID').fill('lead')
  await page.getByLabel('Password',{exact:true}).fill(password!)
  await page.getByRole('button',{name:'Sign in'}).click()
  await expect(page.getByText('Net sales',{exact:true})).toBeVisible({timeout:12000})
  await page.getByLabel('From',{exact:true}).fill('2000-01-01')
  await page.getByLabel('To',{exact:true}).fill('2000-01-01')
  await page.getByRole('button',{name:'Refresh'}).click()
  await expect(page.getByRole('link',{name:/^Net sales/})).toHaveAttribute('href','/sales?from=2000-01-01&to=2000-01-01')
  await expect(page.getByText('No posted sales in this period.')).toBeVisible()
  await page.getByRole('link',{name:/^Net sales/}).click()
  await expect(page.getByText('No posted sales in this period.')).toBeVisible()
})
