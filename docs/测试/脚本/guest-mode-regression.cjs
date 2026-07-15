const fs = require('fs')
const path = require('path')
const { chromium } = require('playwright')

const WEB = process.env.WEB_BASE || 'http://localhost:5173'
const edge = process.env.EDGE_PATH || 'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe'
const evidenceDir = path.resolve(__dirname, '..', '证据')
const studentSession = {
  accessToken: 'student-access-token',
  refreshToken: 'student-refresh-token',
  role: 'STUDENT'
}
const adminSession = {
  accessToken: 'admin-access-token',
  refreshToken: 'admin-refresh-token',
  role: 'ADMIN'
}
const authenticatedUser = {
  id: 11,
  nickname: '测试学生',
  level: 2,
  levelName: '进阶学习者',
  experience: 360,
  role: 'STUDENT'
}
let browser

function assert(condition, message) {
  if (!condition) throw new Error(message)
}

function seedStoredSessions(page) {
  return page.evaluate(({ student, admin }) => {
    localStorage.setItem('auth.student.accessToken', student.accessToken)
    localStorage.setItem('auth.student.refreshToken', student.refreshToken)
    localStorage.setItem('auth.student.role', student.role)
    localStorage.setItem('auth.admin.accessToken', admin.accessToken)
    localStorage.setItem('auth.admin.refreshToken', admin.refreshToken)
    localStorage.setItem('auth.admin.role', admin.role)
    localStorage.setItem('accessToken', 'legacy-access-token')
    localStorage.setItem('refreshToken', 'legacy-refresh-token')
    localStorage.setItem('currentUserRole', 'STUDENT')
  }, { student: studentSession, admin: adminSession })
}

async function mockApis(page) {
  const metrics = { meCalls: 0, authorizationHeaders: [] }
  await page.route('**/api/**', async (route) => {
    const request = route.request()
    const pathname = new URL(request.url()).pathname
    const authorization = request.headers().authorization || ''
    if (authorization) metrics.authorizationHeaders.push({ pathname, authorization })

    let data = []
    if (pathname === '/api/auth/me') {
      metrics.meCalls += 1
      data = authenticatedUser
    } else if (pathname === '/api/learning/dashboard') {
      data = {
        user: authenticatedUser,
        nextLevelExperience: 600,
        todayMinutes: 15,
        videoCompleted: 1,
        questionAccuracy: 80,
        labCompleted: 0,
        gameCompleted: 0,
        continueCourse: null,
        recentLogs: []
      }
    } else if (pathname === '/api/users/me/progress') {
      data = {}
    }

    await route.fulfill({
      status: 200,
      contentType: 'application/json; charset=utf-8',
      body: JSON.stringify({ code: 0, message: 'ok', data })
    })
  })
  return metrics
}

async function storedState(page) {
  return page.evaluate(() => ({
    studentAccess: localStorage.getItem('auth.student.accessToken'),
    studentRefresh: localStorage.getItem('auth.student.refreshToken'),
    studentRole: localStorage.getItem('auth.student.role'),
    adminAccess: localStorage.getItem('auth.admin.accessToken'),
    adminRefresh: localStorage.getItem('auth.admin.refreshToken'),
    adminRole: localStorage.getItem('auth.admin.role'),
    legacyAccess: localStorage.getItem('accessToken'),
    legacyRefresh: localStorage.getItem('refreshToken'),
    legacyRole: localStorage.getItem('currentUserRole')
  }))
}

function assertGuestStorage(state, label) {
  assert(!state.studentAccess && !state.studentRefresh && !state.studentRole, `${label}未清除学生会话: ${JSON.stringify(state)}`)
  assert(!state.legacyAccess && !state.legacyRefresh && !state.legacyRole, `${label}未清除旧版共享会话: ${JSON.stringify(state)}`)
  assert(state.adminAccess === adminSession.accessToken, `${label}误删管理员 accessToken`)
  assert(state.adminRefresh === adminSession.refreshToken, `${label}误删管理员 refreshToken`)
  assert(state.adminRole === adminSession.role, `${label}误删管理员角色`)
}

async function waitForGuest(page, requireVisibleLabel = true) {
  await page.waitForURL(`${WEB}/learn`, { timeout: 10000 })
  await page.locator('.app-loading').waitFor({ state: 'hidden', timeout: 15000 })
  if (requireVisibleLabel) {
    await page.locator('.guest-label').waitFor({ state: 'visible', timeout: 5000 })
    assert((await page.locator('.account-entry strong').first().textContent())?.trim() === '游客', '账号入口没有显示游客')
  } else {
    assert((await page.locator('.guest-label').textContent())?.trim() === '游客浏览', '移动端没有进入游客状态')
  }
}

