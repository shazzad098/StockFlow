import {test,expect} from '@playwright/test'
for(const width of [360,768,1280,1440]){
  test('shell at '+width,async ({page})=>{
    await page.setViewportSize({width,height:800})
    await page.goto('/')
    await expect(page.getByRole('heading',{name:'Staff workspace'})).toBeVisible()
    if(width<1280){
      const open=page.getByRole('button',{name:'Open menu'})
      await open.click()
      await expect(page.getByRole('dialog')).toBeVisible()
      await page.keyboard.press('Escape')
      await expect(open).toBeFocused()
    }else await expect(page.getByRole('complementary')).toHaveCSS('width','232px')
    expect(await page.evaluate(()=>document.documentElement.scrollWidth)).toBe(width)
  })
}
