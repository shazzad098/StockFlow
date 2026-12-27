import {useState,type FormEvent} from 'react'
import {Plus} from 'lucide-react'
import {api,bdt,type Page} from '../../shared/api'
import {message,Pager,useRead,MoneyField,QuantityField,decimal,text} from '../../shared/records'
import {Button} from '../../shared/ui/button'
import {MapPicker} from '../../shared/MapPicker'
import type {Variant} from '../catalog/model'

export type Address={id:number;label:string;address:string;area:string;city:string;landmark?:string;
  latitude?:number;longitude?:number;isDefault:boolean}
export type Partner={id:number;version:number;name?:string;company?:string;contact?:string;phone?:string;email?:string;
  type?:string;addresses:Address[];creditLimit?:string;leadDays?:number;variantIds?:number[];active:boolean}
type Mode={supplier:boolean;manage:boolean}
function Editor({item,supplier,manage,close,save}:Mode&{item?:Partner;close:()=>void;save:()=>void}){
  const [count,change]=useState(item?.addresses.length??0)
  const [error,report]=useState('')
  const [pending,busy]=useState(false)
  const [search,find]=useState('')
  const [selected,choose]=useState(item?.variantIds??[])
  const [page,go]=useState(0)
  const variants=useRead<Page<Variant>>('/variants?q='+encodeURIComponent(search)+'&page='+page)
  async function submit(event:FormEvent<HTMLFormElement>){
    event.preventDefault()
    busy(true);report('')
    const fields=new FormData(event.currentTarget)
    const addresses=Array.from({length:count},(_,i)=>({
      ...item?.addresses[i],label:text(fields,'label'+i),address:text(fields,'address'+i),
      area:text(fields,'area'+i),city:text(fields,'city'+i),landmark:text(fields,'landmark'+i),
      isDefault:fields.get('default')===String(i),
    }))
    const body=supplier?{company:text(fields,'company'),contact:text(fields,'contact'),leadDays:Number(fields.get('leadDays')),
      variantIds:selected}:{name:text(fields,'name'),type:text(fields,'type'),creditLimit:manage?decimal(text(fields,'creditLimit')):undefined}
    try{
      await api((supplier?'/suppliers':'/customers')+(item?'/'+item.id:''),item?'PATCH':'POST',
        {...body,addresses,phone:text(fields,'phone'),email:text(fields,'email'),version:item?.version})
      save()
    }catch(e){report(message(e))}
    finally{busy(false)}
  }
  return <form className="panel space-y-5" onSubmit={submit}>
    <h2>{item?'Edit':'New'} {supplier?'supplier':'customer'}</h2>
    <div className="grid gap-4 md:grid-cols-2 xl:grid-cols-3">
      {supplier?<><label>Company<input name="company" required defaultValue={item?.company}/></label>
        <label>Contact person<input name="contact" required defaultValue={item?.contact}/></label>
        <QuantityField label="Lead days" min={0} value={item?.leadDays??0} name="leadDays"/></>:
        <><label>Customer name<input required name="name" defaultValue={item?.name}/></label>
          <label>Type<select name="type" defaultValue={item?.type}>
            <option>RETAIL</option><option>WHOLESALE</option><option>CORPORATE</option>
          </select></label>
          {manage&&<MoneyField label="Credit limit" value={item?.creditLimit??'0.00'} name="creditLimit"/>}</>}
      <label>Phone<input name="phone" required={supplier} defaultValue={item?.phone}/></label>
      <label>Email<input name="email" type="email" defaultValue={item?.email}/></label>
    </div>
    {supplier&&<section className="space-y-3">
      <label>Find supplied SKUs<input type="search" value={search} onChange={e=>{find(e.target.value);go(0)}}/></label>
      <p>{selected.length} selected</p>
      {variants.error&&<p role="alert">{variants.error}</p>}
      <div className="grid max-h-56 gap-1 overflow-auto md:grid-cols-2">
        {variants.data?.items.map(v=><label key={v.id} className="flex min-h-11 items-center gap-3">
          <input type="checkbox" checked={selected.includes(v.id)} onChange={e=>choose(e.target.checked?[...selected,v.id]:selected.filter(id=>v.id!==id))}/>
          {v.sku} · {v.productName} · {v.label}
        </label>)}
      </div>
      {variants.data&&<Pager page={variants.data} go={go}/>}
    </section>}
    {Array.from({length:count},(_,i)=>{
      const row=item?.addresses[i]
      return <fieldset key={i} className="grid gap-3 rounded-lg border border-line p-4 md:grid-cols-3">
        <legend>Address {i+1}</legend>
        <label>Label<input name={'label'+i} defaultValue={row?.label??(i?'Other':'Main')}/></label>
        <label>Street address<input name={'address'+i} required defaultValue={row?.address}/></label>
        <label>Area<input name={'area'+i} required defaultValue={row?.area}/></label>
        <label>City<input name={'city'+i} required defaultValue={row?.city}/></label>
        <label>Landmark<input name={'landmark'+i} defaultValue={row?.landmark}/></label>
        <label className="flex items-center gap-2"><input type="radio" name="default" value={i} defaultChecked={row?.isDefault??i===0}/>Default address</label>
      </fieldset>
    })}
    <Button type="button" variant="outline" onClick={()=>change(n=>n+1)}>Add address</Button>
    {error&&<p role="alert" className="text-danger">{error}</p>}
    <div className="flex gap-3"><Button disabled={pending}>Save {supplier?'supplier':'customer'}</Button>
      <Button type="button" variant="ghost" onClick={close}>Cancel</Button></div>
  </form>
}

