import {useEffect,useState} from 'react'
import {createRoot} from 'react-dom/client'
import {Box,CircleUserRound,LayoutDashboard,LogOut,ShoppingCart,Truck,UsersRound} from 'lucide-react'
import {AppShell} from './shared/AppShell'
import {Button} from './shared/ui/button'
import {api,ApiFailure,forgetToken} from './shared/api'
import {SignIn} from './features/identity/SignIn'
import {Accounts} from './features/identity/Accounts'
import {Profile} from './features/identity/Profile'
import {landing,type Staff} from './features/identity/model'
import {Products} from './features/catalog/Products'
import {Directory} from './features/partners/Directory'
import {Purchases} from './features/purchasing/Purchases'
import {Inventory} from './features/purchasing/Inventory'
import {Pos} from './features/sales/Pos'
import {InvoicePreview,Sales} from './features/sales/Sales'
import {Payments} from './features/finance/Payments'
import {Dashboard} from './features/reporting/Dashboard'
import {Board} from './features/dispatch/Board'
import './styles.css'

const routes=[
  {path:'/dashboard',name:'Dashboard',cap:'dashboard',icon:<LayoutDashboard/>},
  {path:'/pos',name:'Point of sale',cap:'pos',icon:<ShoppingCart/>},
  {path:'/sales',name:'Sales',cap:'sales',icon:<ShoppingCart/>},
  {path:'/products',name:'Products',cap:'products',icon:<Box/>},
  {path:'/inventory',name:'Inventory',cap:'inventory',icon:<Box/>},
  {path:'/purchases',name:'Purchase orders',cap:'purchases',icon:<Truck/>},
  {path:'/customers',name:'Customers',cap:'customers',icon:<UsersRound/>},
  {path:'/suppliers',name:'Suppliers',cap:'suppliers',icon:<Truck/>},
  {path:'/payments',name:'Payments',cap:'sales',icon:<ShoppingCart/>},
  {path:'/dispatch',name:'Dispatch',cap:'dispatch',icon:<Truck/>},
  {path:'/my-deliveries',name:'My deliveries',cap:'my-deliveries',icon:<Truck/>},
  {path:'/admin/users',name:'Staff accounts',cap:'users',icon:<UsersRound/>},
  {path:'/profile',name:'My profile',cap:'profile',icon:<CircleUserRound/>},
]
const permitted=(user:Staff)=>routes.filter(route=>user.capabilities.includes(route.cap))
const basePath=(path:string)=>/^\/sales\/\d+$/.test(path)?'/sales':path
const requested=location.pathname+location.search
function clear(){
  forgetToken()
  history.replaceState(null,'','/login')
}
function App(){
  const [user,setUser]=useState<Staff|null>()
  const [unavailable,offline]=useState(false)
  const [failed,setFailed]=useState(false)
  function end(){clear();setUser(null);setFailed(false)}
  function enter(person:Staff,path:string){
    history.replaceState(null,'',permitted(person).some(r=>r.path===basePath(path.split("?")[0]!))?path:landing(person))
    setUser(person)
  }
  useEffect(()=>{
    let active=true
    function refresh(){
      api<Staff>('/sessions/current').then(person=>{
        if(active){offline(false);enter(person,location.pathname+location.search)}
      }).catch(error=>{
        if(!active)return
        if(error instanceof ApiFailure&&error.problem.status===401)end()
        else{setUser(undefined);offline(true)}
      })
    }
    const restore=(event:PageTransitionEvent)=>{if(event.persisted)location.reload()}
    window.addEventListener('pageshow',restore)
    window.addEventListener('session-ended',end)
    refresh()
    return ()=>{active=false;window.removeEventListener('session-ended',end);window.removeEventListener('pageshow',restore)}
  },[])
  useEffect(()=>{
    if(!user)return
    let active=true
    function check(){
      if(document.hidden)return
      api<Staff>('/sessions/current').then(person=>{
        if(active && person.id!==user!.id)location.replace('/')
      }).catch(()=>{/* Unauthorized responses already clear the session. */})
    }
    document.addEventListener('visibilitychange',check)
    return ()=>{active=false;document.removeEventListener('visibilitychange',check)}
  },[user])
  if(unavailable)return <main className="p-8"><h1>Workspace unavailable</h1><Button onClick={()=>location.reload()}>Retry</Button></main>
  if(user===undefined)return <p className="p-8" role="status">Checking session…</p>
  if(!user)return <SignIn onLogin={async(login,password)=>enter(await api('/sessions','POST',{login,password}),requested)}/>
  const links=permitted(user)
  const route=links.find(link=>link.path===basePath(location.pathname))!
  async function logout(){
    try{await api('/sessions/current','DELETE');end()}
    catch(error){if(!(error instanceof ApiFailure&&error.problem.status===401))setFailed(true)}
  }
  return <AppShell links={links} title={route.name} account={<div className="flex min-w-0 items-center gap-3">
    <a className="truncate font-medium" href="/profile">{user.name}</a>
    <Button variant="ghost" aria-label="Sign out" onClick={logout}><LogOut size={18}/><span className="hidden md:block">Sign out</span></Button>
  </div>}>
    {failed&&<p role="alert">Could not sign out. Check your connection and retry.</p>}
    {['dispatch','my-deliveries'].includes(route.cap)?<Board manage={route.cap==='dispatch'}/>:
    ['customers','suppliers'].includes(route.cap)?<Directory supplier={route.cap==='suppliers'} manage={user.capabilities.includes('purchases')}/>:
    route.cap==='inventory'?<Inventory/>:
    route.cap==='purchases'?<Purchases/>:
    route.cap==='dashboard'?<Dashboard/>:
    route.cap==='pos'?<Pos actorId={user.id} manage={user.capabilities.includes('purchases')}/>:
    route.path==='/payments'?<Payments manage={user.capabilities.includes('purchases')}/>:
    route.cap==='sales'?(location.pathname==='/sales'?<Sales/>:<InvoicePreview id={location.pathname.slice(7)}/>):
    route.cap==='products'?<Products manage={user.capabilities.includes('purchases')}/>:
    route.cap==='profile'?<Profile user={user} change={setUser} logout={end}/>:
      route.cap==='users'?<Accounts/>:
      <div className="panel"><h2>Welcome, {user.name}</h2><p className="my-3 text-muted">This module is under development.</p>
        <Button asChild variant="outline"><a href="/profile">View my profile</a></Button></div>}
  </AppShell>
}
createRoot(document.getElementById('root')!).render(<App/>)

