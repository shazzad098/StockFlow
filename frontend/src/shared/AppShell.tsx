import {useRef, type ReactNode} from 'react'
import {Layers, Menu, X} from 'lucide-react'
import {Button} from './ui/button'

export function Brand(){
  return <div className="flex items-center gap-3 text-2xl font-bold tracking-tight">
    <span className="grid size-10 place-items-center rounded-xl bg-primary text-white"><Layers aria-hidden="true"/></span>
    StockFlow
  </div>
}
export type Link = {path:string;name:string;icon:ReactNode}
export function AppShell({links,title,children,account}:{links:Link[];title:string;children:ReactNode;account:ReactNode}){
  const drawer=useRef<HTMLDialogElement>(null)
  const nav=<nav aria-label="Workspace" className="space-y-1 p-4">
    {links.map(link=><a className="flex items-center gap-3 rounded-lg p-3 hover:bg-canvas aria-[current=page]:bg-teal-50 aria-[current=page]:text-primary"
      key={link.path} href={link.path} aria-current={location.pathname===link.path?'page':undefined}>{link.icon}{link.name}</a>)}
  </nav>
  return <div className="min-h-screen xl:pl-[232px]">
    <aside className="fixed overflow-y-auto inset-y-0 left-0 hidden w-[232px] border-r border-line bg-white xl:block">
      <div className="flex h-16 items-center px-6"><Brand/></div>{nav}
    </aside>
    <dialog ref={drawer} aria-label="Navigation" className="m-0 h-dvh max-h-none w-72 text-ink backdrop:bg-ink/40">
      <div className="flex justify-between pl-4 pt-2"><Brand/><Button variant="ghost" aria-label="Close menu" onClick={()=>drawer.current?.close()}><X/></Button></div>{nav}
    </dialog>
    <header className="flex h-16 items-center justify-between border-b border-line bg-white px-4 md:px-6">
      <Button variant="ghost" className="xl:hidden" aria-label="Open menu" onClick={()=>drawer.current?.showModal()}><Menu/></Button>
      <span className="hidden text-sm font-medium text-muted xl:block">Staff workspace</span>{account}
    </header>
    <main className="mx-auto max-w-[1600px] space-y-6 p-4 md:p-6"><h1>{title}</h1>{children}</main>
  </div>
}

