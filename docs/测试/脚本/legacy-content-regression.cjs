const crypto = require('crypto')
const fs = require('fs')
const path = require('path')
const { chromium } = require('playwright')
const sharp = require('sharp')

const WEB = process.env.WEB_BASE || 'http://localhost:5173'
const API = process.env.API_BASE || 'http://localhost:8099'
const edge = process.env.EDGE_PATH || 'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe'
const repoRoot = path.resolve(__dirname, '..', '..', '..')
const evidenceDir = path.resolve(__dirname, '..', '证据')
const manifest = JSON.parse(fs.readFileSync(path.join(repoRoot, 'legacy-content', 'manifest.json'), 'utf8'))
const expectedTypes = { VIDEO: 1, QUESTION: 5, LAB: 4, CODE: 4, GAME: 8 }
const expectedSetCounts = {
  'ML-LR-BASIC': 10,
  'ML-LR-LOSS': 5,
  'ML-LR-EVAL': 11,
  'ML-LR-ISSUES': 14,
  'ML-LR-APP': 10
}
const migrationFixture = process.env.LEGACY_MIGRATION_FIXTURE || 'auto'
const report = { generatedAt: new Date().toISOString(), target: { web: WEB, api: API }, checks: [], games: [] }
let browser
let adminToken
let studentToken
let studentId

function assert(condition, message) {
  if (!condition) throw new Error(message)
}

async function api(method, route, token, body) {
  const headers = {}
  if (token) headers.Authorization = `Bearer ${token}`
  if (body !== undefined) headers['Content-Type'] = 'application/json'
  const response = await fetch(`${API}${route}`, {
    method,
    headers,
    body: body === undefined ? undefined : JSON.stringify(body)
  })
  const payload = await response.json().catch(() => ({}))
  if (!response.ok || payload.code !== 0) {
    throw new Error(`${method} ${route} 失败: HTTP ${response.status} ${JSON.stringify(payload)}`)
  }
  return payload.data
}

async function check(id, title, fn) {
  const started = Date.now()
  try {
    const actual = await fn()
    report.checks.push({ id, title, status: 'PASS', durationMs: Date.now() - started, actual })
    process.stdout.write(`PASS ${id} ${title}\n`)
    return actual
  } catch (error) {
    report.checks.push({ id, title, status: 'FAIL', durationMs: Date.now() - started, actual: error.message })
    throw error
  }
}

function flattenCourses(courses) {
  const chapters = courses.flatMap((course) => course.chapters || [])
  const resources = chapters.flatMap((chapter) => chapter.resources || [])
  return { chapters, resources }
}

function assertCounts(actual, expected, label) {
  for (const [key, value] of Object.entries(expected)) {
    assert(actual[key] === value, `${label} ${key} 应为 ${value}，实际 ${actual[key]}`)
  }
  assert(Object.keys(actual).length === Object.keys(expected).length, `${label}存在额外分类: ${JSON.stringify(actual)}`)
}

async function analyzeCanvasScreenshot(buffer) {
  const { data, info } = await sharp(buffer).removeAlpha().raw().toBuffer({ resolveWithObject: true })
  const channels = info.channels
  const pixelCount = info.width * info.height
  const stridePixels = Math.max(1, Math.floor(pixelCount / 12000))
  let minimum = 255
  let maximum = 0
  let samples = 0
  for (let pixel = 0; pixel < pixelCount; pixel += stridePixels) {
    const offset = pixel * channels
    const luminance = Math.round((data[offset] * 299 + data[offset + 1] * 587 + data[offset + 2] * 114) / 1000)
    minimum = Math.min(minimum, luminance)
    maximum = Math.max(maximum, luminance)
    samples += 1
  }
  return { width: info.width, height: info.height, samples, luminanceRange: maximum - minimum }
}

async function login(account, password) {
  return api('POST', '/api/auth/login', '', { account, password })
}

