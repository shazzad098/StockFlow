import {renderToStaticMarkup} from 'react-dom/server'
import {expect,it} from 'vitest'
import {AppShell} from './AppShell'

it('renders only the supplied workspace content before sign-in',()=>{
  const html=renderToStaticMarkup(<AppShell links={[]} title="Workspace" account={null}>Signed out</AppShell>)
  expect(html).toContain('StockFlow')
  expect(html).toContain('Signed out')
  expect(html).not.toContain('href=')
})
