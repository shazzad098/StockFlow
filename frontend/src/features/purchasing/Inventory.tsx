import {useState} from 'react'
import {type Page} from '../../shared/api'
import {Pager,useRead} from '../../shared/records'
import {Button} from '../../shared/ui/button'

export type Stock={id:number;warehouseId:number;sku:string;name:string;onHand:number;minimumStock:number;status:string;averageCost?:string}
type Movement={id:number;occurredAt:string;actor:string;reason:string;delta:number;balanceAfter:number;sourceType:string;sourceLineId:number}
function LedgerDrawer({id}:{id:number}){
  const [page,go]=useState(0)
  const {data,error}=useRead<Page<Movement>>('/inventory/'+id+'/movements?page='+page)
  return <div className="mt-4 space-y-3 rounded-lg bg-canvas p-4">
    {error&&<p role="alert">{error}</p>}
    {data?.totalElements===0&&<p>No stock movements yet.</p>}
    {data?.items.map(row=><div className="grid gap-2 border-b border-line py-2 text-sm md:grid-cols-3" key={row.id}>
      <span>{new Date(row.occurredAt).toLocaleString('en-GB',{timeZone:'Asia/Dhaka'})} · {row.actor}</span>
      <span>{row.reason} · {row.sourceType} #{row.sourceLineId}</span>
      <strong>{row.delta>0?'+':''}{row.delta} · Balance {row.balanceAfter}</strong>
    </div>)}
    {data&&<Pager page={data} go={go}/>}
  </div>
}
export function Inventory(){
  const [page,go]=useState(0)
  const [status,select]=useState(new URLSearchParams(location.search).get('status')||'')
  const [open,toggle]=useState<number>()
  const {data,error}=useRead<Page<Stock>>('/inventory?page='+page+(status?'&status='+status:''))
  return <>
    <label className="block max-w-sm">Stock status<select value={status} onChange={e=>{select(e.target.value);go(0)}}>
      <option value="">All stock</option><option>LOW</option><option>ZERO</option><option>OK</option>
    </select></label>
    {error&&<p role="alert">{error}</p>}
    {data?.totalElements===0&&<p>No matching balances.</p>}
    {data?.items.map(item=><article key={item.id} className="panel">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div><strong>{item.sku}</strong><p>{item.name}</p></div>
        <span>{item.onHand} on hand · Minimum {item.minimumStock} · {item.status}</span>
        {item.averageCost&&<><span>Avg. cost {item.averageCost}</span>
          <Button variant="outline" aria-expanded={open===item.id} onClick={()=>toggle(open===item.id?undefined:item.id)}>Movements</Button></>}
      </div>
      {open===item.id&&<LedgerDrawer id={item.id}/>}
    </article>)}
    {data&&<Pager page={data} go={go}/>}
  </>
}
