import {useState,type FormEvent} from 'react'
import {Box,Plus,Search} from 'lucide-react'
import {api,bdt,type Page} from '../../shared/api'
import {message,Pager,useRead,MoneyField,QuantityField,text} from '../../shared/records'
import {Button} from '../../shared/ui/button'
import {prices,variant,type Variant,type Product,type Named} from './model'

function VariantFields({prefix='',row}:{prefix?:string;row?:Variant}){
  return <fieldset className="grid gap-3 rounded-lg border border-line p-4 sm:grid-cols-2 lg:grid-cols-4">
    {!row&&<>
      <label>SKU<input required name={prefix+'sku'}/></label>
      <label>Variant label<input required name={prefix+'label'} placeholder="18 W"/></label>
      <label>Unit<input required name={prefix+'unit'} defaultValue="pc"/></label>
      <label>Barcode<input name={prefix+'barcode'}/></label>
    </>}
    <label>Purchase cost<input name={prefix+'purchaseCost'} inputMode="decimal" pattern="[0-9]+([.][0-9]{1,6})?" required defaultValue={row?.purchaseCost}/></label>
    <MoneyField name={prefix+'retailPrice'} label="Retail price" value={row?.retailPrice}/>
    <MoneyField name={prefix+'wholesalePrice'} label="Wholesale price" value={row?.wholesalePrice}/>
    <QuantityField label="Minimum stock" name={prefix+'minimumStock'} min={0} value={row?.minimumStock??0}/>
    {row&&<><label>Reason<input required name="reason"/></label>
      <label className="flex items-center gap-2"><input name="active" type="checkbox" defaultChecked={row.active}/>Active variant</label></>}
  </fieldset>
}

