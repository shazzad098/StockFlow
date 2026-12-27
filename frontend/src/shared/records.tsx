import {useEffect,useState} from 'react'
import {api,ApiFailure,type Page} from './api'
import {Button} from './ui/button'

export function useRead<T>(path:string,revision=0){
  const [result,set]=useState<{data?:T;error?:string}>({})
  useEffect(()=>{
    let active=true
    set({})
    api<T>(path).then(data=>{if(active)set({data})}).catch(error=>{if(active)set({error:message(error)})})
    return ()=>{active=false}
  },[path,revision])
  return result
}
export function message(error:unknown){
  if(error instanceof ApiFailure){
    const sku=error.problem.details?.sku
    return (sku?String(sku)+' · ':'')+error.message
  }
  return 'Request failed. Check your connection.'
}
export function Pager<T>({page,go}:{page:Page<T>;go:(n:number)=>void}){
  if(page.totalPages<2)return null
  return <div className="flex items-center justify-between gap-2">
    <Button type="button" variant="outline" disabled={page.page===0} onClick={()=>go(page.page-1)}>Previous</Button>
    <span>{page.page+1} / {page.totalPages}</span>
    <Button type="button" variant="outline" disabled={page.page+1>=page.totalPages} onClick={()=>go(page.page+1)}>Next</Button>
  </div>
}
export function text(data:FormData,key:string){return String(data.get(key)??'').trim()}
export function decimal(value:string){
  if(!/^\d+(\.\d{1,2})?$/.test(value))throw Error('Invalid amount')
  const [units,cents='']=value.split('.')
  return units+'.'+cents.padEnd(2,'0')
}
export function MoneyField({label,name,value}:{label:string;name:string;value?:string}){
  return <label>{label}<input name={name} inputMode="decimal" required pattern="[0-9]+([.][0-9]{1,2})?" defaultValue={value}/></label>
}
export function QuantityField({label,name,value,min=1}:{label:string;name:string;value?:number;min?:number}){
  return <label>{label}<input type="number" name={name} required min={min} step="1" defaultValue={value}/></label>
}
