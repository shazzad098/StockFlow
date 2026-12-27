export type Item={variantId:number;quantity:number;lineDiscount:string}
export type Cart={customerId?:number;items:Item[];method:string;paid?:string;invoiceDiscount:string;providerRef?:string;tier:string;deliveryQuoteId?:number}
export type Quote={subtotal:string;discount:string;net:string;vat:string;deliveryFee:string;total:string;paid:string;due:string;
  lines:(Item&{sku:string;label:string;unitPrice:string;netAmount:string;available:number})[]}
export type Preview={previewId:string;quote:Quote}
export type Sale={id:number;invoiceId:number;invoiceNumber:string;total:string;paid:string;due:string;pdfStatus:string;
  snapshot:{buyer:string;cashier:string;issuedAt:string;quote:Quote}}
export type Intent={body:Cart&{previewId:string};key:string}
