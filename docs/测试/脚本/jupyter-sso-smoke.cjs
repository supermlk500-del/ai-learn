const fs = require('fs')
const path = require('path')
const { chromium } = require('playwright')

const API = process.env.API_BASE || 'http://localhost:8099'
const edge = process.env.EDGE_PATH || 'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe'
const evidenceDir = path.resolve(__dirname, '..', '证据')
let browser

async function get(url, token) {
  const response = await fetch(`${API}${url}`, {
    headers: token ? { Authorization: `Bearer ${token}` } : {}
  })
  const payload = await response.json()
  if (!response.ok || payload.code !== 0) throw new Error(`${url}: ${JSON.stringify(payload)}`)
  return payload.data
}

async function post(url, body, token) {
  const response = await fetch(`${API}${url}`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: `Bearer ${token}` } : {}) },
    body: JSON.stringify(body || {})
  })
  const payload = await response.json()
  if (!response.ok || payload.code !== 0) throw new Error(`${url}: ${JSON.stringify(payload)}`)
  return payload.data
}

(async () => {
  const login = await post('/api/auth/login', { account: '13800000000', password: '123456' })
  const courses = await get('/api/learning/courses', login.accessToken)
  const lab = courses
    .flatMap((course) => course.chapters || [])
    .flatMap((chapter) => chapter.resources || [])
    .find((resource) => resource.type === 'LAB' && !resource.locked)
  if (!lab) throw new Error('当前课程中没有可启动的 Notebook 实验资源')
  const launch = await post(`/api/jupyter/labs/${lab.id}/launch`, {}, login.accessToken)
  if (!launch.launched || !launch.launchUrl) throw new Error(`实验启动失败: ${JSON.stringify(launch)}`)
  browser = await chromium.launch({ headless: true, executablePath: edge })
  const page = await browser.newPage({ viewport: { width: 1366, height: 768 } })
  const errors = []
  page.on('pageerror', (error) => errors.push(error.message))
  const response = await page.goto(launch.launchUrl, { waitUntil: 'domcontentloaded', timeout: 60000 })
  await page.waitForTimeout(5000)
  await page.screenshot({ path: path.join(evidenceDir, '05-jupyter-sso.png'), fullPage: true })
  const result = {
    generatedAt: new Date().toISOString(),
    lab: { id: lab.id, title: lab.title, fileName: lab.fileName },
    launch,
    initialStatus: response?.status(),
    finalUrl: page.url(),
    title: await page.title(),
    bodyText: (await page.locator('body').innerText()).slice(0, 1000),
    errors,
    passed: page.url().includes('localhost:8000/hub/') && !page.url().includes('/hub/login') && errors.length === 0
  }
  fs.writeFileSync(path.join(evidenceDir, 'jupyter-sso-latest.json'), JSON.stringify(result, null, 2), 'utf8')
  console.log(JSON.stringify(result, null, 2))
  if (!result.passed) process.exitCode = 1
})().catch((error) => {
  fs.writeFileSync(path.join(evidenceDir, 'jupyter-sso-latest.json'), JSON.stringify({ passed: false, error: error.stack || error.message }, null, 2), 'utf8')
  console.error(error.stack || error.message)
  process.exitCode = 1
}).finally(async () => {
  if (browser) await browser.close()
})
