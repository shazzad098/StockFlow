import {useState, type FormEvent} from 'react'
import {ArrowRight, Eye, EyeOff, LockKeyhole, UserRound} from 'lucide-react'
import {Brand} from '../../shared/AppShell'
import {Button} from '../../shared/ui/button'

type Props = {onLogin:(login:string,password:string)=>Promise<void>}
export function SignIn({onLogin}:Props){
  const [visible,show]=useState(false)
  const [pending,setPending]=useState(false)
  const [error,report]=useState('')
  async function submit(event:FormEvent<HTMLFormElement>){
    event.preventDefault()
    if(pending) return
    setPending(true)
    report('')
    const form=event.currentTarget
    const fields=new FormData(form)
    try{
      await onLogin(String(fields.get('login')),String(fields.get('password')))
    }catch{
      report('Sign-in failed. Check your details and try again.')
      form.querySelector('input[name=password]')!.setAttribute('type','password')
      show(false)
      const password=form.elements.namedItem('password') as HTMLInputElement
      password.value=''
      password.focus()
    }finally{setPending(false)}
  }
  return <main className="grid min-h-dvh bg-white lg:grid-cols-[1.08fr_1fr]">
    <div className="relative hidden overflow-hidden bg-ink text-white lg:flex lg:flex-col lg:justify-between lg:px-[5vw] lg:py-12">
      <Brand/>
      <div className="mt-14">
        <p className="mb-5 flex items-center gap-3 text-xs font-semibold tracking-[.18em] text-teal-200"><span className="h-px w-9 bg-teal-300"/>RETAIL OPERATIONS</p>
        <p className="text-[clamp(36px,3.6vw,64px)] leading-[1.1] font-semibold tracking-tight">From the stockroom<br/>to the doorstep.</p>
      </div>
      <img src="/warehouse.svg" className="mx-auto w-full max-w-xl" alt=""/>
    </div>
    <div className="flex items-center justify-center px-6 py-10">
      <div className="w-full max-w-[392px]">
        <div className="mb-14 lg:hidden"><Brand/></div>
        <h1 className="text-[32px] leading-10">Staff sign in</h1>
        <p className="mt-2 text-muted">Enter your details to open your workspace.</p>
        <form className="mt-9 space-y-6" onSubmit={submit}>
          <label>Login ID<span className="relative mt-2 block">
            <UserRound className="absolute top-3.5 left-4 text-muted" size={19}/>
            <input name="login" autoComplete="username" className="h-12 pl-12" placeholder="Your login ID" required/>
          </span></label>
          <label>Password<span className="relative mt-2 block">
            <LockKeyhole className="absolute top-3.5 left-4 text-muted" size={19}/>
            <input name="password" className="h-12 px-12" type={visible?'text':'password'} autoComplete="current-password" placeholder="Enter password" required/>
            <button type="button" className="absolute top-0 right-0 grid size-12 place-items-center text-muted" aria-label={visible?'Hide password':'Show password'} onClick={()=>show(!visible)}>{visible?<EyeOff size={19}/>:<Eye size={19}/>}</button>
          </span></label>
          {error&&<p role="alert" className="rounded-lg bg-danger-bg p-3 text-sm text-danger">{error}</p>}
          <Button disabled={pending} className="h-12 w-full">{pending?'Signing in…':'Sign in'}<ArrowRight size={18}/></Button>
        </form>
      </div>
    </div>
  </main>
}
