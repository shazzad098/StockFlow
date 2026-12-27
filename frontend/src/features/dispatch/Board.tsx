import {useEffect,useRef,useState} from 'react'
import L from 'leaflet'
import {api,type Page} from '../../shared/api'
import {message,Pager,text,useRead} from '../../shared/records'
import {tiles} from '../../shared/MapPicker'
import {Button} from '../../shared/ui/button'

type Stop={id:number;version:number;name:string;phone?:string;address:string;area:string;city:string;landmark?:string;
  latitude?:number;longitude?:number;state:string;driverId?:number}
type Driver={id:number;name:string}
const states=['PENDING','ASSIGNED','OUT_FOR_DELIVERY','DELIVERED','FAILED','RETURNED']
const label=(state:string)=>state.replaceAll('_',' ').toLowerCase()
const pinned=(r:Stop)=>r.latitude!=null&&r.longitude!=null

function StopMap({rows,layer,active,select}:{rows:Stop[];layer:string;active?:number;select:(id:number)=>void}){
  const host=useRef<HTMLDivElement>(null)
  const [failed,outage]=useState(false)
  const markers=useRef(new Map<number,L.Marker>())
  useEffect(()=>{
    const map=L.map(host.current!).setView([23.81,90.41],11)
    tiles(map,()=>outage(true))
    const pins=markers.current
    rows.forEach((row,i)=>{
      if(!pinned(row))return
      const icon=L.divIcon({className:'dispatch-dot '+layer,html:layer==='deliveries'?String(i+1):layer==='customers'?'●':'■',iconSize:[32,32]})
      const name=document.createElement('strong')
      name.textContent=row.name
      const marker=L.marker([row.latitude!,row.longitude!],{icon,title:row.name,alt:row.name}).addTo(map)
        .on('click',()=>{select(row.id);document.getElementById('row-'+row.id)?.scrollIntoView({block:'nearest'})})
        .bindPopup(name)
      pins.set(row.id,marker)
    })
    if(pins.size)map.fitBounds(L.latLngBounds([...pins.values()].map(m=>m.getLatLng())),{maxZoom:15,padding:[30,30]})
    return ()=>{pins.clear();map.remove()}
  },[rows,layer,select])
  useEffect(()=>{
    markers.current.forEach((pin,id)=>{
      pin.getElement()?.classList.toggle('chosen',id===active)
      if(id===active)pin.openPopup()
    })
  },[active,rows])
  return <div className="panel space-y-3 lg:sticky lg:top-4">
    <div ref={host} className="isolate h-72 rounded-lg lg:h-[55vh]" aria-label="Dispatch map"/>
    <p className="text-sm">1–20 Stops · ● Customers · ■ Suppliers</p>
    {failed&&<p role="status">Map tiles unavailable. Use the address list.</p>}
  </div>
}