export function Products({manage}:{manage:boolean}){
  const [revision,reload]=useState(0)
  const [adding,show]=useState(false)
  const [count,setCount]=useState(1)
  const [query,search]=useState('')
  const [category,choose]=useState('')
  const [brand,select]=useState('')
  const [page,go]=useState(0)
  const [archived,archive]=useState(false)
  const [alert,report]=useState('')
  const [pending,busy]=useState(false)
  const categories=useRead<Page<Named>>('/categories?size=100',revision)
  const brands=useRead<Page<Named>>('/brands?size=100',revision)
  const params=new URLSearchParams({q:query,active:String(!archived),page:String(page)})
  if(category)params.set('categoryId',category)
  if(brand)params.set('brandId',brand)
  const {data,error}=useRead<Page<Product>>('/products?'+params,revision)
  const options=(rows?:Page<Named>)=>rows?.items.filter(row=>row.active).map(row=><option key={row.id} value={row.id}>{row.name}</option>)
  async function save(operation:()=>Promise<unknown>){
    if(pending)return
    busy(true);report('')
    try{await operation();reload(n=>n+1)}
    catch(e){report(message(e))}
    finally{busy(false)}
  }
  function submit(event:FormEvent<HTMLFormElement>,action:(fields:FormData)=>Promise<unknown>){
    event.preventDefault()
    const form=event.currentTarget
    void save(async()=>{await action(new FormData(form));form.reset()})
  }
  const failure=alert||error||categories.error||brands.error
  return <>
    <section className="panel flex flex-wrap items-end gap-4">
      <label className="min-w-0 grow">Find a product
        <span className="relative mt-2 block"><Search size={18} className="absolute top-3 left-3 text-muted"/>
          <input type="search" placeholder="Product, SKU or barcode" className="pl-10" value={query} onChange={e=>{search(e.target.value);go(0)}}/>
        </span>
      </label>
      <label>Category<select value={category} onChange={e=>{choose(e.target.value);go(0)}}><option value="">All categories</option>{options(categories.data)}</select></label>
      <label>Brand<select value={brand} onChange={e=>{select(e.target.value);go(0)}}><option value="">All brands</option>{options(brands.data)}</select></label>
      {manage&&<><label className="flex min-h-11 items-center gap-2"><input type="checkbox" checked={archived} onChange={e=>{archive(e.target.checked);go(0)}}/>Archived</label>
        <Button onClick={()=>show(!adding)}><Plus size={18}/>{adding?'Close editor':'New product'}</Button></>}
    </section>
    {failure&&<div role="alert" className="sticky top-2 z-10 rounded-lg bg-danger-bg p-4 text-danger">{failure}</div>}
    {adding&&manage&&<section className="panel space-y-5">
      <h2>New product</h2>
      <div className="grid gap-4 md:grid-cols-2">
        {(['categories','brands'] as const).map((kind,i)=><form className="flex items-end gap-2" key={kind}
          onSubmit={event=>submit(event,fields=>api('/'+kind,'POST',{name:fields.get('name')}))}>
          <label className="grow">{i?'New brand':'New category'}<input name="name" required/></label>
          <Button disabled={pending} variant="outline">{i?'Add brand':'Add category'}</Button>
        </form>)}
      </div>
      <form className="space-y-5" onSubmit={event=>submit(event,async fields=>{
        await api('/products','POST',{name:text(fields,'name'),description:text(fields,'description'),
          categoryId:Number(fields.get('categoryId')),brandId:Number(fields.get('brandId'))||null,
          variants:Array.from({length:count},(_,i)=>variant(fields,i+'-'))})
        show(false);setCount(1);search('');archive(false);go(0)
      })}>
        <div className="grid gap-4 md:grid-cols-3">
          <label>Product name<input name="name" required/></label>
          <label>Product category<select name="categoryId" required><option value="">Select category</option>{options(categories.data)}</select></label>
          <label>Product brand<select name="brandId"><option value="">No brand</option>{options(brands.data)}</select></label>
        </div>
        <label>Description<input name="description"/></label>
        {Array.from({length:count},(_,i)=><VariantFields key={i} prefix={i+'-'}/>)}
        <div className="flex flex-wrap gap-3">
          <Button type="button" variant="outline" onClick={()=>setCount(n=>n+1)}>Add variant</Button>
          {count>1&&<Button type="button" variant="ghost" onClick={()=>setCount(n=>n-1)}>Remove last</Button>}
          <Button disabled={pending}>Save product</Button>
        </div>
      </form>
    </section>}
    {!data&&!failure&&<p role="status">Loading products…</p>}
    {data?.totalElements===0&&<div className="panel py-12 text-center"><Box className="mx-auto mb-3 text-primary"/><h2>No matching products</h2></div>}
    {data?.items.map(item=><article key={item.id+'-'+item.version} className="panel space-y-3">
      <header className="flex flex-wrap items-center gap-3">
        {item.imageUrl?<img className="size-14 rounded-lg object-cover" src={item.imageUrl} alt=""/>:<Box className="text-primary"/>}
        <div className="min-w-0 grow break-words"><h2>{item.name}</h2><p className="text-sm text-muted">{item.description}</p></div>
        {manage&&<Button variant="outline" disabled={pending} onClick={()=>{
          if(confirm((item.active?'Archive ':'Restore ')+item.name+'?'))void save(()=>api('/products/'+item.id,'PATCH',{version:item.version,active:!item.active}))
        }}>{item.active?'Archive':'Restore'}</Button>}
      </header>
      {manage&&<details><summary className="cursor-pointer py-2 font-semibold text-primary">Edit product</summary>
        <form className="grid gap-3 md:grid-cols-2" onSubmit={event=>submit(event,async fields=>{
          const file=fields.get('image') as File
          await api('/products/'+item.id,'PATCH',{version:item.version,name:fields.get('name'),description:fields.get('description'),
            categoryId:Number(fields.get('categoryId')),brandId:Number(fields.get('brandId'))||null})
          if(file.size){const body=new FormData();body.append('image',file);await api('/products/'+item.id+'/image','POST',body)}
        })}>
          <label>Product name<input name="name" required defaultValue={item.name}/></label>
          <label>Description<input name="description" defaultValue={item.description??''}/></label>
          <label>Category<select name="categoryId" defaultValue={item.categoryId}>{options(categories.data)}</select></label>
          <label>Brand<select name="brandId" defaultValue={item.brandId??''}><option value="">No brand</option>{options(brands.data)}</select></label>
          <label>Product image<input type="file" name="image" accept="image/png,image/jpeg"/></label>
          <Button className="self-end" disabled={pending}>Save details</Button>
        </form>
      </details>}
      {item.variants.map(row=><section key={row.id+'-'+row.version} className="border-t border-line py-3">
        <div className="grid gap-2 text-sm sm:grid-cols-2 lg:grid-cols-5">
          <strong>{row.sku} · {row.label}{!row.active&&' (archived)'}</strong>
          <span>{row.available} {row.unit} available</span>
          <span>Retail {bdt(row.retailPrice)}</span><span>Wholesale {bdt(row.wholesalePrice)}</span>
          {manage&&<span>Cost {row.purchaseCost}</span>}
        </div>
        {manage&&<details><summary className="cursor-pointer py-3 text-sm font-semibold text-primary">Edit {row.sku}</summary>
          <form className="space-y-3" onSubmit={event=>submit(event,fields=>api('/variants/'+row.id,'PATCH',
            {...prices(fields),active:fields.has('active'),version:row.version,reason:fields.get('reason')}))}>
            <VariantFields row={row}/><Button disabled={pending}>Save prices</Button>
          </form>
        </details>}
      </section>)}
      {manage&&item.active&&<details><summary className="cursor-pointer font-semibold text-primary">New variant</summary>
        <form className="mt-3 space-y-3" onSubmit={event=>submit(event,fields=>api('/products/'+item.id+'/variants','POST',variant(fields,'')))}>
          <VariantFields/><Button disabled={pending}>Save variant</Button>
        </form>
      </details>}
    </article>)}
    {data&&<Pager page={data} go={go}/>}
  </>
}
