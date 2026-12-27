import {useState,type FormEvent} from 'react'
import {api,ApiFailure,bdt,type Page} from '../../shared/api'
import {message,Pager,useRead,MoneyField,QuantityField,decimal,text} from '../../shared/records'
import {Button} from '../../shared/ui/button'
import type {Partner} from '../partners/Directory'
import type {Variant} from '../catalog/model'

type Item={id:number;sku:string;variantId:number;unitCost:string;quantity:number;received:number;remaining:number;discountShare:string;freightShare:string}
type Order={id:number;version:number;supplier:string;supplierInvoiceNo:string;state:string;items:Item[];due:string;landedTotal:string}
type Receipt={warehouseId:number;items:{purchaseItemId:number;quantity:number}[]}
type Pending={order:number;key:string;body:Receipt}

function Draft({save}:{save:()=>void}){
  const suppliers=useRead<Page<Partner>>('/suppliers?size=100')
  const [q,find]=useState('')
  const variants=useRead<Page<Variant>>('/variants?size=100&q='+encodeURIComponent(q))
  const [lines,set]=useState<Variant[]>([])
  const [error,report]=useState('')
  const [pending,busy]=useState(false)
  async function create(event:FormEvent<HTMLFormElement>){
    event.preventDefault()
    const form=event.currentTarget
    const data=new FormData(form)
    busy(true)
    try{
      await api('/purchases','POST',{supplierId:Number(data.get('supplier')),supplierInvoiceNo:text(data,'reference'),
        promisedOn:text(data,'date')||undefined,discount:decimal(text(data,'discount')),freight:decimal(text(data,'freight')),
        items:lines.map(v=>({variantId:v.id,quantity:Number(data.get('qty'+v.id)),unitCost:text(data,'cost'+v.id)}))})
      form.reset();set([]);report('');save()
    }catch(e){report(message(e))}
    finally{busy(false)}
  }
  return <form className="mt-5 space-y-4" onSubmit={create}>
    <div className="grid gap-4 md:grid-cols-3">
      <label>Supplier<select name="supplier" required><option value="">Select supplier</option>
        {suppliers.data?.items.filter(p=>p.active).map(p=><option key={p.id} value={p.id}>{p.company}</option>)}</select></label>
      <label>Invoice reference<input required name="reference"/></label>
      <label>Promised date<input type="date" name="date"/></label>
      <MoneyField name="discount" label="Purchase discount" value="0.00"/>
      <MoneyField name="freight" label="Freight" value="0.00"/>
      <label>Find SKU<input value={q} onChange={e=>find(e.target.value)}/></label>
    </div>
    <div className="flex max-h-32 flex-wrap gap-2 overflow-auto">
      {variants.data?.items.filter(v=>!lines.some(row=>row.id===v.id)).map(v=>
        <Button key={v.id} variant="outline" type="button" onClick={()=>set([...lines,v])}>Add {v.sku}</Button>)}
    </div>
    {lines.map(v=><div key={v.id} className="grid items-end gap-3 md:grid-cols-4">
      <strong>{v.sku} · {v.label}</strong>
      <QuantityField label="Order quantity" name={'qty'+v.id} value={1}/>
      <label>Unit cost<input required name={'cost'+v.id} pattern="[0-9]+([.][0-9]{1,6})?" defaultValue={v.purchaseCost}/></label>
      <Button variant="ghost" type="button" onClick={()=>set(lines.filter(row=>row.id!==v.id))}>Remove</Button>
    </div>)}
    {(error||suppliers.error||variants.error)&&<p role="alert">{error||suppliers.error||variants.error}</p>}
    <Button disabled={!lines.length||pending}>Save draft</Button>
  </form>
}

