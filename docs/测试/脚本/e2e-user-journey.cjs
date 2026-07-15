const fs = require('fs')
const path = require('path')
const { chromium } = require('playwright')

const WEB = process.env.WEB_BASE || 'http://localhost:5173'
const API = process.env.API_BASE || 'http://localhost:8099'
const edge = process.env.EDGE_PATH || 'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe'
const evidenceDir = path.resolve(__dirname, '..', '证据')
fs.mkdirSync(evidenceDir, { recursive: true })

const runId = Date.now().toString().slice(-10)
const user = {
  nickname: `界面测试${runId.slice(-4)}`,
  phone: `137${runId.slice(-8)}`,
  qq: `6${runId.slice(-8)}`,
  password: 'UiTest123'
}
const results = []
const consoleEvents = []
let browser
let studentId

function assert(condition, message) {
  if (!condition) throw new Error(message)
}

async function test(id, title, fn) {
  const started = Date.now()
  try {
    const actual = await fn()
    results.push({ id, title, status: 'PASS', durationMs: Date.now() - started, actual: actual ?? '通过' })
    process.stdout.write(`PASS ${id} ${title}\n`)
  } catch (error) {
    results.push({ id, title, status: 'FAIL', durationMs: Date.now() - started, actual: error.message })
    process.stdout.write(`FAIL ${id} ${title}: ${error.message}\n`)
  }
}

async function api(method, url, token, body) {
  const headers = {}
  if (token) headers.Authorization = `Bearer ${token}`
  if (body !== undefined) headers['Content-Type'] = 'application/json'
  const response = await fetch(`${API}${url}`, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) })
  const payload = await response.json().catch(() => ({}))
  return { status: response.status, body: payload }
}

async function adminLogin() {
  const response = await api('POST', '/api/auth/login', '', { account: 'admin', password: 'admin' })
  assert(response.body?.code === 0, '管理员接口登录失败')
  return response.body.data.accessToken
}