function Management({layer,choose,filter}:{layer:string;choose:(layer:string)=>void;filter:(value:string)=>void}){
  const {data,error}=useRead<Driver[]>('/deliveries/drivers')
  return <div className="panel space-y-4">
    <div className="flex flex-wrap gap-2">{['deliveries','customers','suppliers'].map(name=>
      <Button key={name} className="capitalize" variant={name===layer?'default':'outline'} onClick={()=>choose(name)}>{name}</Button>)}</div>
    {layer==='deliveries'&&<form className="grid items-end gap-3 sm:grid-cols-2 xl:grid-cols-5" onSubmit={e=>{
      e.preventDefault()
      const params=new URLSearchParams()
      new FormData(e.currentTarget).forEach((v,k)=>{if(v)params.set(k,String(v))})
      filter(params.toString())
    }}>
      <label>Status<select name="state" defaultValue={new URLSearchParams(location.search).get('state')??''}>
        <option value="">All statuses</option>{states.map(s=><option value={s} key={s}>{label(s)}</option>)}</select></label>
      <label>Driver<select name="driverId"><option value="">All drivers</option>{data?.map(d=><option key={d.id} value={d.id}>{d.name}</option>)}</select></label>
      <label>Created on<input type="date" name="date"/></label><label>District / area<input name="district"/></label>
      <Button>Apply filters</Button>
    </form>}
    {error&&<p role="alert">{error}</p>}
  </div>
}
function Assignment({submit,busy}:{submit:(driverId:number)=>void;busy:boolean}){
  const {data}=useRead<Driver[]>('/deliveries/drivers')
  return <form className="flex flex-wrap items-end gap-3" onSubmit={e=>{
    e.preventDefault();submit(Number(text(new FormData(e.currentTarget),'driver')))
  }}>
    <label className="grow">Assign to<select name="driver" required><option value="">Select driver</option>
      {data?.map(d=><option key={d.id} value={d.id}>{d.name}</option>)}</select></label>
    <Button disabled={busy}>Confirm assignment</Button>
  </form>
}
export function Board({manage}:{manage:boolean}){
  const [layer,setLayer]=useState('deliveries')
  const [filters,filter]=useState(location.search.slice(1))
  const [page,go]=useState(0)
  const [revision,refresh]=useState(0)
  const [active,select]=useState<number>()
  const [visible,show]=useState(false)
  const [notice,say]=useState('')
  const [busy,wait]=useState(false)
  useEffect(()=>{
    if(manage)return
    const reload=()=>{select(undefined);refresh(n=>n+1)}
    window.addEventListener('focus',reload)
    return ()=>window.removeEventListener('focus',reload)
  },[manage])
  const path=layer==='deliveries'?'/deliveries':'/map/'+layer
  const {data,error}=useRead<Page<Stop>>(path+'?page='+page+'&'+filters,revision)
  async function change(row:Stop,state:string,driverId?:number,reason?:string){
    wait(true)
    try{
      await api('/deliveries/'+row.id+'/status','PATCH',{version:row.version,state,driverId,reason},crypto.randomUUID())
      say('Stop '+row.id+' · '+label(state))
    }catch(e){say(message(e))}
    finally{select(undefined);wait(false);refresh(n=>n+1)}
  }
  return <>
    {manage&&<Management layer={layer} choose={name=>{setLayer(name);go(0);filter('');select(undefined)}} filter={value=>{go(0);filter(value)}}/>}
    <div className="flex flex-wrap items-center gap-3">
      <Button variant="outline" onClick={()=>show(!visible)}>{visible?'Hide map':'Show map'}</Button>
      <Button variant="ghost" onClick={()=>refresh(n=>n+1)}>Refresh</Button>
      <span role="status">{notice||'Opening the map requests OpenStreetMap tiles.'}</span>
    </div>
    {error&&<p role="alert">{error}</p>}
    {data&&<div className={'grid items-start gap-4 '+(visible?'lg:grid-cols-2':'')}>
      {visible&&<StopMap rows={data.items} layer={layer} select={select} active={active}/>}
      <div className="min-w-0 space-y-3">
        {!data.items.length&&<p className="panel">No matching {layer}.</p>}
        {data.items.map((row,i)=><article id={'row-'+row.id} key={row.id} className={'panel space-y-3 break-words '+(active===row.id?'ring-2 ring-primary':'')}>
          <button className="w-full space-y-1 text-left" aria-expanded={row.id===active} onClick={()=>select(active===row.id?undefined:row.id)}>
            <span className="block font-semibold">{i+1}. {row.name}</span>
            <span className="block text-sm font-medium text-primary">{label(row.state)} {!pinned(row)&&'· Manual dispatch'}</span>
            <span className="block">{[row.address,row.area,row.city,row.landmark].filter(Boolean).join(', ')}</span>
          </button>
          {active===row.id&&<>
            <div className="flex flex-wrap gap-3">
              {row.phone&&<Button variant="outline" asChild><a href={'tel:'+row.phone}>Call {row.phone}</a></Button>}
              {pinned(row)&&<Button variant="outline" asChild><a target="_blank" rel="noreferrer" href={'https://www.google.com/maps/dir/?api=1&destination='+row.latitude+','+row.longitude}>Directions</a></Button>}
            </div>
            {manage&&row.state==='FAILED'&&<>
              <p>A failed delivery leaves inventory unchanged.</p>
              <Button disabled={busy} onClick={()=>change(row,'PENDING')}>Reschedule</Button>
            </>}
            {!manage&&row.state==='ASSIGNED'&&<Button disabled={busy} onClick={()=>change(row,'OUT_FOR_DELIVERY')}>Accept pickup</Button>}
            {!manage&&row.state==='OUT_FOR_DELIVERY'&&<form className="space-y-3" onSubmit={e=>{
              e.preventDefault()
              const state=(e.nativeEvent as SubmitEvent).submitter?.getAttribute('value')
              const note=text(new FormData(e.currentTarget),'note')
              if(state==='FAILED'&&!note){say('Enter a reason for failure.');return}
              if(state==='FAILED'||(state==='DELIVERED'&&confirm('Confirm delivery to '+row.name+'?')))change(row,state,undefined,note)
            }}>
              <label>Note or failure reason<textarea name="note" maxLength={500}/></label>
              <div className="flex flex-wrap gap-2">
                <Button value="DELIVERED" disabled={busy}>Mark delivered</Button>
                <Button variant="outline" value="FAILED" disabled={busy}>Report failure</Button>
              </div>
            </form>}
            {manage&&row.state==='PENDING'&&<Assignment busy={busy} submit={id=>change(row,'ASSIGNED',id)}/>}
          </>}
        </article>)}
        <Pager page={data} go={go}/>
      </div>
    </div>}
  </>
}


