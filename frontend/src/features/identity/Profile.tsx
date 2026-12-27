import {useState} from 'react'
import {api} from '../../shared/api'
import {Button} from '../../shared/ui/button'
import type {Staff} from './model'

export function Profile({user,change,logout}:{user:Staff;change:(u:Staff)=>void;logout:()=>void}){
  const [status,setStatus]=useState('')
  const [error,setError]=useState('')
  return <div className="grid gap-6 md:grid-cols-2">
    <form className="panel space-y-5" onSubmit={async event=>{
      event.preventDefault()
      const fields=new FormData(event.currentTarget)
      try{
        change(await api<Staff>('/profile','PATCH',{name:fields.get('name'),email:fields.get('email')||null,version:user.version}))
        setStatus('Contact details saved.')
      }catch{setStatus('Could not save changes. Check the fields or refresh your profile.')}
    }}>
      <h2>Contact details</h2>
      <p className="text-sm text-muted">{user.login} · {user.roles.join(', ')}</p>
      <label>Display name<input name="name" required defaultValue={user.name}/></label>
      <label>Email<input type="email" name="email" defaultValue={user.email??''}/></label>
      <Button>Save changes</Button><p role="status">{status}</p>
    </form>
    <form className="panel space-y-5" onSubmit={async event=>{
      event.preventDefault()
      try{
        await api('/profile/password','POST',Object.fromEntries(new FormData(event.currentTarget)))
        logout()
      } catch{setError('Check your current password and the new password length.')}
    }}>
      <h2>Change password</h2>
      <p className="text-sm text-muted">Changing your password signs you out on all devices.</p>
      <label>Current password<input required name="currentPassword" autoComplete="current-password" type="password"/></label>
      <label>New password<input required minLength={8} name="newPassword" autoComplete="new-password" type="password"/></label>
      <Button>Update password</Button>{error&&<p role="alert">{error}</p>}
    </form>
  </div>
}