async function testHomepageGuest() {
  const context = await browser.newContext({ viewport: { width: 1440, height: 900 }, locale: 'zh-CN' })
  const page = await context.newPage()
  const metrics = await mockApis(page)
  await page.goto(`${WEB}/`, { waitUntil: 'networkidle' })
  await seedStoredSessions(page)
  await page.locator('.home-nav-actions .home-btn-guest').click()
  await waitForGuest(page)
  const state = await storedState(page)
  assertGuestStorage(state, '官网访客模式')
  assert(metrics.meCalls === 0, `访客模式仍调用 /api/auth/me: ${metrics.meCalls}`)
  await page.reload({ waitUntil: 'networkidle' })
  await page.locator('.guest-label').waitFor({ state: 'visible', timeout: 5000 })
  assert(metrics.meCalls === 0, '游客刷新后恢复了旧登录态')
  await page.screenshot({ path: path.join(evidenceDir, '12-guest-mode-after-entry.png'), fullPage: true })
  await context.close()
  return { state, meCalls: metrics.meCalls, refreshStillGuest: true }
}

async function testResourceEntryKeepsLogin() {
  const context = await browser.newContext({ viewport: { width: 1440, height: 900 }, locale: 'zh-CN' })
  const page = await context.newPage()
  const metrics = await mockApis(page)
  await page.goto(`${WEB}/`, { waitUntil: 'networkidle' })
  await seedStoredSessions(page)
  await page.locator('.home-hero-actions button').nth(1).click()
  await page.waitForURL(`${WEB}/learn`, { timeout: 10000 })
  await page.locator('.app-loading').waitFor({ state: 'hidden', timeout: 15000 })
  const state = await storedState(page)
  assert(state.studentAccess === studentSession.accessToken, '查看资源错误地清除了学生登录态')
  assert(metrics.meCalls === 1, `查看资源没有恢复登录账号: ${metrics.meCalls}`)
  assert((await page.locator('.account-entry strong').first().textContent())?.trim() === authenticatedUser.nickname, '查看资源没有显示原登录账号')
  assert(metrics.authorizationHeaders.some((item) => item.authorization === `Bearer ${studentSession.accessToken}`), '登录请求未携带学生 Token')
  await context.close()
  return { studentAccess: state.studentAccess, meCalls: metrics.meCalls, account: authenticatedUser.nickname }
}

async function testAuthPageGuest(route, selector, label) {
  const context = await browser.newContext({ viewport: { width: 1440, height: 900 }, locale: 'zh-CN' })
  const page = await context.newPage()
  const metrics = await mockApis(page)
  await page.goto(`${WEB}${route}`, { waitUntil: 'networkidle' })
  await seedStoredSessions(page)
  await page.locator(selector).click()
  await waitForGuest(page)
  const state = await storedState(page)
  assertGuestStorage(state, label)
  assert(metrics.meCalls === 0, `${label}仍恢复了登录账号`)
  await context.close()
  return { route, cleared: true }
}

async function testMobileGuest() {
  const context = await browser.newContext({ viewport: { width: 390, height: 844 }, locale: 'zh-CN' })
  const page = await context.newPage()
  await mockApis(page)
  await page.goto(`${WEB}/`, { waitUntil: 'networkidle' })
  await seedStoredSessions(page)
  await page.locator('.home-menu-button').click()
  await page.locator('#home-mobile-menu button:last-child').click()
  await waitForGuest(page, false)
  const state = await storedState(page)
  assertGuestStorage(state, '移动端访客模式')
  await context.close()
  return { viewport: '390x844', cleared: true }
}

;(async () => {
  fs.mkdirSync(evidenceDir, { recursive: true })
  browser = await chromium.launch({ headless: true, executablePath: edge })
  const report = {
    generatedAt: new Date().toISOString(),
    homepageGuest: await testHomepageGuest(),
    resourceEntry: await testResourceEntryKeepsLogin(),
    loginGuest: await testAuthPageGuest('/login', '.classic-guest-entry .ant-btn', '登录页访客模式'),
    registerGuest: await testAuthPageGuest('/register', '.classic-register-guest .ant-btn', '注册页访客模式'),
    mobileGuest: await testMobileGuest(),
    status: 'PASS'
  }
  fs.writeFileSync(path.join(evidenceDir, 'guest-mode-regression.json'), JSON.stringify(report, null, 2), 'utf8')
  await browser.close()
  console.log('PASS guest mode regression: 5/5 scenarios')
  console.log(JSON.stringify(report, null, 2))
})().catch(async (error) => {
  fs.mkdirSync(evidenceDir, { recursive: true })
  fs.writeFileSync(path.join(evidenceDir, 'guest-mode-regression.json'), JSON.stringify({ status: 'FAIL', error: error.stack || error.message }, null, 2), 'utf8')
  if (browser) await browser.close().catch(() => {})
  console.error(error.stack || error.message)
  process.exitCode = 1
})
