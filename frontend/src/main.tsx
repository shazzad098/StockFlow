import {createRoot} from 'react-dom/client'
import {AppShell} from './shared/AppShell'
import './styles.css'

createRoot(document.getElementById('root')!).render(
  <AppShell links={[]} title="Staff workspace" account={null}>
    <p role="status">Sign-in is unavailable.</p>
  </AppShell>
)
