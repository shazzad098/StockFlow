import {useEffect,useRef,useState} from 'react'
import L from 'leaflet'
import 'leaflet/dist/leaflet.css'
import {Button} from './ui/button'

export type Pin={latitude:number;longitude:number}
export function tiles(map:L.Map,onError:()=>void){
  const source=import.meta.env.VITE_TILE_URL||'https://tile.openstreetmap.org/{z}/{x}/{y}.png'
  return L.tileLayer(source,{maxZoom:19,attribution:'&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'})
    .on('tileerror',onError).addTo(map)
}
export function MapPicker({initial,onSave}:{initial?:Pin;onSave?:(pin:Pin|null)=>Promise<void>}){
  const [lat,latitude]=useState(String(initial?.latitude??''))
  const [lng,longitude]=useState(String(initial?.longitude??''))
  const [visible,open]=useState(false)
  const [failed,outage]=useState(false)
  const [notice,say]=useState('')
  const [pending,busy]=useState(false)
  const ref=useRef<HTMLDivElement>(null)
  const map=useRef<L.Map|null>(null)
  const marker=useRef<L.CircleMarker|null>(null)
  const valid=lat.trim()!==''&&lng.trim()!==''&&Math.abs(Number(lat))<=90&&Math.abs(Number(lng))<=180
  useEffect(()=>{
    if(!visible||!ref.current)return
    const view=L.map(ref.current).setView([23.81,90.41],11)
    map.current=view
    tiles(view,()=>outage(true))
    view.on('click',({latlng})=>{latitude(latlng.lat.toFixed(6));longitude(latlng.lng.toFixed(6));say('Pin moved.')})
    return ()=>{view.remove();map.current=null;marker.current=null}
  },[visible])
  useEffect(()=>{
    const view=map.current
    marker.current?.remove()
    if(view&&valid){
      const pin=L.latLng(Number(lat),Number(lng))
      marker.current=L.circleMarker(pin,{color:'#112c46',radius:9,fillColor:'#00b9a6',fillOpacity:1}).addTo(view)
      view.panTo(pin)
    }
  },[lat,lng,valid,visible])
  function locate(){
    const denied=()=>say('Location unavailable. Enter coordinates or keep the text address.')
    if(!navigator.geolocation){denied();return}
    navigator.geolocation.getCurrentPosition(({coords})=>{
      latitude(coords.latitude.toFixed(6));longitude(coords.longitude.toFixed(6))
      say('Device location within '+Math.ceil(coords.accuracy)+' m.')
    },denied,{timeout:10000})
  }
  async function save(){
    if(!onSave)return
    busy(true)
    try{await onSave(valid?{latitude:Number(lat),longitude:Number(lng)}:null);say('Location saved.')}
    catch{say('Unable to save pin. Refresh the address before retrying.')}
    finally{busy(false)}
  }
  return <section className="space-y-3 md:col-span-full">
    <div className="grid gap-3 sm:grid-cols-2">
      <label>Latitude<input type="number" step="any" min="-90" max="90" value={lat} onChange={e=>latitude(e.target.value)}/></label>
      <label>Longitude<input type="number" step="any" min="-180" max="180" value={lng} onChange={e=>longitude(e.target.value)}/></label>
    </div>
    <div className="flex flex-wrap gap-2">
      <Button type="button" variant="outline" onClick={locate}>Use device location</Button>
      <Button type="button" variant="outline" onClick={()=>open(!visible)}>{visible?'Hide map':'Show map'}</Button>
      <Button type="button" variant="ghost" onClick={()=>{latitude('');longitude('');say('Pin cleared.')}}>Clear pin</Button>
    </div>
    {visible&&<div ref={ref} className="isolate h-64 rounded-lg border border-line" aria-label="Select location on map"/>}
    {failed&&<p className="text-sm text-caution">Map tiles unavailable. Use the address and coordinate fields.</p>}
    <p className="text-sm text-muted" role="status">{notice||'Optional. The map loads tiles from OpenStreetMap when opened.'}</p>
    {onSave&&<Button type="button" disabled={pending||(!valid&&!!(lat||lng))} onClick={save}>Save pin</Button>}
  </section>
}