async function main() {
  browser = await chromium.launch({ headless: true, executablePath: edge })
  const context = await browser.newContext({ viewport: { width: 1366, height: 768 }, locale: 'zh-CN' })
  const page = await context.newPage()
  page.on('console', (message) => {
    if (['error', 'warning'].includes(message.type())) consoleEvents.push({ type: message.type(), text: message.text(), url: page.url() })
  })
  page.on('pageerror', (error) => consoleEvents.push({ type: 'pageerror', text: error.message, url: page.url() }))

  await test('UI-AUTH-001', '注册路由展示独立学生注册页', async () => {
    await page.goto(`${WEB}/register`, { waitUntil: 'networkidle' })
    await page.screenshot({ path: path.join(evidenceDir, '01-register-desktop.png'), fullPage: true })
    assert(await page.getByRole('heading', { name: '创建账号' }).isVisible(), '注册标题不可见')
    assert(await page.getByText('领域大模型', { exact: true }).isVisible(), '品牌名不是领域大模型')
    assert((await page.getByText('管理端', { exact: true }).count()) === 0, '学生注册页出现管理端入口')
    return page.url()
  })

  await test('UI-AUTH-002', '1366x768注册页无需滚动即可看全', async () => {
    const dimensions = await page.evaluate(() => ({
      innerHeight: window.innerHeight,
      scrollHeight: document.documentElement.scrollHeight,
      innerWidth: window.innerWidth,
      scrollWidth: document.documentElement.scrollWidth
    }))
    assert(dimensions.scrollHeight <= dimensions.innerHeight + 2, `存在纵向滚动: ${JSON.stringify(dimensions)}`)
    assert(dimensions.scrollWidth <= dimensions.innerWidth + 2, `存在横向滚动: ${JSON.stringify(dimensions)}`)
    return dimensions
  })

  await test('UI-AUTH-003', '返回按钮不覆盖注册卡片', async () => {
    const back = await page.locator('.classic-auth-back').boundingBox()
    const card = await page.locator('.classic-auth-card').boundingBox()
    assert(back && card, '无法获取布局矩形')
    assert(back.y + back.height <= card.y + 1, `返回按钮与卡片重叠: back=${JSON.stringify(back)}, card=${JSON.stringify(card)}`)
    return { back, card }
  })

  await test('UI-AUTH-004', '注册输入框高度一致且密码框未放大', async () => {
    const boxes = await page.locator('.classic-register-form .ant-form-item input').evaluateAll((nodes) => nodes.map((node) => {
      const rect = node.closest('.ant-input-affix-wrapper')?.getBoundingClientRect() || node.getBoundingClientRect()
      return { aria: node.getAttribute('aria-label'), height: rect.height, width: rect.width }
    }))
    const heights = boxes.map((box) => Math.round(box.height))
    assert(boxes.length >= 7, `输入框数量不足: ${boxes.length}`)
    assert(Math.max(...heights) - Math.min(...heights) <= 2, `输入框高度不一致: ${JSON.stringify(boxes)}`)
    return boxes
  })

  await test('UI-AUTH-005', 'QQ输入框和发送验证码按钮同排且按钮较窄', async () => {
    const input = await page.getByLabel('QQ 号').boundingBox()
    const button = await page.getByRole('button', { name: '发送验证码' }).boundingBox()
    assert(input && button, 'QQ输入框或发送按钮不可见')
    assert(Math.abs(input.y - button.y) <= 2, `不在同一行: input.y=${input.y}, button.y=${button.y}`)
    assert(button.width < input.width * 0.5, `发送按钮占比过大: input=${input.width}, button=${button.width}`)
    return { input, button }
  })

  await test('UI-AUTH-006', '注册表单只要求五项必填', async () => {
    await page.locator('.classic-register-submit').click()
    await page.waitForTimeout(250)
    const errors = await page.locator('.ant-form-item-explain-error').allTextContents()
    assert(errors.length === 5, `预期5个必填错误，实际${errors.length}: ${errors.join('|')}`)
    assert(!errors.some((text) => text.includes('学校') || text.includes('学院')), '学校或学院被设置为必填')
    return errors
  })

  await test('UI-AUTH-024', '登录页可切换到QQ验证码找回密码', async () => {
    const resetPage = await context.newPage()
    await resetPage.goto(`${WEB}/login`, { waitUntil: 'networkidle' })
    await resetPage.getByRole('button', { name: '忘记密码？' }).click()
    assert(await resetPage.getByRole('heading', { name: '重置密码' }).isVisible(), '未进入重置密码表单')
    assert(await resetPage.getByText('通过 QQ 邮箱验证码设置新密码', { exact: true }).isVisible(), '找回方式说明错误')
    assert(await resetPage.getByRole('button', { name: /发送 QQ 邮箱验证码/ }).isVisible(), '缺少QQ验证码发送按钮')
    await resetPage.close()
    return '重置密码表单可见'
  })

  let debugCode = ''
  await test('UI-AUTH-007A', '验证码从QQ输入框右侧发送并反馈目标邮箱', async () => {
    await page.getByLabel('昵称').fill(user.nickname)
    await page.getByLabel('手机号').fill(user.phone)
    await page.getByLabel('QQ 号').fill(user.qq)
    await page.getByLabel('密码').fill(user.password)
    const [response] = await Promise.all([
      page.waitForResponse((item) => item.url().includes('/api/auth/send-email-code') && item.request().method() === 'POST'),
      page.getByRole('button', { name: '发送验证码' }).click()
    ])
    const payload = await response.json()
    debugCode = String(payload?.data?.debugCode || '')
    assert(/^\d{6}$/.test(debugCode), `未获得六位调试码: ${JSON.stringify(payload)}`)
    assert(payload.data.target === `${user.qq}@qq.com`, `目标邮箱错误: ${payload.data.target}`)
    return { target: payload.data.target, debugCode }
  })

  await test('UI-AUTH-007B', '学校学院留空可完成注册并自动登录', async () => {
    await page.getByLabel('验证码').fill(debugCode)
    const [response] = await Promise.all([
      page.waitForResponse((item) => item.url().includes('/api/auth/register') && item.request().method() === 'POST'),
      page.locator('.classic-register-submit').click()
    ])
    const payload = await response.json()
    assert(payload?.code === 0, `注册接口失败: ${JSON.stringify(payload)}`)
    studentId = payload.data.user.id
    await page.waitForURL(`${WEB}/learn`, { timeout: 10000 })
    await page.locator('.app-loading').waitFor({ state: 'hidden', timeout: 15000 })
    await page.locator('.account-entry').first().waitFor({ state: 'visible', timeout: 5000 })
    assert(await page.getByText('已登录', { exact: true }).count() === 0, '学生顶部栏仍显示“已登录”标签')
    await page.screenshot({ path: path.join(evidenceDir, '02-student-home.png'), fullPage: true })
    return { studentId, role: payload.data.user.role, level: payload.data.user.level, experience: payload.data.user.experience }
  })

  await test('UI-HOME-001', '账号状态合并到顶部悬浮入口且侧栏不再重复展示', async () => {
    assert((await page.locator('.desktop-sidebar .level-card').count()) === 0, '侧栏仍重复展示等级卡')
    await page.locator('.account-entry').first().hover()
    const detail = page.locator('.topbar-level-detail')
    await detail.waitFor({ state: 'visible', timeout: 5000 })
    const text = await detail.innerText()
    assert(text.includes('当前学习等级') && text.includes('累计经验'), `悬浮层等级信息不完整: ${text}`)
    assert(await detail.getByRole('button', { name: /查看个人中心/ }).isVisible(), '悬浮层缺少个人中心入口')
    assert(await detail.getByRole('button', { name: /退出登录/ }).isVisible(), '悬浮层缺少退出登录入口')
    await page.mouse.move(600, 500)
    return text
  })

  await test('UI-HOME-002', '推荐课程位于统计卡后、继续学习前', async () => {
    const stats = await page.locator('.dashboard-stats').boundingBox()
    const recommended = await page.getByRole('heading', { name: '推荐课程' }).boundingBox()
    const continuing = await page.locator('#continue-title').boundingBox()
    assert(stats && recommended && continuing, '首页模块缺失')
    assert(stats.y < recommended.y && recommended.y < continuing.y, `模块顺序错误: stats=${stats.y}, recommended=${recommended.y}, continue=${continuing.y}`)
    return { statsY: stats.y, recommendedY: recommended.y, continueY: continuing.y }
  })

  await test('UI-GUEST-001', '退出后成为游客且受限菜单引导登录', async () => {
    await page.locator('.account-entry').first().hover()
    const logoutButton = page.locator('.topbar-level-detail').getByRole('button', { name: /退出登录/ })
    await logoutButton.waitFor({ state: 'visible', timeout: 5000 })
    await logoutButton.click()
    await page.waitForTimeout(500)
    assert(await page.getByText('游客浏览', { exact: true }).isVisible(), '退出后未进入游客态')
    await page.getByText('AI 助手', { exact: true }).click()
    await page.waitForURL(/\/login/, { timeout: 5000 })
    return page.url()
  })

  await test('UI-AUTH-017/018', '错误密码提示后可用正确密码登录', async () => {
    const account = page.locator('input[autocomplete="username"]')
    const password = page.locator('input[autocomplete="current-password"]')
    await account.fill(user.phone)
    await password.fill('WrongPassword')
    await page.locator('.classic-login-actions .ant-btn-primary').click()
    await page.waitForTimeout(350)
    assert(await page.locator('.ant-message-error').count() > 0, '错误密码没有错误反馈')
    await password.fill(user.password)
    await page.locator('.classic-login-actions .ant-btn-primary').click()
    await page.waitForURL(`${WEB}/learn`, { timeout: 10000 })
    await page.locator('.app-loading').waitFor({ state: 'hidden', timeout: 15000 })
    return page.url()
  })

  await test('UI-COURSE-001', '课程详情按章节展示配套学习资源', async () => {
    await page.getByText('课程学习', { exact: true }).click()
    await page.locator('.catalog-course-card').first().getByRole('button', { name: '进入课程' }).click()
    assert(await page.locator('.detail-hero').isVisible(), '课程详情主区域不可见')
    const rows = page.locator('.resource-row')
    assert(await rows.count() >= 5, `配套资源数量不足: ${await rows.count()}`)
    const resourceText = (await rows.allTextContents()).join('\n')
    for (const type of ['视频', '题组练习', 'Notebook 实验', '互动游戏', '代码资源']) {
      assert(resourceText.includes(type), `课程章节缺少配套资源类型: ${type}`)
    }
    await page.getByRole('button', { name: '开始本章学习' }).first().click()
    assert(await page.getByRole('heading', { name: '本章学习路线' }).isVisible(), '无法进入章节学习正文')
    return { resourceRows: await rows.count(), types: ['VIDEO', 'QUESTION', 'LAB', 'GAME', 'CODE'] }
  })

  await test('UI-NAV-001', '学生七个主菜单均可操作且无页面异常', async () => {
    for (const label of ['学习首页', '课程学习', '我的学习', 'AI 助手', '学习讨论', '排行榜', '个人中心']) {
      await page.getByText(label, { exact: true }).click()
      await page.waitForTimeout(250)
      assert(page.url() === `${WEB}/learn`, `${label}导致异常路由: ${page.url()}`)
      assert((await page.locator('.app-loading').count()) === 0, `${label}持续加载`)
      if (label === '个人中心') {
        assert(await page.locator('.profile-level-block').isVisible(), '个人中心缺少等级与经验信息')
        assert(await page.locator('.profile-page-heading').getByRole('button', { name: /退出登录/ }).isVisible(), '个人中心缺少退出登录按钮')
      }
    }
    return '7/7菜单完成'
  })

  await test('UI-RESP-001', '390x844移动端没有横向溢出', async () => {
    const mobile = await browser.newContext({ viewport: { width: 390, height: 844 }, locale: 'zh-CN' })
    const mobilePage = await mobile.newPage()
    await mobilePage.goto(`${WEB}/register`, { waitUntil: 'networkidle' })
    const dimensions = await mobilePage.evaluate(() => ({ innerWidth: window.innerWidth, scrollWidth: document.documentElement.scrollWidth }))
    await mobilePage.screenshot({ path: path.join(evidenceDir, '03-register-mobile.png'), fullPage: true })
    assert(dimensions.scrollWidth <= dimensions.innerWidth + 2, `移动端横向溢出: ${JSON.stringify(dimensions)}`)
    await mobile.close()
    return dimensions
  })

  await test('UI-RESP-002', '1920x1080桌面端没有横向溢出', async () => {
    const desktop = await browser.newContext({ viewport: { width: 1920, height: 1080 }, locale: 'zh-CN' })
    const desktopPage = await desktop.newPage()
    await desktopPage.goto(`${WEB}/`, { waitUntil: 'networkidle' })
    const dimensions = await desktopPage.evaluate(() => ({
      innerWidth: window.innerWidth,
      scrollWidth: document.documentElement.scrollWidth,
      innerHeight: window.innerHeight
    }))
    await desktopPage.screenshot({ path: path.join(evidenceDir, '06-home-1920.png'), fullPage: true })
    assert(dimensions.scrollWidth <= dimensions.innerWidth + 2, `1920桌面端横向溢出: ${JSON.stringify(dimensions)}`)
    await desktop.close()
    return dimensions
  })

  await test('UI-ADMIN-001', '管理员独立路由登录且后台菜单完整', async () => {
    const adminContext = await browser.newContext({ viewport: { width: 1366, height: 768 }, locale: 'zh-CN' })
    const adminPage = await adminContext.newPage()
    adminPage.on('console', (message) => {
      if (['error', 'warning'].includes(message.type())) consoleEvents.push({ type: message.type(), text: message.text(), url: adminPage.url() })
    })
    adminPage.on('pageerror', (error) => consoleEvents.push({ type: 'pageerror', text: error.message, url: adminPage.url() }))
    await adminPage.goto(`${WEB}/admin`, { waitUntil: 'networkidle' })
    assert(adminPage.url().includes('/admin/login'), `未登录访问后台未跳转: ${adminPage.url()}`)
    await adminPage.locator('input[autocomplete="username"]').fill('admin')
    await adminPage.locator('input[autocomplete="current-password"]').fill('admin')
    await adminPage.getByRole('button', { name: '进入管理后台' }).click()
    await adminPage.waitForURL(`${WEB}/admin`, { timeout: 10000 })
    await adminPage.locator('.app-loading').waitFor({ state: 'hidden', timeout: 15000 })
    const menus = ['管理员仪表盘', '用户管理', '分类课程管理', '课程资源编排', '视频资源管理', '题库管理', '游戏资源管理', '代码资源管理', '实验 Notebook 管理', '等级配置管理', '经验奖励规则', '系统配置', 'AI 调用统计']
    const layoutIssues = []
    for (const label of menus) {
      const menu = adminPage.locator('.sidebar .side-item').filter({ hasText: label })
      assert(await menu.isVisible(), `后台缺少菜单: ${label}`)
      await menu.click()
      await adminPage.waitForTimeout(250)
      assert((await adminPage.locator('.app-loading').count()) === 0, `${label}持续加载`)
      assert((await adminPage.locator('.main').innerText()).trim().length > 0, `${label}页面为空`)
      const topbar = await adminPage.locator('.topbar').boundingBox()
      const heading = await adminPage.locator('.main h1').first().boundingBox().catch(() => null)
      if (topbar && heading && heading.y < topbar.y + topbar.height) {
        layoutIssues.push({ label, topbarBottom: topbar.y + topbar.height, headingY: heading.y })
      }
    }
    await adminPage.evaluate(() => window.scrollTo(0, 0))
    await adminPage.screenshot({ path: path.join(evidenceDir, '04-admin-home.png'), fullPage: true })
    await adminContext.close()
    assert(layoutIssues.length === 0, `后台菜单切换后主标题被顶部栏遮挡: ${JSON.stringify(layoutIssues)}`)
    return `${menus.length}/${menus.length}菜单已逐项打开`
  })

  await test('UI-NFR-003', '浏览器无未处理错误和关键资源404', async () => {
    const serious = consoleEvents.filter((event) => event.type !== 'warning' || /Failed|error|404/i.test(event.text))
    assert(serious.length === 0, `控制台异常: ${JSON.stringify(serious)}`)
    return consoleEvents
  })
}

