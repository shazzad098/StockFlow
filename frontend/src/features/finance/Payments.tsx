import {useState,type FormEvent} from 'react'
import {api,ApiFailure,bdt,type Page} from '../../shared/api'
import {decimal,message,MoneyField,Pager,text,useRead} from '../../shared/records'
import {Button} from '../../shared/ui/button'
import type {Sale} from '../sales/model'

type Bill={id:number;due:string;total:string;label:string;partner:string}
type Purchase={id:number;due:string;landedTotal:string;supplierInvoiceNo:string;supplier:string}
type Intent={key:string;body:unknown}
export function Payments({manage}:{manage:boolean}){
  const [outgoing,out]=useState(manage&&new URLSearchParams(location.search).get('direction')==='OUT')
  const [page,go]=useState(0)
  const [revision,reload]=useState(0)
  const [error,report]=useState('')
  const [paid,receipt]=useState<number>()
  const [busy,working]=useState(false)
  const [pending,hold]=useState<Intent>()
  const [method,choose]=useState('CASH')
  const [target,select]=useState<Bill>()
  const {data,error:failure}=useRead<Page<Sale|Purchase>>((outgoing?'/purchases':'/sales')+'?page='+page,revision)
  const bills:Bill[]=data?.items.map(row=>'invoiceNumber' in row?
    {id:row.id,partner:row.snapshot.buyer,label:row.invoiceNumber,total:row.total,due:row.due}:
    {id:row.id,partner:row.supplier,label:row.supplierInvoiceNo,total:row.landedTotal,due:row.due})??[]
  async function post(request:Intent){
    hold(request);working(true);report('')
    try{
      const result=await api<{id:number}>('/payments','POST',request.body,request.key)
      receipt(result.id);select(undefined);hold(undefined);reload(n=>n+1)
    }catch(e){
      report(message(e))
      if(e instanceof ApiFailure&&e.problem.status<500)hold(undefined)
    }finally{working(false)}
  }
  function submit(event:FormEvent<HTMLFormElement>){
    event.preventDefault()
    if(!target||pending)return
    const fields=new FormData(event.currentTarget)
    const amount=decimal(text(fields,'amount'))
    if(!confirm('Record '+bdt(amount)+' against '+target.label+'?'))return
    void post({key:crypto.randomUUID(),body:{direction:outgoing?'OUT':'IN',method,amount,
      providerRef:method==='CASH'?undefined:text(fields,'reference'),
      allocations:[{[outgoing?'purchaseId':'saleId']:target.id,amount}]}})
  }
  return <>
    {manage&&<label className="block max-w-sm">Payment direction<select disabled={!!pending} value={outgoing?'OUT':'IN'} onChange={e=>{
      out(e.target.value==='OUT');go(0);select(undefined);receipt(undefined);report('')
    }}><option value="IN">Customer collection</option><option value="OUT">Supplier payment</option></select></label>}
    {paid&&<p role="status" className="bg-success-bg p-4 text-success">Payment #{paid} recorded.</p>}
    {(error||failure)&&<p role="alert" className="text-danger">{error||failure}</p>}
    {pending&&!busy&&<Button onClick={()=>post(pending)}>Retry unchanged payment</Button>}
    {target&&<form className="panel space-y-4" onSubmit={submit}>
      <h2>{target.label} · Due {bdt(target.due)}</h2>
      <fieldset disabled={!!pending} className="grid gap-3 md:grid-cols-3">
        <MoneyField name="amount" label="Amount" value={target.due}/>
        <label>Method<select value={method} onChange={e=>choose(e.target.value)}>{['CASH','BANK','BKASH','NAGAD'].map(m=><option key={m}>{m}</option>)}</select></label>
        {method!=='CASH'&&<label>Verified reference<input name="reference" required/></label>}
      </fieldset>
      <Button disabled={!!pending}>Record payment</Button> <Button type="button" variant="outline" disabled={!!pending} onClick={()=>select(undefined)}>Cancel</Button>
    </form>}
    {data&&!bills.length&&<p>No documents.</p>}
    {bills.map(row=><div className="panel flex flex-wrap items-center justify-between gap-4" key={row.id}>
      <div><strong>{row.label}</strong><p>{row.partner}</p></div>
      <p>Total {bdt(row.total)} · Due {bdt(row.due)}</p>
      {row.due!=='0.00'&&<Button disabled={!!target} onClick={()=>{select(row);receipt(undefined);window.scrollTo(0,0)}}>{outgoing?'Pay supplier':'Collect'}</Button>}
    </div>)}
    {data&&<Pager page={data} go={go}/>}
  </>
}