export function Purchases(){
  const warehouse=useRead<Page<{warehouseId:number}>>('/inventory?size=1')
  const [version,reload]=useState(0)
  const [page,go]=useState(0)
  const {data,error}=useRead<Page<Order>>('/purchases?page='+page,version)
  const [pending,set]=useState<Pending>()
  const [saving,busy]=useState(false)
  const [alert,report]=useState('')
  const [notice,info]=useState('')
  const refresh=()=>{reload(v=>v+1);report('')}
  async function transition(order:Order,state:string){
    if(!confirm((state==='ORDERED'?'Approve ':'Cancel ')+order.supplierInvoiceNo+'?'))return
    busy(true)
    try{await api('/purchases/'+order.id,'PATCH',{version:order.version,state});refresh()}
    catch(e){report(message(e))}
    finally{busy(false)}
  }
  async function post(intent:Pending){
    set(intent);busy(true);report('')
    try{
      const result=await api<{receiptId:number}>('/purchases/'+intent.order+'/receipts','POST',intent.body,intent.key)
      set(undefined);info('Receipt '+result.receiptId+' saved.');refresh()
    }catch(e){
      if(e instanceof ApiFailure&&e.problem.status<500){set(undefined);report(message(e))}
      else report('Receipt status unknown. Retry the same request.')
    }finally{busy(false)}
  }
  function receive(event:FormEvent<HTMLFormElement>,order:Order){
    event.preventDefault()
    const fields=new FormData(event.currentTarget)
    const items=order.items.map(row=>({purchaseItemId:row.id,quantity:Number(fields.get('q'+row.id))})).filter(i=>i.quantity>0)
    if(items.length===0){report('Enter at least one quantity.');return}
    const warehouseId=warehouse.data?.items[0]?.warehouseId
    if(!warehouseId){report('Default warehouse unavailable. Reload the page.');return}
    if(confirm('Post this receipt and update stock?'))void post({key:crypto.randomUUID(),order:order.id,body:{warehouseId,items}})
  }
  return <>
    <details className="panel"><summary className="cursor-pointer font-semibold">New purchase order</summary>
      <Draft save={()=>{go(0);refresh();info('Draft saved.')}}/>
    </details>
    <p role="status">{notice}</p>
    {(alert||error)&&<p role="alert" className="text-danger">{alert||error}</p>}
    {pending&&!saving&&<Button onClick={()=>post(pending)}>Retry receipt</Button>}
    {data?.totalElements===0&&<p className="panel">No purchase orders.</p>}
    {data?.items.map(order=><article className="panel space-y-4" key={order.id+'-'+order.version}>
      <header className="flex flex-wrap items-center justify-between gap-3">
        <h2>{order.supplier} · {order.supplierInvoiceNo}</h2><strong>{order.state}</strong>
      </header>
      <p>Received {bdt(order.landedTotal)} · Outstanding {bdt(order.due)}</p>
      <form onSubmit={e=>receive(e,order)} className="space-y-4">
        {order.items.map(line=><div key={line.id} className="grid items-center gap-3 border-t border-line pt-3 text-sm md:grid-cols-5">
          <strong>{line.sku} · {line.unitCost}</strong>
          <span>Ordered {line.quantity}</span><span>Received {line.received}</span><span>Remaining {line.remaining}</span>
          {['ORDERED','PARTIAL'].includes(order.state)&&line.remaining>0&&<label>Receive now<input type="number"
            name={'q'+line.id} defaultValue={0} min={0} max={line.remaining} required/></label>}
        </div>)}
        <div className="flex flex-wrap gap-3">
          {order.state==='DRAFT'&&<Button type="button" disabled={saving} onClick={()=>transition(order,'ORDERED')}>Approve order</Button>}
          {['ORDERED','PARTIAL'].includes(order.state)&&<Button disabled={saving||!!pending}>Post receipt</Button>}
          {['ORDERED','DRAFT'].includes(order.state)&&<Button variant="outline" type="button" disabled={saving||!!pending} onClick={()=>transition(order,'CANCELLED')}>Cancel order</Button>}
        </div>
      </form>
    </article>)}
    {data&&<Pager page={data} go={go}/>}
  </>
}