async function registerTemporaryStudent() {
  const suffix = String(Date.now()).slice(-8)
  const qq = `7${suffix}`
  const phone = `139${suffix}`
  const codeResult = await api('POST', '/api/auth/send-email-code', '', { qq, purpose: 'REGISTER' })
  assert(/^\d{6}$/.test(String(codeResult.debugCode || '')), '本地回归环境未返回调试验证码')
  const registration = await api('POST', '/api/auth/register', '', {
    nickname: `迁移回归${suffix.slice(-4)}`,
    phone,
    qq,
    school: '',
    college: '',
    password: 'Migration123',
    emailCode: String(codeResult.debugCode)
  })
  studentId = registration.user.id
  studentToken = registration.accessToken
  return { id: studentId, phone, initialExperience: registration.user.experience }
}

async function completeGame(game, resource, page) {
  const launch = await api('GET', `/api/learning/games/${game.resourceId}/launch`, studentToken)
  const consoleErrors = []
  const webOrigin = new URL(WEB).origin
  page.removeAllListeners('console')
  page.removeAllListeners('pageerror')
  page.on('console', (message) => {
    if (message.type() === 'error') consoleErrors.push(message.text())
  })
  page.on('pageerror', (error) => consoleErrors.push(error.message))
  page.on('response', (response) => {
    if (response.status() >= 400) consoleErrors.push(`HTTP ${response.status()} ${response.url()}`)
  })
  page.on('requestfailed', (request) => {
    consoleErrors.push(`REQUEST_FAILED ${request.url()} ${request.failure()?.errorText || ''}`.trim())
  })
  page.on('request', (request) => {
    const url = request.url()
    if (/^https?:/i.test(url) && new URL(url).origin !== webOrigin) {
      consoleErrors.push(`EXTERNAL_REQUEST ${url}`)
    }
  })
  const response = await page.goto(`${WEB}${launch.launchUrl}`, { waitUntil: 'domcontentloaded', timeout: 20000 })
  await page.waitForTimeout(900)
  assert(response && response.ok(), `${game.gameCode} 入口返回 ${response && response.status()}`)
  if (game.gameCode === 'face-recognition') {
    await page.waitForFunction(() => {
      const text = document.getElementById('status')?.textContent?.trim() || ''
      return text && !text.includes('正在连接')
    }, null, { timeout: 10000 })
  }
  if (game.gameCode === 'cnn-visualization') {
    await page.locator('#extract-features').click()
    await page.waitForTimeout(1200)
  }
  if (game.gameCode === 'embedding-explorer') {
    await page.waitForFunction(() => /Points:\s*[1-9]\d*(?:\s*\|\s*|\s+)Dimension:\s*[1-9]\d*/.test(document.body.innerText), null, {
      timeout: 30000
    })
  }
  const visual = await page.evaluate(() => {
    const canvases = [...document.querySelectorAll('canvas')]
    const canvasPixels = canvases.map((canvas) => {
      try {
        if (!canvas.width || !canvas.height) return { type: 'none', readable: false, nonBlank: false }
        const context = canvas.getContext('2d')
        let data
        let type
        if (context) {
          data = context.getImageData(0, 0, canvas.width, canvas.height).data
          type = '2d'
        } else {
          const gl = canvas.getContext('webgl2') || canvas.getContext('webgl') || canvas.getContext('experimental-webgl')
          if (!gl) return { type: 'unknown', readable: false, nonBlank: false }
          data = new Uint8Array(gl.drawingBufferWidth * gl.drawingBufferHeight * 4)
          gl.readPixels(0, 0, gl.drawingBufferWidth, gl.drawingBufferHeight, gl.RGBA, gl.UNSIGNED_BYTE, data)
          type = 'webgl'
        }
        let nonBlank = false
        const stride = Math.max(4, Math.floor(data.length / 4000 / 4) * 4)
        for (let index = 0; index < data.length; index += stride) {
          if (data[index + 3] && (data[index] || data[index + 1] || data[index + 2])) {
            nonBlank = true
            break
          }
        }
        return { type, readable: true, nonBlank }
      } catch (_) {
        return { type: 'error', readable: false, nonBlank: false }
      }
    })
    return {
      title: document.title,
      textLength: (document.body.innerText || '').trim().length,
      interactiveCount: document.querySelectorAll('button,input,select,canvas,[role="button"]').length,
      canvasCount: canvases.length,
      nonBlankCanvasCount: canvasPixels.filter((item) => item.nonBlank).length,
      scrollWidth: document.documentElement.scrollWidth,
      innerWidth: window.innerWidth,
      bodyHeight: document.body.getBoundingClientRect().height,
      faceStatus: document.getElementById('status')?.textContent?.trim() || '',
      currentStep: document.getElementById('current-step')?.textContent?.trim() || '',
      embeddingShape: document.body.innerText.match(/Points:\s*\d+(?:\s*\|\s*|\s+)Dimension:\s*\d*/)?.[0] || '',
      canvasPixels
    }
  })
  assert(visual.textLength > 20, `${game.gameCode} 页面正文为空`)
  assert(visual.interactiveCount > 0, `${game.gameCode} 没有可交互内容`)
  assert(visual.bodyHeight > 100, `${game.gameCode} 页面高度异常`)
  assert(visual.scrollWidth <= visual.innerWidth + 4, `${game.gameCode} 出现横向溢出`)
  await page.screenshot({ path: path.join(evidenceDir, `legacy-game-${game.gameCode}.png`), fullPage: true })
  if (visual.canvasCount && visual.nonBlankCanvasCount === 0 && visual.canvasPixels.some((item) => item.type === 'webgl')) {
    const canvasImage = await page.locator('canvas').first().screenshot()
    visual.webglScreenshot = await analyzeCanvasScreenshot(canvasImage)
  }
  if (visual.canvasCount) {
    const screenshotRendered = (visual.webglScreenshot?.luminanceRange || 0) >= 12
    assert(visual.nonBlankCanvasCount > 0 || screenshotRendered, `${game.gameCode} Canvas 为空白: ${JSON.stringify({ canvasPixels: visual.canvasPixels, webglScreenshot: visual.webglScreenshot })}`)
  }
  if (game.gameCode === 'face-recognition') {
    assert(visual.faceStatus.includes('已连接'), `人脸服务未连通: ${visual.faceStatus}`)
  }
  if (game.gameCode === 'cnn-visualization') {
    assert(visual.currentStep && visual.currentStep !== '等待开始', `CNN 提取特征按钮没有推进步骤: ${visual.currentStep}`)
  }
  if (game.gameCode === 'embedding-explorer') {
    assert(/Points:\s*[1-9]\d*(?:\s*\|\s*|\s+)Dimension:\s*[1-9]\d*/.test(visual.embeddingShape), `Embedding 数据集没有加载: ${visual.embeddingShape}`)
  }
  assert(consoleErrors.length === 0, `${game.gameCode} 控制台异常: ${consoleErrors.join(' | ')}`)

  const completion = await api('POST', `/api/learning/game-sessions/${launch.sessionId}/complete`, studentToken, {
    nonce: launch.nonce,
    score: 100,
    durationSeconds: 30,
    evidence: { regression: true, gameCode: game.gameCode }
  })
  assert(completion.completed === true, `${game.gameCode} 满分未完成: ${JSON.stringify(completion)}`)
  assert(completion.experienceGained === resource.experience, `${game.gameCode} 首次经验应为 ${resource.experience}，实际 ${completion.experienceGained}`)
  const item = { code: game.gameCode, runtime: game.runtime, visual, experienceGained: completion.experienceGained }
  report.games.push(item)
  return item
}

