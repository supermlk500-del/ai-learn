const fs = require('fs')
const path = require('path')
const { chromium } = require('playwright')

const WEB = process.env.WEB_BASE || 'http://localhost:5173'
const API = process.env.API_BASE || 'http://localhost:8099'
const edge = process.env.EDGE_PATH || 'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe'
const evidenceDir = path.resolve(__dirname, '..', '证据')
let browser

async function login(account, password) {
  const response = await fetch(`${API}/api/auth/login`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ account, password })
  })
  const payload = await response.json()
  if (payload.code !== 0) throw new Error(`登录失败: ${JSON.stringify(payload)}`)
  return payload.data
}

function assert(condition, message) {
  if (!condition) throw new Error(message)
}

async function openSession(browser, session, route, viewport) {
  const context = await browser.newContext({ viewport, locale: 'zh-CN' })
  await context.addInitScript((value) => {
    localStorage.setItem('accessToken', value.accessToken)
    localStorage.setItem('refreshToken', value.refreshToken)
    localStorage.setItem('currentUserRole', value.user.role)
  }, session)
  const page = await context.newPage()
  await page.goto(`${WEB}${route}`, { waitUntil: 'networkidle' })
  await page.locator('.app-loading').waitFor({ state: 'hidden', timeout: 15000 }).catch(() => {})
  return { context, page }
}

async function computedAudit(page) {
  return page.evaluate(() => {
    const style = (selector) => {
      const node = document.querySelector(selector)
      if (!node) return null
      const value = getComputedStyle(node)
      return {
        backgroundColor: value.backgroundColor,
        backgroundImage: value.backgroundImage,
        color: value.color,
        borderColor: value.borderColor,
        borderRadius: value.borderRadius,
        boxShadow: value.boxShadow
      }
    }
    return {
      body: style('body'),
      topbar: style('.topbar'),
      sidebar: style('.sidebar'),
      activeNav: style('.side-item.active'),
      levelCard: style('.level-card'),
      accountEntry: style('.account-entry'),
      firstTag: style('.main .ant-tag'),
      firstCard: style('.main .dashboard-stat-card, .main .recommended-course-card, .main .ant-card'),
      progress: style('.main .ant-progress-bg'),
      primaryButton: style('.main .ant-btn-primary'),
      searchButton: style('.topbar .ant-input-search-button'),
      allTagBackgrounds: [...document.querySelectorAll('.main .ant-tag')].map((node) => getComputedStyle(node).backgroundColor),
      allTagColors: [...document.querySelectorAll('.main .ant-tag')].map((node) => getComputedStyle(node).color),
      dimensions: {
        innerWidth: window.innerWidth,
        scrollWidth: document.documentElement.scrollWidth
      }
    }
  })
}

