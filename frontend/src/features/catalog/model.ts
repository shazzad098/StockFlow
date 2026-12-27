import {decimal,text} from '../../shared/records'

export type Named={id:number;name:string;active:boolean;version:number}
export type Variant={id:number;productId:number;sku:string;label:string;productName:string;available:number;
  barcode?:string;unit:string;purchaseCost?:string;retailPrice:string;wholesalePrice:string;
  minimumStock:number;safetyStock:number;active:boolean;version:number}
export type Product=Named&{categoryId:number;brandId?:number;description?:string;imageUrl?:string;variants:Variant[]}

export function prices(data:FormData,prefix=''){
  return {purchaseCost:text(data,prefix+'purchaseCost'),retailPrice:decimal(text(data,prefix+'retailPrice')),
    wholesalePrice:decimal(text(data,prefix+'wholesalePrice')),minimumStock:Number(data.get(prefix+'minimumStock'))}
}
export function variant(data:FormData,prefix:string){
  return {...prices(data,prefix),sku:text(data,prefix+'sku'),label:text(data,prefix+'label'),
    barcode:text(data,prefix+'barcode'),unit:text(data,prefix+'unit')}
}
