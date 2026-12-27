import {afterEach,expect,it,vi} from 'vitest'
import {api,bdt,forgetToken} from './api'

afterEach(()=>{forgetToken();vi.unstubAllGlobals()})
it('keeps every digit of large and negative money values',()=>{
  expect(bdt('9007199254740993.07')).toBe('BDT 9,007,199,254,740,993.07')
  expect(bdt('-0.01')).toBe('BDT -0.01')
  expect(()=>bdt('0.009')).toThrow()
})
it('refreshes an invalid CSRF token once without changing the intent',async()=>{
  const token=(token:string)=>Response.json({token,headerName:'X-CSRF-TOKEN'})
  const fetch=vi.fn().mockResolvedValueOnce(token('first'))
    .mockResolvedValueOnce(Response.json({code:'CSRF_INVALID'},{status:403}))
    .mockResolvedValueOnce(token('next')).mockResolvedValueOnce(Response.json({id:2}))
  vi.stubGlobal('fetch',fetch)
  expect(await api('/probe','POST',{quantity:2},'intent')).toEqual({id:2})
  expect(fetch).toHaveBeenCalledTimes(4)
  expect(fetch.mock.calls[3]?.[1].headers).toMatchObject({'X-CSRF-TOKEN':'next','Idempotency-Key':'intent'})
  expect(fetch.mock.calls[1]?.[1].body).toBe(fetch.mock.calls[3]?.[1].body)
})