export function Directory({supplier,manage}:Mode){
  const [pin,move]=useState<number>()
  const [editing,edit]=useState<Partner|null>()
  const [query,search]=useState('')
  const [revision,refresh]=useState(0)
  const [page,go]=useState(0)
  const {data,error}=useRead<Page<Partner>>((supplier?'/suppliers':'/customers')+'?page='+page+'&q='+encodeURIComponent(query),revision)
  return <>
    <div className="flex flex-wrap items-end justify-between gap-3">
      <label className="w-full md:w-96">Search by name or phone<input type="search" value={query} onChange={e=>{search(e.target.value);go(0)}}/></label>
      <Button onClick={()=>edit(null)}><Plus size={18}/>New {supplier?'supplier':'customer'}</Button>
    </div>
    {editing!==undefined&&<Editor key={editing?.id??0} item={editing??undefined} manage={manage} supplier={supplier}
      save={()=>{edit(undefined);refresh(n=>n+1)}} close={()=>edit(undefined)}/>}
    {error?<div role="alert">{error}<Button onClick={()=>refresh(n=>n+1)}>Retry</Button></div>:
      !data?<p role="status">Loading…</p>:data.totalElements===0?<p className="panel">No matching records.</p>:null}
    <div className="grid gap-4 md:grid-cols-2">
      {data?.items.map(person=><article className="panel space-y-2 break-words" key={person.id}>
        <h2>{person.company??person.name}</h2>
        <p className="text-muted">{[person.contact,person.phone,person.email].filter(Boolean).join(' · ')}</p>
        {supplier?<p>{person.variantIds?.length} linked SKUs · {person.leadDays} lead days</p>:
          <p>{person.type} {person.creditLimit&&' · Credit limit '+bdt(person.creditLimit)}</p>}
        {person.addresses.map(a=><section key={a.id} className="space-y-2 border-t border-line py-2 text-sm">
          <p><strong>{a.label}</strong> · {a.address}, {a.area}, {a.city} {a.landmark}</p>
          <p>{a.latitude!=null&&a.longitude!=null?a.latitude+', '+a.longitude:'No pin · Manual dispatch'}</p>
          <Button variant="ghost" onClick={()=>move(pin===a.id?undefined:a.id)}>{pin===a.id?'Close location':'Edit location'}</Button>
          {pin===a.id&&<MapPicker initial={a.latitude!=null&&a.longitude!=null?{latitude:a.latitude,longitude:a.longitude}:undefined}
            onSave={async point=>{
              const location=point??{latitude:null,longitude:null}
              if(supplier)await api('/suppliers/'+person.id,'PATCH',{version:person.version,addresses:[{...a,...location}]})
              else await api('/customers/'+person.id+'/location','PUT',{addressId:a.id,version:person.version,...location})
              move(undefined);refresh(n=>n+1)
            }}/>}
        </section>)}
        <Button variant="outline" onClick={()=>{edit(person);window.scrollTo(0,0)}}>Edit</Button>
      </article>)}
    </div>
    {data&&<Pager page={data} go={go}/>}
  </>
}
