import {defineConfig} from '@playwright/test'
const packaged=process.env.STOCKFLOW_PACKAGED==='1'
export default defineConfig({
  testDir:'./e2e',
  use:{baseURL:packaged?'http://127.0.0.1:8080':'http://127.0.0.1:5173',channel:process.env.STOCKFLOW_BROWSER || 'chrome'},
  webServer:packaged?undefined:{command:'npm run dev -- --host 127.0.0.1 --strictPort',url:'http://127.0.0.1:5173'},
  workers:1,
  reporter:'line'
})

