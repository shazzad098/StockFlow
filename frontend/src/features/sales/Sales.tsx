import {useState} from 'react'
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
    {sale.pdfStatus==='PENDING'?<p role="status">Sale saved. Preparing invoice.</p>:
      <Button asChild variant="outline"><a href={'/api/v1/invoices/'+sale.invoiceId+'/pdf'}>Print invoice</a></Button>}
  </article>
}
export function Sales(){
  const [page,go]=useState(0)
  const [q,change]=useState('')
  const {data,error}=useRead<Page<Sale>>('/sales?page='+page+'&q='+encodeURIComponent(q))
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
