import assert from 'node:assert/strict'
import {readFileSync} from 'node:fs'
const doc = readFileSync('docs/foundation.md','utf8')
for (const id of ['ADMIN','MANAGER','CASHIER','DRIVER','rider-b','OSA-018','erDiagram','STOCK_MOVEMENTS','PAYMENT_ALLOCATIONS']) assert.ok(doc.includes(id),id)
for (const [,file] of doc.matchAll(/\]\(\.\.\/([^)]+)\)/g)) readFileSync(file)
const net = 4*23000 - 2000 - 4000
const total = net + net*5/100 + 8000
assert.deepEqual([total,total-60000,net-4*16000],[98300,38300,22000])
for (const cents of [total,total-60000,net-4*16000]) assert.ok(doc.includes((cents/100).toFixed(2)))
console.log('Scope references, four roles, second driver, ERD and fixture cents verified',total,total-60000,net-4*16000)