async function main() {
  fs.mkdirSync(evidenceDir, { recursive: true })

  const admin = await login('admin', 'admin')
  adminToken = admin.accessToken
  await check('LEGACY-API-001', '迁移预检和真实库数量正确', async () => {
    const preview = await api('GET', '/api/admin/migrations/legacy-content/preview', adminToken)
    assert(preview.valid === true, `迁移清单无效: ${preview.issues?.join('；')}`)
    assert(preview.registeredRecords === 123, `迁移登记数错误: ${preview.registeredRecords}`)
    assertCounts(preview.existingTarget, {
      courses: 4, chapters: 13, resources: 22, questions: 50, questionSets: 5, games: 8
    }, '数据库数量')
    return preview.existingTarget
  })

  let courses
  await check('LEGACY-COURSE-001', '四门课程、十三章和资源编排完整', async () => {
    const items = await api('GET', '/api/learning/courses', '')
    courses = items
    const codes = items.map((item) => item.courseCode).sort()
    assert(JSON.stringify(codes) === JSON.stringify(['DL-CNN', 'ML-LR', 'NLP-RNN-EMBED', 'NN-BASIC']), `课程编码错误: ${codes}`)
    const { chapters, resources } = flattenCourses(items)
    assert(chapters.length === 13, `章节数错误: ${chapters.length}`)
    assert(resources.length === 22, `资源数错误: ${resources.length}`)
    const typeCounts = resources.reduce((result, item) => ({ ...result, [item.type]: (result[item.type] || 0) + 1 }), {})
    assertCounts(typeCounts, expectedTypes, '资源类型数量')
    assert(resources.filter((item) => item.type === 'QUESTION').every((item) => item.difficulty === 1), '题组资源必须从 Lv.1 开放')
    assert(resources.every((item) => item.difficulty <= 2), '迁移资源存在当前经验闭环无法解锁的等级')
    const adopted = items.find((item) => item.courseCode === 'ML-LR')
    assert(adopted, '缺少 ML-LR 课程')
    const isAdoptedFixture = migrationFixture === 'adopted'
      || (migrationFixture === 'auto' && adopted.title === '回归预测')
    if (isAdoptedFixture) {
      assert(adopted.id === 1 && adopted.title === '回归预测', `原课程未正确保留: ${JSON.stringify({ id: adopted.id, title: adopted.title })}`)
      assert(adopted.chapters[0].id === 1 && adopted.chapters[0].resources[0].id === 3, '原章节或视频 ID 未保留')
    } else {
      assert(migrationFixture === 'clean' || migrationFixture === 'auto', `未知迁移测试场景: ${migrationFixture}`)
      assert(adopted.title === '线性回归与回归预测', `空库课程标题错误: ${adopted.title}`)
      assert(Number(adopted.id) > 0 && Number(adopted.chapters[0]?.id) > 0 && Number(adopted.chapters[0]?.resources[0]?.id) > 0,
        '空库迁移后的课程、章节或资源关联不完整')
    }
    return { codes, chapterCount: chapters.length, resourceCount: resources.length, typeCounts }
  })
  const flattened = flattenCourses(courses)

  const adminQuestions = await api('GET', '/api/admin/question-bank/questions', adminToken)
  const questionById = new Map(adminQuestions.map((question) => [Number(question.id), question]))
  await check('LEGACY-QUESTION-001', '五十道题和五个题组完整且答案合法', async () => {
    assert(adminQuestions.length === 50, `题目数错误: ${adminQuestions.length}`)
    assert(new Set(adminQuestions.map((item) => item.questionCode)).size === 50, '题目编码重复')
    for (const question of adminQuestions) {
      assert(['A', 'B', 'C', 'D'].includes(question.correctAnswer), `${question.questionCode} 正确答案非法`)
      assert((question.options || []).some((option) => option.key === question.correctAnswer), `${question.questionCode} 答案不在选项中`)
    }
    const sets = await api('GET', '/api/admin/question-bank/sets', adminToken)
    const counts = Object.fromEntries(sets.map((set) => [set.setCode, set.questionCount]))
    assertCounts(counts, expectedSetCounts, '题组题量')
    return { questionCount: adminQuestions.length, setCounts: counts }
  })

  await check('LEGACY-FILE-001', '九个迁移文件下载内容与清单哈希一致', async () => {
    const resources = await api('GET', '/api/admin/resources', adminToken)
    const fileResources = resources.filter((resource) => resource.file_resource_id != null)
    assert(fileResources.length === 9, `文件资源数错误: ${fileResources.length}`)
    for (const resource of fileResources) {
      const asset = manifest.assets.find((item) => item.originalName === resource.file_name)
      assert(asset, `清单中缺少文件: ${resource.file_name}`)
      const response = await fetch(`${API}/api/files/${resource.file_resource_id}/download`, {
        headers: { Authorization: `Bearer ${adminToken}` }
      })
      assert(response.ok, `${resource.file_name} 下载失败: ${response.status}`)
      const bytes = Buffer.from(await response.arrayBuffer())
      const hash = crypto.createHash('sha256').update(bytes).digest('hex')
      assert(bytes.length === asset.sizeBytes && hash === asset.sha256, `${resource.file_name} 文件校验失败`)
    }
    return { verifiedFiles: fileResources.length }
  })

  await check('LEGACY-USER-001', '创建可清理的临时学生账号', async () => registerTemporaryStudent())

  await check('LEGACY-REWARD-001', '视频、题目、实验和代码只奖励一次', async () => {
    const mlCourse = courses.find((item) => item.courseCode === 'ML-LR')
    const mlResources = (mlCourse?.chapters || []).flatMap((chapter) => chapter.resources || [])
    const video = mlResources.find((item) => item.type === 'VIDEO')
    const questionResource = mlResources.find((item) => item.type === 'QUESTION')
    const lab = mlResources.find((item) => item.type === 'LAB')
    const code = mlResources.find((item) => item.type === 'CODE')
    assert(video && questionResource && lab && code, 'ML-LR 基础奖励测试资源不存在')
    const videoFirst = await api('POST', `/api/learning/videos/${video.id}/progress`, studentToken, {
      progressPercent: 100, currentSeconds: 60, durationSeconds: 60
    })
    const videoSecond = await api('POST', `/api/learning/videos/${video.id}/progress`, studentToken, {
      progressPercent: 100, currentSeconds: 60, durationSeconds: 60
    })
    assert(videoFirst.experienceGained === 20 && videoSecond.experienceGained === 0, '视频重复奖励异常')

    const sessionOne = await api('POST', '/api/learning/question-sessions', studentToken, { resourceId: questionResource.id })
    assert(!Object.prototype.hasOwnProperty.call(sessionOne.questions[0], 'correctAnswer'), '作答前泄露了正确答案')
    const firstQuestion = questionById.get(Number(sessionOne.questions[0].id))
    const answerOne = await api('POST', `/api/learning/question-sessions/${sessionOne.id}/questions/${firstQuestion.id}/submit`, studentToken, {
      answer: firstQuestion.correctAnswer
    })
    const sessionTwo = await api('POST', '/api/learning/question-sessions', studentToken, { resourceId: questionResource.id })
    const repeatQuestion = questionById.get(Number(sessionTwo.questions[0].id))
    const answerTwo = await api('POST', `/api/learning/question-sessions/${sessionTwo.id}/questions/${repeatQuestion.id}/submit`, studentToken, {
      answer: repeatQuestion.correctAnswer
    })
    assert(answerOne.correct && answerOne.experienceGained === 5, '首次答对未获得 5 经验')
    assert(answerTwo.correct && answerTwo.experienceGained === 0, '同一题重复获得经验')

    const labFirst = await api('POST', `/api/learning/resources/${lab.id}/complete`, studentToken)
    const labSecond = await api('POST', `/api/learning/resources/${lab.id}/complete`, studentToken)
    const codeFirst = await api('POST', `/api/learning/resources/${code.id}/complete`, studentToken)
    const codeSecond = await api('POST', `/api/learning/resources/${code.id}/complete`, studentToken)
    assert(labFirst.experienceGained === 30 && labSecond.experienceGained === 0, '实验重复奖励异常')
    assert(codeFirst.experienceGained === 10 && codeSecond.experienceGained === 0, '代码重复奖励异常')
    return { video: [20, 0], question: [5, 0], lab: [30, 0], code: [10, 0] }
  })

  await check('LEGACY-QUESTION-002', '五十道迁移题目均可作答且只奖励唯一首次答对', async () => {
    const questionResources = flattened.resources.filter((item) => item.type === 'QUESTION')
    let submitted = 0
    let experienceGained = 0
    for (const resource of questionResources) {
      const session = await api('POST', '/api/learning/question-sessions', studentToken, { resourceId: resource.id })
      for (const question of session.questions) {
        const source = questionById.get(Number(question.id))
        assert(source, `题目 ${question.id} 未出现在管理端题库`)
        const result = await api('POST', `/api/learning/question-sessions/${session.id}/questions/${question.id}/submit`, studentToken, {
          answer: source.correctAnswer
        })
        assert(result.correct === true, `${source.questionCode} 使用标准答案仍判错`)
        experienceGained += result.experienceGained
        submitted += 1
      }
    }
    assert(submitted === 50, `应提交 50 题，实际 ${submitted}`)
    assert(experienceGained === 245, `扣除已奖励题目后应新增 245 经验，实际 ${experienceGained}`)
    const me = await api('GET', '/api/auth/me', studentToken)
    assert(me.experience === 310 && me.level === 2, `完成前置学习后应为 Lv.2 / 310 经验，实际 Lv.${me.level} / ${me.experience}`)
    return { submitted, experienceGained, level: me.level, totalExperience: me.experience }
  })

  await check('LEGACY-GAME-001', '八个小游戏均可渲染、提交并获得一次经验', async () => {
    const games = await api('GET', '/api/admin/game-packages', adminToken)
    assert(games.length === 8, `游戏数错误: ${games.length}`)
    browser = await chromium.launch({ headless: true, executablePath: edge })
    const context = await browser.newContext({ viewport: { width: 1440, height: 900 }, locale: 'zh-CN' })
    const page = await context.newPage()
    for (const game of games) {
      const resource = flattened.resources.find((item) => Number(item.id) === Number(game.resourceId))
      assert(resource, `${game.gameCode} 未关联课程资源`)
      await completeGame(game, resource, page)
    }

    const repeated = games[0]
    const launch = await api('GET', `/api/learning/games/${repeated.resourceId}/launch`, studentToken)
    const completion = await api('POST', `/api/learning/game-sessions/${launch.sessionId}/complete`, studentToken, {
      nonce: launch.nonce, score: 100, durationSeconds: 10
    })
    assert(completion.experienceGained === 0, '重复完成游戏仍获得经验')
    await context.close()
    await browser.close()
    browser = null
    return { rendered: report.games.length, firstRewards: report.games.map((item) => item.experienceGained), repeatReward: 0 }
  })

  await check('LEGACY-REWARD-002', '临时学生最终经验流水汇总正确', async () => {
    const me = await api('GET', '/api/auth/me', studentToken)
    assert(me.experience === 520, `最终经验应为 520，实际 ${me.experience}`)
    return { experience: me.experience, expected: 520 }
  })
}

