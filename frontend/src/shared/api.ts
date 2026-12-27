export type Page<T> = {items:T[];page:number;size:number;totalElements:number;totalPages:number}
export type Problem = {status:number;code:string;message:string;requestId:string;details:Record<string,unknown>}
export class ApiFailure extends Error {
  readonly problem: Problem
  constructor(problem:Problem){
    super(problem.message)
    this.problem=problem
  }
}
let csrf:Promise<{headerName:string;token:string}>|undefined
export function forgetToken(){csrf=undefined}

export async function api<T>(path:string,method='GET',body?:unknown,key?:string,retry=true):Promise<T>{
  const headers:Record<string,string>={'X-Request-Id':crypto.randomUUID()}
  if(method!=='GET'){
    csrf??=api<{headerName:string;token:string}>('/csrf').catch(error=>{forgetToken(); throw error})
    const token=await csrf
    headers[token.headerName]=token.token
  }
  if(key) headers['Idempotency-Key']=key
  if(body!==undefined && !(body instanceof FormData)) headers['Content-Type']='application/json'
  const result=await fetch('/api/v1'+path,{
    method,headers,body:body instanceof FormData?body:JSON.stringify(body),credentials:'same-origin',cache:'no-store',
  })
  if(!result.ok){
    const problem:Problem=await result.json().catch(()=>({
      code:'UNAVAILABLE',message:'Request failed.',requestId:headers['X-Request-Id'],details:{},
    }))
    if(result.status===401){
      forgetToken()
      window.dispatchEvent(new Event('session-ended'))
    }
    if(retry && method!=='GET' && result.status===403 && problem.code==='CSRF_INVALID'){
      forgetToken()
      return api<T>(path,method,body,key,false)
    }
    throw new ApiFailure({...problem,status:result.status})
  }
  if(path.startsWith('/sessions') && method!=='GET') forgetToken()
  return result.status===204 ? undefined as T : result.json()
}

export function bdt(value:string){
  if(!/^-?\d+\.\d{2}$/.test(value)) throw Error('Expected BDT with two decimals')
  const [units,cents]=value.split('.')
  return 'BDT '+units!.replace(/\B(?=(\d{3})+(?!\d))/g,',')+'.'+cents
}

