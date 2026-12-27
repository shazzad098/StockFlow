import {useEffect,useRef,useState} from 'react'
import {ScanBarcode,ShoppingCart,Trash2} from 'lucide-react'
import {api,ApiFailure,bdt,type Page} from '../../shared/api'
import {decimal,message,useRead} from '../../shared/records'
import {Button} from '../../shared/ui/button'
import type {Partner} from '../partners/Directory'
import type {Variant} from '../catalog/model'
import {Summary} from './Sales'
import type {Cart,Preview,Intent} from './model'

type Row={sku:string;name:string;variantId:number;quantity:number;lineDiscount:string;available:number;price:string;wholesale:string}
export function Pos({manage,actorId}:{manage:boolean;actorId:number}){
  const storage='checkout-'+actorId
  const [pending,setPending]=useState<Intent|undefined>(()=>JSON.parse(sessionStorage.getItem(storage)??'null')??undefined)
  const [query,search]=useState('')
  const [matches,results]=useState<Variant[]>([])
  const [cart,setCart]=useState<Row[]>([])
  const [undo,removed]=useState<Row>()
  const [customer,choose]=useState('')
  const [address,destination]=useState('')
  const [fee,charge]=useState('0.00')
  const [discount,setDiscount]=useState('0.00')
  const [tier,setTier]=useState('RETAIL')
  const [method,select]=useState('CASH')
  const [reference,setRef]=useState('')
  const [paid,pay]=useState('')
  const [preview,review]=useState<{data:Preview;body:Cart}>()
  const [error,report]=useState('')
  const [shortage,short]=useState<number>()
  const [working,busy]=useState(false)
  const [mobile,payment]=useState(false)
  const searchBox=useRef<HTMLInputElement>(null)
  const dialog=useRef<HTMLDialogElement>(null)
  const customers=useRead<Page<Partner>>('/customers?size=100')
  const waiting=working||!!pending
  useEffect(()=>{searchBox.current?.focus()},[])
  useEffect(()=>{if(preview)dialog.current?.showModal()},[preview])
  function add(row:Row){
    setCart(rows=>rows.some(v=>v.variantId===row.variantId)?
      rows.map(v=>v.variantId===row.variantId?{...v,quantity:v.quantity+row.quantity}:v):[...rows,row])
    search('');results([]);removed(undefined);report('');short(undefined);searchBox.current?.focus()
  }
  function scan(v:Variant){
    add({variantId:v.id,sku:v.sku,name:v.productName+' · '+v.label,available:v.available,quantity:1,
      lineDiscount:'0.00',price:v.retailPrice,wholesale:v.wholesalePrice})
  }
  async function lookup(){
    if(!query.trim())return
    report('')
    try{
      const value=encodeURIComponent(query.trim())
      const match=await api<Page<Variant>>('/variants?sku='+value)
      const page=match.items.length?match:await api<Page<Variant>>('/variants?q='+value)
      const exact=page.items.find(row=>[row.sku,row.barcode].includes(query.trim().toUpperCase()))
      if(exact)scan(exact)
      else{results(page.items);if(!page.items.length) report('No matching active variants.')}
    }catch(e){report(message(e))}
  }
  function edit(id:number,change:Partial<Row>){
    setCart(cart.map(row=>row.variantId===id?{...row,...change}:row))
    report('');short(undefined)
  }
  async function calculate(){
    if(!cart.length||waiting)return
    busy(true);report('')
    try{
      let deliveryQuoteId:number|undefined
      if(address){
        const input=manage?{addressId:Number(address),method:'MANUAL',manualFee:decimal(fee)}:
          {addressId:Number(address),method:'APPROVED'}
        const quote=await api<{quoteId:number}>('/deliveries/quote','POST',input)
        deliveryQuoteId=quote.quoteId
      }
      const body:Cart={deliveryQuoteId,items:cart.map(row=>({variantId:row.variantId,quantity:row.quantity,lineDiscount:decimal(row.lineDiscount)})),
        tier,customerId:Number(customer)||undefined,method,providerRef:method==='CASH'?undefined:reference,
        paid:paid?decimal(paid):undefined,invoiceDiscount:decimal(discount)}
      const data=await api<Preview>('/sales/preview','POST',body)
      review({data,body:{...body,paid:data.quote.paid}})
    }catch(e){report(e instanceof ApiFailure?message(e):'Check amounts and connection. Use at most two decimal places.')}
    finally{busy(false)}
  }
  async function confirm(intent:Intent){
    if(working)return
    sessionStorage.setItem(storage,JSON.stringify(intent))
    setPending(intent);busy(true);report('')
    dialog.current?.close();review(undefined)
    try{
      const result=await api<{id:number}>('/sales','POST',intent.body,intent.key)
      sessionStorage.removeItem(storage)
      location.replace('/sales/'+result.id)
    }catch(e){
      if(e instanceof ApiFailure&&e.problem.status<500&&e.problem.status!==401){
        sessionStorage.removeItem(storage);setPending(undefined);report(message(e))
        const details=e.problem.details
        if(e.problem.code==='INSUFFICIENT_STOCK'){
          const id=Number(details.variantId)
          short(id);setCart(rows=>rows.map(v=>v.variantId===id?{...v,available:Number(details.available)}:v))
          payment(false)
        }
      }else report('Checking whether this sale was saved. Retry the unchanged sale.')
    }finally{busy(false)}
  }
  return <>
    {error&&<p className="rounded-lg bg-danger-bg p-3 text-danger" role="alert">{error}</p>}
    {pending&&<section className="panel space-y-4">
      <p role="status">Checking whether this sale was saved</p>
      <Button disabled={working} onClick={()=>confirm(pending)}>Retry unchanged sale</Button>
    </section>}
    <div className="grid items-start gap-6 md:grid-cols-12">
      <fieldset disabled={waiting} className={'panel min-w-0 space-y-5 md:col-span-7 '+(mobile?'hidden md:block':'')}>
        <form className="flex items-end gap-2" onSubmit={e=>{e.preventDefault();void lookup()}}>
          <label className="min-w-0 grow">SKU or barcode<input ref={searchBox} type="search" value={query} placeholder="Scan or search by name"
            onChange={e=>{search(e.target.value);results([])}}/></label>
          <Button aria-label="Search"><ScanBarcode/></Button>
        </form>
        {matches.map(v=><Button type="button" variant="outline" className="h-auto w-full justify-between py-3 text-left text-sm" key={v.id} onClick={()=>scan(v)}>
          {v.sku} · {v.productName} {v.label} · {v.available} available</Button>)}
        <h2 className="flex items-center gap-3"><ShoppingCart size={20}/>Cart ({cart.length})</h2>
        {!cart.length&&<p className="text-muted">Scan an item and press Enter to add it.</p>}
        {cart.map(row=><div key={row.variantId} className={'border-t border-line py-3 '+(shortage===row.variantId?'bg-danger-bg':'')}>
          <div className="flex items-center justify-between">
            <div><strong>{row.sku} · {row.name}</strong>
              <p className="text-sm">{bdt(tier==='WHOLESALE'?row.wholesale:row.price)} each · {row.available} available</p></div>
            <Button variant="ghost" type="button" aria-label={'Remove '+row.sku} onClick={()=>{removed(row);setCart(cart.filter(v=>v!==row))}}><Trash2 size={18}/></Button>
          </div>
          <div className="mt-3 grid grid-cols-2 gap-3">
            <label>Quantity<input type="number" min="1" required value={row.quantity||''} onChange={e=>edit(row.variantId,{quantity:Number(e.target.value)})}/></label>
            {manage&&<label>Line discount<input inputMode="decimal" value={row.lineDiscount} onChange={e=>edit(row.variantId,{lineDiscount:e.target.value})}/></label>}
          </div>
        </div>)}
        {undo&&<Button variant="outline" onClick={()=>add(undo)}>Undo removal</Button>}
      </fieldset>
      <Button className={'sticky bottom-4 md:hidden '+(mobile?'hidden':'')} disabled={!cart.length||waiting} onClick={()=>payment(true)}>Payment · {cart.length} lines</Button>
      <fieldset disabled={waiting} className={'panel min-w-0 space-y-4 md:col-span-5 '+(!mobile?'hidden md:block':'')}>
        <Button variant="outline" className="md:hidden" onClick={()=>payment(false)}>Back to cart</Button>
        <h2>Payment</h2>
        <label>Buyer<select value={customer} onChange={e=>{choose(e.target.value);destination('');charge('0.00');setTier('RETAIL')}}>
          <option value="">Walk-in</option>{customers.data?.items.filter(c=>c.active).map(c=><option value={c.id} key={c.id}>{c.name}</option>)}
        </select></label>
        {customers.error&&<p role="alert">{customers.error}</p>}
        {customer&&<label>Delivery address<select value={address} onChange={e=>destination(e.target.value)}>
          <option value="">Counter pickup</option>
          {customers.data?.items.find(c=>c.id===Number(customer))?.addresses.map(a=>
            <option value={a.id} key={a.id}>{a.address}, {a.area} {a.latitude==null?'· Manual dispatch':''}</option>)}
        </select></label>}
        {address&&(manage?<label>Manual fee to approve<input inputMode="decimal" value={fee} onChange={e=>charge(e.target.value)}/></label>:
          <p className="text-sm">Review uses the latest manager-approved fee for this destination.</p>)}
        <label>Price tier<select value={tier} onChange={e=>setTier(e.target.value)}>
          <option>RETAIL</option>{(manage||customers.data?.items.find(c=>c.id===Number(customer))?.type==='WHOLESALE')&&<option>WHOLESALE</option>}
        </select></label>
        {manage&&<label>Invoice discount<input value={discount} onChange={e=>setDiscount(e.target.value)} inputMode="decimal"/></label>}
        <label>Method<select value={method} onChange={e=>select(e.target.value)}>{['CASH','BANK','BKASH','NAGAD'].map(m=><option key={m}>{m}</option>)}</select></label>
        {method!=='CASH'&&<label>Payment reference<input value={reference} onChange={e=>setRef(e.target.value)}/></label>}
        <label>Amount received<input inputMode="decimal" value={paid} placeholder="Full amount" onChange={e=>pay(e.target.value)}/></label>
        <Button className="w-full" disabled={!cart.length||cart.some(v=>v.quantity<1)||method!=='CASH'&&!reference.trim()} onClick={calculate}>{address&&manage?'Approve fee and review':'Review sale'}</Button>
      </fieldset>
    </div>
    <dialog ref={dialog} aria-labelledby="review" onClose={()=>review(undefined)}
      className="m-auto max-h-dvh w-full max-w-lg space-y-5 rounded-lg bg-white p-6 text-ink backdrop:bg-ink/50">
      <h2 id="review">Review sale</h2>
      {preview&&<>
        {preview.data.quote.lines.map(line=><p key={line.variantId}>{line.sku} · {line.quantity} × {bdt(line.unitPrice)} · {line.available} in stock</p>)}
        <Summary quote={preview.data.quote}/>
        <div className="flex gap-3">
          <Button variant="outline" onClick={()=>dialog.current?.close()}>Back</Button>
          <Button disabled={waiting} onClick={()=>confirm({body:{...preview.body,previewId:preview.data.previewId},key:crypto.randomUUID()})}>Confirm sale</Button>
        </div>
      </>}
    </dialog>
  </>
}

