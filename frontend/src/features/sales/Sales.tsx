import {useEffect,useState} from 'react'
import {bdt,type Page} from '../../shared/api'
import {Pager,useRead} from '../../shared/records'
import {Button} from '../../shared/ui/button'
import type {Sale,Quote} from './model'

export function Summary({quote}:{quote:Quote}){
  return <dl className="space-y-2">
    {Object.entries({'Subtotal':quote.subtotal,'Discount':quote.discount,'VAT':quote.vat,'Delivery':quote.deliveryFee,
      'Total':quote.total,'Paid':quote.paid,'Due':quote.due}).map(([name,amount])=>
      <div key={name} className={'flex items-center justify-between gap-2 '+(name==='Total'?'border-t border-line pt-3 text-xl font-bold':'text-sm')}>
        <dt>{name}</dt><dd>{bdt(amount)}</dd>
      </div>)}
  </dl>
}
function PrintInvoice({sale}:{sale:Sale}){
  const [url,ready]=useState('')
  const [failure,fail]=useState(false)
  const [attempt,again]=useState(0)
  useEffect(()=>{
    let active=true
    let resource=''
    let timer:number|undefined
    async function poll(){
      try{
        const reply=await fetch('/api/v1/invoices/'+sale.invoiceId+'/pdf',{cache:'no-store',headers:{'X-Request-Id':crypto.randomUUID()}})
        if(!active)return
        if(reply.status===401){window.dispatchEvent(new Event('session-ended'));return}
        if(reply.status===202){
          timer=window.setTimeout(poll,1000*Number(reply.headers.get('Retry-After')||2))
          return
        }
        if(!reply.ok||!reply.headers.get('Content-Type')?.includes('application/pdf'))throw Error()
        const blob=await reply.blob()
        if(active){resource=URL.createObjectURL(blob);ready(resource)}
      }catch{if(active)fail(true)}
    }
    void poll()
    return ()=>{active=false;window.clearTimeout(timer);if(resource)URL.revokeObjectURL(resource)}
  },[sale.invoiceId,attempt])
  if(failure)return <p role="alert">Invoice unavailable. <Button variant="outline" onClick={()=>{fail(false);again(n=>n+1)}}>Retry PDF</Button></p>
  if(!url)return <p role="status">Sale saved. Preparing invoice.</p>
  return <Button asChild variant="outline"><a href={url} target="_blank" rel="noopener">Print invoice</a></Button>
}
export function InvoicePreview({id}:{id:string}){
  const {data:sale,error}=useRead<Sale>('/sales/'+id)
  if(!sale)return <p role="status">{error||'Loading sale…'}</p>
  return <article className="panel mx-auto max-w-3xl space-y-5">
    <header className="flex flex-wrap justify-between gap-3">
      <div><p className="font-semibold text-success">Sale saved</p><h2>{sale.invoiceNumber}</h2></div>
      <Button asChild><a href="/pos">New sale</a></Button>
    </header>
    <p>{sale.snapshot.buyer} · {new Date(sale.snapshot.issuedAt).toLocaleString('en-GB',{timeZone:'Asia/Dhaka'})} · {sale.snapshot.cashier}</p>
    {sale.snapshot.quote.lines.map(line=><div key={line.variantId} className="flex flex-wrap justify-between border-b border-line py-2 text-sm">
      <strong>{line.sku} · {line.label}</strong><span>{line.quantity} × {bdt(line.unitPrice)}</span>
    </div>)}
    <Summary quote={sale.snapshot.quote}/>
    <p>Outstanding now · {bdt(sale.due)}</p>
    <PrintInvoice sale={sale}/>
  </article>
}
export function Sales(){
  const [page,go]=useState(0)
  const [q,change]=useState('')
  const params=new URLSearchParams(location.search)
  const month=params.get('month')
  if(month&&/^\d{4}-(0[1-9]|1[0-2])$/.test(month)){
    const end=new Date(month+'-01T00:00:00Z')
    end.setUTCMonth(end.getUTCMonth()+1,0)
    params.set('from',month+'-01');params.set('to',end.toISOString().slice(0,10))
  }
  const dates=params.has('from')&&params.has('to')?'from='+encodeURIComponent(params.get('from')!)+'&to='+encodeURIComponent(params.get('to')!)+'&':''
  const {data,error}=useRead<Page<Sale>>('/sales?'+dates+'page='+page+'&q='+encodeURIComponent(q))
  return <>
    <label>Invoice number<input type="search" value={q} onChange={e=>{change(e.target.value);go(0)}}/></label>
    {error&&<p role="alert">{error}</p>}
    {data?.totalElements===0&&<p>No posted sales in this period.</p>}
    {data?.items.map(sale=><a key={sale.id} className="panel grid gap-3 hover:border-primary md:grid-cols-4" href={'/sales/'+sale.id}>
      <strong>{sale.invoiceNumber}</strong><span>{sale.snapshot.buyer}</span><span>{bdt(sale.total)}</span><span>Due {bdt(sale.due)}</span>
    </a>)}
    {data&&<Pager page={data} go={go}/>}
  </>
}
