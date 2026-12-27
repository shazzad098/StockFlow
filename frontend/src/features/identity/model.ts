export const roles=['ADMIN','MANAGER','CASHIER','DRIVER'] as const
export type Role=typeof roles[number]
export type Staff={id:number;login:string;name:string;email?:string;roles:Role[];enabled:boolean;version:number;capabilities:string[]}

export function landing(user:Staff){
  if(user.capabilities.includes('dashboard')) return '/dashboard'
  if(user.capabilities.includes('pos')) return '/pos'
  return '/my-deliveries'
}
