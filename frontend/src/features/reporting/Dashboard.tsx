import {useState} from 'react'
import {ArrowUpRight,Boxes,ChartNoAxesCombined,ClipboardList,PackageOpen,ReceiptText,Truck,UsersRound,Wallet,Warehouse} from 'lucide-react'
import {bdt} from '../../shared/api'
import {useRead} from '../../shared/records'
import {Button} from '../../shared/ui/button'

type Overview={from:string;to:string;refreshedAt:string;netSales:string;purchases:string;monthlySales:string;
  receivables:string;payables:string;lowStock:number;zeroStock:number;pendingDeliveries:number;
  products:number;customers:number;suppliers:number;invoices:number}
export function Dashboard(){
  const [range,filter]=useState('')
  const [version,reload]=useState(0)
  const {data:d,error}=useRead<Overview>('/dashboard'+range,version)
  if(error)return <div role="alert" className="panel">Sales unavailable. <Button onClick={()=>{filter('');reload(n=>n+1)}}>Retry</Button></div>
  if(!d)return <p role="status">Loading dashboard…</p>
  const dates='?from='+d.from+'&to='+d.to
  const main=[
    {label:'Net sales',value:bdt(d.netSales),href:'/sales'+dates,Icon:ChartNoAxesCombined},
    {label:'Low stock',value:d.lowStock,href:'/inventory?status=LOW',Icon:Boxes},
    {label:'Receivables',value:bdt(d.receivables),href:'/payments',Icon:Wallet},
    {label:'Pending dispatches',value:d.pendingDeliveries,href:'/dispatch?state=PENDING',Icon:Truck},
  ]
  const items=[
    {name:'Products',value:d.products,href:'/products',Icon:PackageOpen},
    {name:'Customers',value:d.customers,href:'/customers',Icon:UsersRound},
    {name:'Suppliers',value:d.suppliers,href:'/suppliers',Icon:Warehouse},
    {name:'Out of stock',value:d.zeroStock,href:'/inventory?status=ZERO',Icon:Boxes},
  ]
  return <>
    <form className="flex flex-wrap items-end gap-3" onSubmit={event=>{
      event.preventDefault()
      const values=new FormData(event.currentTarget)
      filter('?from='+values.get('from')+'&to='+values.get('to'));reload(n=>n+1)
    }}>
      <label>From<input name="from" type="date" required defaultValue={d.from}/></label>
      <label>To<input name="to" type="date" required defaultValue={d.to}/></label>
      <Button>Refresh</Button>
      <p className="ml-auto py-3 text-sm text-muted">Dhaka · Updated {new Date(d.refreshedAt).toLocaleTimeString('en-GB',{timeZone:'Asia/Dhaka'})}</p>
    </form>
    <div className="grid gap-4 md:grid-cols-2 xl:grid-cols-4">
      {main.map(({label,value,Icon,href},i)=><a key={href} href={href}
        className={'panel flex min-h-40 flex-col justify-between gap-5 transition-shadow hover:shadow-md '+(!i?'bg-ink text-white':'')}>
        <div className="flex items-center justify-between"><Icon size={24} className={i?'text-primary':'text-teal-200'}/><ArrowUpRight size={18}/></div>
        <div><p className="text-sm font-medium">{label}</p><strong className="mt-1 block text-2xl tracking-tight break-all">{value}</strong></div>
      </a>)}
    </div>
    <div className="grid gap-6 lg:grid-cols-2">
      <section className="panel"><h2 className="mb-4">Sales and purchasing</h2>
        {!d.invoices&&<p className="mb-3 rounded-lg bg-canvas p-3 text-sm">No posted sales in this period.</p>}
        {[
          ['Posted invoices',String(d.invoices),'/sales'+dates],
          ['Monthly net sales',bdt(d.monthlySales),'/sales?month='+d.to.slice(0,7)],
          ['Purchases received',bdt(d.purchases),'/purchases'+dates],
          ['Payables',bdt(d.payables),'/payments?direction=OUT'],
        ].map(([label,value,href])=><a key={label} className="flex flex-wrap items-center justify-between gap-2 border-t border-line py-4 text-sm hover:text-primary" href={href}>
          {label}<strong>{value}</strong></a>)}
      </section>
      <section className="panel"><h2 className="mb-4">Current records</h2>
        <div className="grid gap-3 sm:grid-cols-2">
          {items.map(({name,value,href,Icon})=><a key={href} href={href} className="rounded-lg bg-canvas p-4 hover:text-primary">
            <Icon size={20} className="mb-3 text-primary"/><strong className="text-xl">{value}</strong><p className="text-sm">{name}</p>
          </a>)}
        </div>
      </section>
    </div>
    <div className="flex flex-wrap gap-3"><Button asChild><a href="/pos"><ReceiptText size={18}/>New sale</a></Button>
      <Button variant="outline" asChild><a href="/purchases"><ClipboardList size={18}/>Purchase orders</a></Button>
    </div>
  </>
}