(async () => {
  const [student, admin] = await Promise.all([
    login('13800000000', '123456'),
    login('admin', 'admin')
  ])
  browser = await chromium.launch({ headless: true, executablePath: edge })
  const result = { generatedAt: new Date().toISOString(), checks: [] }

  const studentView = await openSession(browser, student, '/learn', { width: 1366, height: 768 })
  const studentAudit = await computedAudit(studentView.page)
  assert(studentAudit.body.backgroundColor === 'rgb(248, 250, 252)', `页面背景错误: ${studentAudit.body.backgroundColor}`)
  assert(studentAudit.sidebar.backgroundColor === 'rgb(255, 255, 255)', `边栏背景错误: ${studentAudit.sidebar.backgroundColor}`)
  assert(studentAudit.activeNav.backgroundColor === 'rgb(241, 245, 249)', `激活导航背景错误: ${studentAudit.activeNav.backgroundColor}`)
  assert(studentAudit.activeNav.color === 'rgb(15, 23, 42)', `激活导航文字错误: ${studentAudit.activeNav.color}`)
  assert(studentAudit.activeNav.backgroundImage === 'none', `激活导航仍有渐变: ${studentAudit.activeNav.backgroundImage}`)
  assert(studentAudit.levelCard === null, '侧栏仍残留已要求删除的等级卡')
  assert(studentAudit.accountEntry !== null, '顶部账号状态入口不存在')
  assert(studentAudit.progress.backgroundColor === 'rgb(37, 99, 235)', `进度条不是科技蓝: ${studentAudit.progress.backgroundColor}`)
  assert(studentAudit.primaryButton.backgroundColor === 'rgb(37, 99, 235)', `主按钮不是科技蓝: ${studentAudit.primaryButton.backgroundColor}`)
  assert(studentAudit.searchButton.backgroundColor === 'rgb(37, 99, 235)' && studentAudit.searchButton.color === 'rgb(255, 255, 255)', `搜索按钮不是科技蓝: ${JSON.stringify(studentAudit.searchButton)}`)
  assert(studentAudit.allTagBackgrounds.every((color) => color === 'rgb(241, 245, 249)'), `标签背景未统一: ${studentAudit.allTagBackgrounds.join(',')}`)
  assert(studentAudit.allTagColors.every((color) => color === 'rgb(100, 116, 139)'), `标签文字未统一: ${studentAudit.allTagColors.join(',')}`)
  assert(studentAudit.firstCard !== null, '首页没有可审计的内容卡片')
  assert(studentAudit.firstCard.borderColor === 'rgb(226, 232, 240)', `卡片边框错误: ${studentAudit.firstCard.borderColor}`)
  assert(studentAudit.dimensions.scrollWidth <= studentAudit.dimensions.innerWidth + 2, '1366视口出现横向溢出')
  await studentView.page.locator('.account-entry').hover()
  await studentView.page.locator('.topbar-level-detail').waitFor({ state: 'visible', timeout: 5000 })
  const levelPopoverAudit = await studentView.page.evaluate(() => {
    const detail = getComputedStyle(document.querySelector('.topbar-level-detail'))
    const progress = getComputedStyle(document.querySelector('.topbar-level-detail .ant-progress-bg'))
    return {
      backgroundColor: detail.backgroundColor,
      backgroundImage: detail.backgroundImage,
      progressColor: progress.backgroundColor,
      hasProfileAction: [...document.querySelectorAll('.topbar-level-detail button')].some((node) => node.textContent.includes('个人中心')),
      hasLogoutAction: [...document.querySelectorAll('.topbar-level-detail button')].some((node) => node.textContent.includes('退出登录'))
    }
  })
  assert(['rgba(0, 0, 0, 0)', 'rgb(255, 255, 255)'].includes(levelPopoverAudit.backgroundColor), `等级悬浮层背景过重: ${levelPopoverAudit.backgroundColor}`)
  assert(levelPopoverAudit.backgroundImage === 'none', `等级悬浮层仍有渐变: ${levelPopoverAudit.backgroundImage}`)
  assert(levelPopoverAudit.progressColor === 'rgb(37, 99, 235)', `等级悬浮层进度条颜色错误: ${levelPopoverAudit.progressColor}`)
  assert(levelPopoverAudit.hasProfileAction && levelPopoverAudit.hasLogoutAction, '等级悬浮层缺少个人中心或退出登录入口')
  await studentView.page.mouse.move(600, 500)
  await studentView.page.screenshot({ path: path.join(evidenceDir, '07-minimal-home-1366.png'), fullPage: true })
  result.checks.push({ view: 'student-1366', status: 'PASS', computed: studentAudit, levelPopover: levelPopoverAudit })

  await studentView.page.getByText('课程学习', { exact: true }).click()
  await studentView.page.locator('.catalog-course-card').first().getByRole('button', { name: '进入课程' }).click()
  const courseAudit = await studentView.page.evaluate(() => {
    const hero = getComputedStyle(document.querySelector('.detail-hero'))
    const tags = [...document.querySelectorAll('.detail-hero .ant-tag')].map((node) => {
      const style = getComputedStyle(node)
      return { backgroundColor: style.backgroundColor, color: style.color }
    })
    return { heroBackground: hero.backgroundColor, heroImage: hero.backgroundImage, tags }
  })
  assert(courseAudit.heroBackground === 'rgb(255, 255, 255)' && courseAudit.heroImage === 'none', `课程详情仍有重色或渐变: ${JSON.stringify(courseAudit)}`)
  assert(courseAudit.tags.every((tag) => tag.backgroundColor === 'rgb(241, 245, 249)' && tag.color === 'rgb(100, 116, 139)'), '课程详情标签未统一')
  await studentView.page.screenshot({ path: path.join(evidenceDir, '10-minimal-course.png'), fullPage: true })
  result.checks.push({ view: 'course-detail-1366', status: 'PASS', computed: courseAudit })
  await studentView.page.getByText('学习首页', { exact: true }).click()

  await studentView.page.setViewportSize({ width: 1920, height: 1080 })
  await studentView.page.waitForTimeout(300)
  const wideAudit = await computedAudit(studentView.page)
  assert(wideAudit.dimensions.scrollWidth <= wideAudit.dimensions.innerWidth + 2, '1920视口出现横向溢出')
  await studentView.page.screenshot({ path: path.join(evidenceDir, '08-minimal-home-1920.png'), fullPage: true })
  result.checks.push({ view: 'student-1920', status: 'PASS', computed: wideAudit })
  await studentView.context.close()

  const mobileView = await openSession(browser, student, '/learn', { width: 390, height: 844 })
  const mobileAudit = await computedAudit(mobileView.page)
  assert(mobileAudit.body.backgroundColor === 'rgb(248, 250, 252)', '移动端背景色错误')
  assert(mobileAudit.activeNav.backgroundColor === 'rgb(241, 245, 249)', '移动端激活导航颜色错误')
  assert(mobileAudit.dimensions.scrollWidth <= mobileAudit.dimensions.innerWidth + 2, '390移动视口出现横向溢出')
  await mobileView.page.screenshot({ path: path.join(evidenceDir, '11-minimal-home-mobile.png'), fullPage: true })
  result.checks.push({ view: 'student-mobile-390', status: 'PASS', computed: mobileAudit })
  await mobileView.context.close()

  const adminView = await openSession(browser, admin, '/admin', { width: 1366, height: 768 })
  const aiMenu = adminView.page.locator('.sidebar .side-item').filter({ hasText: 'AI 调用统计' })
  await aiMenu.click()
  await adminView.page.waitForTimeout(350)
  const boxes = {
    topbar: await adminView.page.locator('.topbar').boundingBox(),
    heading: await adminView.page.locator('.main h1').first().boundingBox(),
    sidebar: await adminView.page.locator('.sidebar').boundingBox()
  }
  assert(boxes.topbar && boxes.heading && boxes.heading.y >= boxes.topbar.y + boxes.topbar.height, `后台标题仍被遮挡: ${JSON.stringify(boxes)}`)
  const adminAudit = await computedAudit(adminView.page)
  assert(adminAudit.allTagBackgrounds.every((color) => color === 'rgb(241, 245, 249)'), '后台标签仍有多色背景')
  await adminView.page.screenshot({ path: path.join(evidenceDir, '09-minimal-admin.png'), fullPage: true })
  result.checks.push({ view: 'admin-1366', status: 'PASS', computed: adminAudit, boxes })
  await adminView.context.close()

  result.status = 'PASS'
  fs.writeFileSync(path.join(evidenceDir, 'minimal-theme-audit.json'), JSON.stringify(result, null, 2), 'utf8')
  await browser.close()
  console.log('PASS minimal theme audit: 5/5 views')
})().catch(async (error) => {
  fs.writeFileSync(path.join(evidenceDir, 'minimal-theme-audit.json'), JSON.stringify({ status: 'FAIL', error: error.stack || error.message }, null, 2), 'utf8')
  if (browser) await browser.close().catch(() => {})
  console.error(error.stack || error.message)
  process.exitCode = 1
})