async function cleanup() {
  if (browser) await browser.close().catch(() => {})
  if (!studentId || !adminToken) return
  try {
    await api('DELETE', `/api/admin/users/${studentId}`, adminToken)
    const users = await api('GET', '/api/admin/users', adminToken)
    assert(!users.some((user) => Number(user.id) === Number(studentId)), '临时学生未被物理删除')
    report.cleanup = { studentId, status: 'PASS' }
  } catch (error) {
    report.cleanup = { studentId, status: 'FAIL', error: error.message }
  }
}

;(async () => {
  try {
    await main()
  } catch (error) {
    report.error = error.stack || error.message
  } finally {
    await cleanup()
    report.passed = report.checks.filter((item) => item.status === 'PASS').length
    const failedChecks = report.checks.filter((item) => item.status === 'FAIL').length
    report.failed = failedChecks + (report.error && failedChecks === 0 ? 1 : 0)
    report.status = report.failed === 0 && report.cleanup?.status === 'PASS' ? 'PASS' : 'FAIL'
    fs.writeFileSync(path.join(evidenceDir, 'legacy-content-regression.json'), JSON.stringify(report, null, 2), 'utf8')
  }
  if (report.status !== 'PASS') {
    console.error(report.error || JSON.stringify(report, null, 2))
    process.exitCode = 1
    return
  }
  console.log(`PASS legacy content regression: ${report.passed}/${report.checks.length} checks, 8/8 games`)
})()