main().catch((error) => {
  results.push({ id: 'RUNNER', title: '浏览器脚本运行器', status: 'FAIL', durationMs: 0, actual: error.stack || error.message })
  process.stderr.write(`${error.stack || error.message}\n`)
}).finally(async () => {
  if (studentId) {
    try {
      const token = await adminLogin()
      await api('DELETE', `/api/admin/users/${studentId}`, token)
    } catch (error) {
      results.push({ id: 'CLEAN-USER', title: '清理界面测试用户', status: 'FAIL', durationMs: 0, actual: error.message })
    }
  }
  if (browser) await browser.close()
  const summary = {
    runId,
    generatedAt: new Date().toISOString(),
    target: { web: WEB, api: API, browser: edge },
    total: results.length,
    passed: results.filter((item) => item.status === 'PASS').length,
    failed: results.filter((item) => item.status === 'FAIL').length,
    consoleEvents,
    results
  }
  const output = path.join(evidenceDir, `ui-results-${runId}.json`)
  fs.writeFileSync(output, JSON.stringify(summary, null, 2), 'utf8')
  fs.writeFileSync(path.join(evidenceDir, 'ui-results-latest.json'), JSON.stringify(summary, null, 2), 'utf8')
  process.stdout.write(`RESULT ${output}\nPASS=${summary.passed} FAIL=${summary.failed}\n`)
  process.exitCode = summary.failed ? 1 : 0
})
