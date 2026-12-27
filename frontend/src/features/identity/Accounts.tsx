import {useEffect,useState} from 'react'
import {api,type Page} from '../../shared/api'
import {Button} from '../../shared/ui/button'
import {roles,type Staff} from './model'

export function Accounts(){
  const [role,filter]=useState('')
  const [enabled,setEnabled]=useState('')
  const [page,go]=useState(0)
  const [data,setData]=useState<Page<Staff>>()
  const [error,report]=useState('')
  const [revision,refresh]=useState(0)
  useEffect(()=>{
    let active=true
    setData(undefined)
    const params=new URLSearchParams({page:String(page)})
    if(role) params.set('role',role)
    if(enabled) params.set('enabled',enabled)
    api<Page<Staff>>('/users?'+params).then(r=>{if(active)setData(r)})
      .catch(()=>{if(active) report('Staff unavailable. Retry by refreshing.')})
    return ()=>{active=false}
  },[role,enabled,page,revision])

  async function save(form:HTMLFormElement,person?:Staff){
    report('')
    const fields=new FormData(form)
    const selected=fields.getAll('roles')
    if(!selected.length){report('Choose at least one role.');return}
    if(person&&!window.confirm('Change access for '+person.name+'? Existing sessions will end.'))return
    try{
      if(person) await api('/users/'+person.id,'PATCH',{roles:selected,version:person.version,enabled:fields.has('enabled')})
      else {
        await api('/users','POST',{login:fields.get('login'),name:fields.get('name'),initialPassword:fields.get('initialPassword'),roles:selected})
        form.reset()
      }
      refresh(n=>n+1)
    }catch{report('Changes were rejected. Check login, role and password or refresh stale records.')}
  }
  const choices=(person?:Staff)=><fieldset className="flex flex-wrap gap-x-4 text-sm"><legend className="font-semibold">Roles</legend>
    {roles.map(role=><label key={role} className="flex min-h-11 items-center gap-2 text-xs">
      <input type="checkbox" name="roles" value={role} defaultChecked={person?.roles.includes(role)}/>{role}
    </label>)}
  </fieldset>
  return <>
    {error&&<p role="alert" className="bg-danger-bg p-4 text-danger">{error}</p>}
    <details className="panel"><summary className="cursor-pointer font-semibold">Add staff member</summary>
      <form className="mt-4 space-y-4" onSubmit={event=>{event.preventDefault();void save(event.currentTarget)}}>
        <div className="grid gap-4 md:grid-cols-3">
          <label>Login ID<input name="login" required/></label>
          <label>Display name<input name="name" required/></label>
          <label>Initial password<input type="password" name="initialPassword" autoComplete="new-password" required minLength={8}/></label>
        </div>
        {choices()}<Button>Create account</Button>
      </form>
    </details>
    <section className="panel space-y-4">
      <div className="flex flex-wrap gap-4">
        <label>Role<select value={role} onChange={e=>{filter(e.target.value);go(0)}}><option value="">All roles</option>{roles.map(r=><option key={r}>{r}</option>)}</select></label>
        <label>Status<select value={enabled} onChange={e=>{setEnabled(e.target.value);go(0)}}><option value="">All statuses</option><option value="true">Active</option><option value="false">Suspended</option></select></label>
      </div>
      {data?.items.map(person=><details key={person.id+'-'+person.version} className="border-t border-line py-3">
        <summary className="cursor-pointer break-words"><strong>{person.name}</strong> · {person.login} · {person.enabled?'Active':'Suspended'}</summary>
        <form className="mt-4 space-y-3" onSubmit={event=>{event.preventDefault();void save(event.currentTarget,person)}}>
          {choices(person)}
          <label className="flex min-h-11 items-center gap-2"><input type="checkbox" name="enabled" defaultChecked={person.enabled}/>Active</label>
          <Button>Apply access</Button>
        </form>
      </details>)}
      {data?.totalElements===0&&<p>No matching staff.</p>}
      {data&&data.totalPages>1&&<div className="flex gap-4"><Button disabled={!page} onClick={()=>go(page-1)}>Previous</Button><Button disabled={page+1>=data.totalPages} onClick={()=>go(page+1)}>Next</Button></div>}
    </section>
  </>
}
