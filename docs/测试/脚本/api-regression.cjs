const fs = require('fs')
const path = require('path')

const BASE = process.env.API_BASE || 'http://localhost:8099'
const evidenceDir = path.resolve(__dirname, '..', '证据')
fs.mkdirSync(evidenceDir, { recursive: true })

const runId = Date.now().toString().slice(-10)
const testUser = {
  nickname: `接口测试学生${runId.slice(-4)}`,
  phone: `139${runId.slice(-8)}`,
  qq: `7${runId.slice(-8)}`,
  password: 'Test123456',
  school: '',
  college: ''
}

const results = []
let studentToken = ''
let refreshToken = ''
let studentId
let currentStudentPassword = testUser.password
let adminToken = ''
let categoryId
let courseId
let chapterId
const resourceIds = {}
let temporaryLevelId
let rewardRuleBackup
let settingBackup

function compact(value) {
  const text = typeof value === 'string' ? value : JSON.stringify(value)
  return text.length > 800 ? `${text.slice(0, 800)}...` : text
}

function assert(condition, message) {
  if (!condition) throw new Error(message)
}

async function request(method, url, { token, body, headers } = {}) {
  const options = { method, headers: { ...(headers || {}) } }
  if (token) options.headers.Authorization = `Bearer ${token}`
  if (body !== undefined) {
    if (body instanceof FormData) {
      options.body = body
    } else {
      options.headers['Content-Type'] = 'application/json'
      options.body = JSON.stringify(body)
    }
  }
  const response = await fetch(`${BASE}${url}`, options)
  const type = response.headers.get('content-type') || ''
  const payload = type.includes('application/json') ? await response.json() : await response.text()
  return { status: response.status, headers: Object.fromEntries(response.headers.entries()), body: payload }
}

function data(response) {
  assert(response.status >= 200 && response.status < 300, `HTTP ${response.status}: ${compact(response.body)}`)
  assert(response.body && response.body.code === 0, `业务失败: ${compact(response.body)}`)
  return response.body.data
}

async function test(id, title, fn) {
  const started = Date.now()
  try {
    const actual = await fn()
    results.push({ id, title, status: 'PASS', durationMs: Date.now() - started, actual: compact(actual ?? '通过') })
    process.stdout.write(`PASS ${id} ${title}\n`)
  } catch (error) {
    results.push({ id, title, status: 'FAIL', durationMs: Date.now() - started, actual: error.message })
    process.stdout.write(`FAIL ${id} ${title}: ${error.message}\n`)
  }
}

async function safeDelete(url) {
  if (!adminToken) return
  try { await request('DELETE', url, { token: adminToken }) } catch (_) {}
}

async function main() {
  await test('API-001', '公开课程接口无需登录', async () => {
    const courses = data(await request('GET', '/api/learning/courses'))
    assert(Array.isArray(courses) && courses.length > 0, '课程列表为空')
    return `课程数=${courses.length}`
  })

  await test('SEC-001', '公开题目不泄露正确答案', async () => {
    const courses = data(await request('GET', '/api/learning/courses'))
    const questions = courses.flatMap((course) => course.chapters || [])
      .flatMap((chapter) => chapter.resources || [])
      .filter((resource) => resource.type === 'QUESTION')
    assert(questions.length > 0, '没有题目测试数据')
    assert(questions.every((q) => q.correctAnswer == null), '公开响应包含正确答案')
    return `检查题目数=${questions.length}`
  })

  await test('SEC-002', '游客不能写入学习进度', async () => {
    const response = await request('POST', '/api/learning/videos/4001/progress', { body: { progressPercent: 100 } })
    assert([401, 403].includes(response.status), `预期401/403，实际${response.status}`)
    return `HTTP ${response.status}`
  })

  await test('AUTH-010', '后端拒绝缺少必填字段的注册', async () => {
    const response = await request('POST', '/api/auth/register', { body: { nickname: '', phone: '', qq: '', password: '', emailCode: '' } })
    assert(response.body?.code !== 0, '空数据被注册成功')
    return response.body.message
  })

  let emailCode = ''
  await test('AUTH-015', 'QQ邮箱验证码发送', async () => {
    const sent = data(await request('POST', '/api/auth/send-email-code', { body: { qq: testUser.qq, purpose: 'REGISTER' } }))
    assert(sent.target === `${testUser.qq}@qq.com`, `目标邮箱错误: ${sent.target}`)
    assert(/^\d{6}$/.test(String(sent.debugCode || '')), '本地环境未返回六位调试码')
    emailCode = String(sent.debugCode)
    return { target: sent.target, debugCode: emailCode }
  })

  await test('AUTH-007', '仅填写最小必填信息可注册并自动登录', async () => {
    assert(emailCode, '验证码前置步骤失败')
    const registered = data(await request('POST', '/api/auth/register', { body: { ...testUser, emailCode } }))
    assert(registered.user.role === 'STUDENT', `角色错误: ${registered.user.role}`)
    assert(Number(registered.user.level) === 1, `初始等级错误: ${registered.user.level}`)
    assert(Number(registered.user.experience) === 0, `初始经验错误: ${registered.user.experience}`)
    studentToken = registered.accessToken
    refreshToken = registered.refreshToken
    studentId = registered.user.id
    return { userId: studentId, role: registered.user.role, level: registered.user.level, experience: registered.user.experience }
  })

  await test('AUTH-012', '验证码不可重复使用', async () => {
    const second = await request('POST', '/api/auth/register', {
      body: { ...testUser, phone: `138${runId.slice(-8)}`, emailCode }
    })
    assert(second.body?.code !== 0, '已使用验证码再次注册成功')
    return second.body.message
  })

  await test('AUTH-018', '错误密码不能登录', async () => {
    const response = await request('POST', '/api/auth/login', { body: { account: testUser.phone, password: 'WrongPassword' } })
    assert(response.body?.code !== 0, '错误密码登录成功')
    return response.body.message
  })

  await test('AUTH-017', '手机号登录成功', async () => {
    const logged = data(await request('POST', '/api/auth/login', { body: { account: testUser.phone, password: testUser.password } }))
    assert(logged.user.id === studentId, '登录用户与注册用户不一致')
    studentToken = logged.accessToken
    refreshToken = logged.refreshToken
    return `userId=${logged.user.id}`
  })

  await test('AUTH-017B', 'QQ号登录成功', async () => {
    const logged = data(await request('POST', '/api/auth/login', { body: { account: testUser.qq, password: currentStudentPassword } }))
    assert(logged.user.id === studentId, 'QQ登录用户与注册用户不一致')
    return `userId=${logged.user.id}`
  })

  await test('AUTH-023', 'access token不能冒充refresh token', async () => {
    const response = await request('POST', '/api/auth/refresh', { body: { refreshToken: studentToken } })
    assert(response.body?.code !== 0 || [401, 403].includes(response.status), 'access token成功刷新')
    return compact(response.body)
  })

  await test('AUTH-022', 'refresh token可换取新access token', async () => {
    const refreshed = data(await request('POST', '/api/auth/refresh', { body: { refreshToken } }))
    assert(refreshed.accessToken, '未返回access token')
    studentToken = refreshed.accessToken
    const current = data(await request('GET', '/api/users/me', { token: studentToken }))
    assert(current.id === studentId, '刷新后的access token无法访问当前用户')
    return `expiresIn=${refreshed.expiresIn}`
  })

  await test('AUTH-020', '管理员账号登录成功', async () => {
    const logged = data(await request('POST', '/api/auth/login', { body: { account: 'admin', password: 'admin' } }))
    assert(logged.user.role === 'ADMIN', '种子账号不是管理员')
    adminToken = logged.accessToken
    return `adminId=${logged.user.id}`
  })

  await test('ADM-001', '学生token不能访问管理员接口', async () => {
    const response = await request('GET', '/api/admin/users', { token: studentToken })
    assert(response.status === 403, `预期403，实际${response.status}`)
    return `HTTP ${response.status}`
  })

  await test('ADM-002', '管理员仪表盘三组数据可读取', async () => {
    const summary = data(await request('GET', '/api/admin/dashboard/summary', { token: adminToken }))
    const trends = data(await request('GET', '/api/admin/dashboard/trends', { token: adminToken }))
    const ranking = data(await request('GET', '/api/admin/dashboard/ranking', { token: adminToken }))
    assert(summary && Array.isArray(trends) && Array.isArray(ranking), '仪表盘数据结构错误')
    return { summary, trendCount: trends.length, rankingCount: ranking.length }
  })

  await test('ADM-003', '管理员可读取测试学生学习详情', async () => {
    const detail = data(await request('GET', `/api/admin/users/${studentId}/learning-detail`, { token: adminToken }))
    assert(Number(detail.user?.id || detail.id) === Number(studentId), `用户详情ID不一致: ${compact(detail)}`)
    return detail
  })

  await test('ADM-008', '等级配置可创建、修改和读取', async () => {
    const created = data(await request('POST', '/api/admin/levels', { token: adminToken, body: {
      level: 99, levelName: `E2E等级-${runId}`, minExperience: 1, badgeColor: 'cyan', description: '自动化临时等级', sortOrder: 999
    } }))
    temporaryLevelId = Number(created.id)
    assert(temporaryLevelId > 0, `等级ID无效: ${compact(created)}`)
    const updated = data(await request('PUT', `/api/admin/levels/${temporaryLevelId}`, { token: adminToken, body: {
      level: 99, levelName: `E2E等级已更新-${runId}`, minExperience: 1, badgeColor: 'green', description: '已更新', sortOrder: 998
    } }))
    const levels = data(await request('GET', '/api/admin/levels', { token: adminToken }))
    const current = levels.find((item) => Number(item.id) === temporaryLevelId)
    assert(current && Number(current.level) === 99, '等级读取失败')
    assert(String(updated.level_name || updated.levelName).includes('已更新'), `等级修改未生效: ${compact(updated)}`)
    return { createdId: created.id, updatedName: updated.level_name || updated.levelName, pendingUpgradeVerification: true }
  })

  await test('ADM-009', '奖励规则可修改、读取并恢复', async () => {
    const rules = data(await request('GET', '/api/admin/reward-rules', { token: adminToken }))
    const video = rules.find((item) => String(item.resource_type || item.resourceType).toUpperCase() === 'VIDEO')
    assert(video, '未找到VIDEO奖励规则')
    rewardRuleBackup = {
      id: Number(video.id),
      resourceType: video.resource_type || video.resourceType,
      defaultExperience: Number(video.default_experience ?? video.defaultExperience),
      rewardOnce: Boolean(video.reward_once ?? video.rewardOnce),
      enabled: Boolean(video.enabled),
      description: video.description,
      sortOrder: Number(video.sort_order ?? video.sortOrder)
    }
    data(await request('PUT', `/api/admin/reward-rules/${rewardRuleBackup.id}`, { token: adminToken, body: {
      ...rewardRuleBackup, defaultExperience: rewardRuleBackup.defaultExperience + 1, description: `E2E临时修改-${runId}`
    } }))
    const changed = data(await request('GET', '/api/admin/reward-rules', { token: adminToken }))
      .find((item) => Number(item.id) === rewardRuleBackup.id)
    assert(Number(changed.default_experience ?? changed.defaultExperience) === rewardRuleBackup.defaultExperience + 1, '奖励规则修改未生效')
    data(await request('PUT', `/api/admin/reward-rules/${rewardRuleBackup.id}`, { token: adminToken, body: rewardRuleBackup }))
    const restored = data(await request('GET', '/api/admin/reward-rules', { token: adminToken }))
      .find((item) => Number(item.id) === rewardRuleBackup.id)
    assert(Number(restored.default_experience ?? restored.defaultExperience) === rewardRuleBackup.defaultExperience, '奖励规则未恢复')
    rewardRuleBackup = undefined
    return { ruleId: video.id, modifiedAndRestored: true }
  })

  await test('ADM-010', '系统设置可批量修改、读取并恢复', async () => {
    const settings = data(await request('GET', '/api/admin/settings', { token: adminToken }))
    const provider = settings.find((item) => (item.setting_key || item.settingKey) === 'ai.provider')
    assert(provider, '未找到ai.provider设置')
    settingBackup = { settingKey: 'ai.provider', settingValue: String(provider.setting_value ?? provider.settingValue ?? '') }
    const changedResult = data(await request('PUT', '/api/admin/settings', { token: adminToken, body: {
      settings: [{ settingKey: 'ai.provider', settingValue: `E2E-PROVIDER-${runId}` }]
    } }))
    assert(Number(changedResult.updated) === 1, `系统设置更新数量异常: ${compact(changedResult)}`)
    const changed = data(await request('GET', '/api/admin/settings', { token: adminToken }))
      .find((item) => (item.setting_key || item.settingKey) === 'ai.provider')
    assert(String(changed.setting_value ?? changed.settingValue) === `E2E-PROVIDER-${runId}`, '系统设置修改未生效')
    data(await request('PUT', '/api/admin/settings', { token: adminToken, body: { settings: [settingBackup] } }))
    settingBackup = undefined
    return { settingKey: 'ai.provider', modifiedAndRestored: true }
  })

  await test('ADM-005A', '创建测试分类', async () => {
    const created = data(await request('POST', '/api/admin/categories', { token: adminToken, body: {
      name: `E2E分类-${runId}`, parentId: null, levelRequired: 1, sortOrder: 999
    } }))
    categoryId = Number(created.id)
    assert(categoryId > 0, `分类ID无效: ${compact(created)}`)
    return created
  })

  await test('ADM-005A-U', '修改测试分类并读取验证', async () => {
    const updated = data(await request('PUT', `/api/admin/categories/${categoryId}`, { token: adminToken, body: {
      name: `E2E分类已更新-${runId}`, parentId: null, levelRequired: 1, sortOrder: 998
    } }))
    const list = data(await request('GET', '/api/admin/categories', { token: adminToken }))
    const current = list.find((item) => Number(item.id) === categoryId)
    assert(current && String(current.name).includes('已更新'), `分类修改未生效: ${compact(updated)}`)
    return current
  })

  await test('ADM-005B', '创建测试课程', async () => {
    assert(categoryId, '分类创建失败')
    const created = data(await request('POST', '/api/admin/courses', { token: adminToken, body: {
      courseCode: `e2e-course-${runId}`, categoryId, title: `E2E课程-${runId}`, description: '自动化测试课程', difficulty: 1, totalExperience: 100, sortOrder: 999
    } }))
    courseId = Number(created.id)
    assert(courseId > 0, `课程ID无效: ${compact(created)}`)
    return created
  })

  await test('ADM-005B-U', '修改测试课程并读取验证', async () => {
    const updated = data(await request('PUT', `/api/admin/courses/${courseId}`, { token: adminToken, body: {
      categoryId, title: `E2E课程已更新-${runId}`, description: '自动化测试课程已更新', difficulty: 1, totalExperience: 101, sortOrder: 998
    } }))
    const current = data(await request('GET', `/api/learning/courses/${courseId}`))
    assert(String(current.title).includes('已更新') && Number(current.totalExperience) === 101, `课程修改未生效: ${compact(updated)}`)
    return current
  })

  await test('ADM-005C', '创建测试章节', async () => {
    assert(courseId, '课程创建失败')
    const created = data(await request('POST', '/api/admin/chapters', { token: adminToken, body: {
      chapterCode: `e2e-chapter-${runId}`, courseId, title: `E2E章节-${runId}`, description: '自动化测试章节', sortOrder: 1
    } }))
    chapterId = Number(created.id)
    assert(chapterId > 0, `章节ID无效: ${compact(created)}`)
    return created
  })

  await test('ADM-005C-U', '修改测试章节并读取验证', async () => {
    const updated = data(await request('PUT', `/api/admin/chapters/${chapterId}`, { token: adminToken, body: {
      courseId, title: `E2E章节已更新-${runId}`, description: '自动化测试章节已更新', sortOrder: 2
    } }))
    const current = data(await request('GET', `/api/learning/chapters/${chapterId}`))
    assert(String(current.title).includes('已更新'), `章节修改未生效: ${compact(updated)}`)
    return current
  })

  for (const [type, extra] of Object.entries({
    VIDEO: { fileName: 'e2e-video.mp4', experience: 11 },
    QUESTION: { questionStem: '2+2等于几？', optionA: '3', optionB: '4', optionC: '5', optionD: '6', correctAnswer: 'B', explanation: '2+2=4', experience: 7 },
    GAME: { fileName: '/games/e2e', experience: 13 },
    CODE: { fileName: 'e2e.py', experience: 17 },
    LAB: { fileName: 'e2e.ipynb', experience: 19 }
  })) {
    await test(`ADM-006-${type}`, `创建${type}配套资源`, async () => {
      assert(chapterId, '章节创建失败')
      const created = data(await request('POST', '/api/admin/resources', { token: adminToken, body: {
        chapterId, type, title: `E2E-${type}-${runId}`, difficulty: 1, sortOrder: Object.keys(resourceIds).length + 1, ...extra
      } }))
      resourceIds[type] = Number(created.id)
      assert(resourceIds[type] > 0, `资源ID无效: ${compact(created)}`)
      return created
    })
  }

  await test('ADM-006-U', '修改资源并通过类型接口读取验证', async () => {
    const id = resourceIds.VIDEO
    const updated = data(await request('PUT', `/api/admin/resources/${id}`, { token: adminToken, body: {
      chapterId, type: 'VIDEO', title: `E2E-VIDEO已更新-${runId}`, fileName: 'e2e-video-updated.mp4', difficulty: 1, experience: 11, sortOrder: 1
    } }))
    const video = data(await request('GET', `/api/learning/videos/${id}`))
    assert(String(video.title).includes('已更新'), `资源修改未生效: ${compact(updated)}`)
    for (const kind of ['videos', 'questions', 'games', 'codes', 'labs']) {
      const list = data(await request('GET', `/api/admin/${kind}`, { token: adminToken }))
      assert(Array.isArray(list), `${kind}类型接口未返回数组`)
    }
    return video
  })

  await test('GUEST-003', '课程详情按章节聚合五类配套资源', async () => {
    assert(courseId, '测试课程不存在')
    const course = data(await request('GET', `/api/learning/courses/${courseId}`))
    const types = course.chapters.flatMap((chapter) => chapter.resources.map((resource) => resource.type))
    for (const type of ['VIDEO', 'QUESTION', 'GAME', 'CODE', 'LAB']) assert(types.includes(type), `缺少${type}`)
    return types
  })

  await test('LEARN-009', '新建题目公开读取仍隐藏答案', async () => {
    const question = data(await request('GET', `/api/learning/questions/${resourceIds.QUESTION}`, { token: studentToken }))
    assert(question.correctAnswer == null, `泄露答案: ${question.correctAnswer}`)
    return question
  })

  await test('LEARN-006', '视频99%不发经验', async () => {
    const before = data(await request('GET', '/api/users/me', { token: studentToken }))
    const progress = data(await request('POST', `/api/learning/videos/${resourceIds.VIDEO}/progress`, {
      token: studentToken, body: { progressPercent: 99, currentSeconds: 99, durationSeconds: 100 }
    }))
    const after = data(await request('GET', '/api/users/me', { token: studentToken }))
    assert(Number(after.experience) === Number(before.experience), '99%时经验发生变化')
    assert(!progress.completed, '99%被标记完成')
    return progress
  })

  await test('LEARN-007/008', '视频100%完成且经验只奖励一次', async () => {
    const before = data(await request('GET', '/api/users/me', { token: studentToken }))
    const first = data(await request('POST', `/api/learning/videos/${resourceIds.VIDEO}/progress`, {
      token: studentToken, body: { progressPercent: 100, currentSeconds: 100, durationSeconds: 100 }
    }))
    const middle = data(await request('GET', '/api/users/me', { token: studentToken }))
    const second = data(await request('POST', `/api/learning/videos/${resourceIds.VIDEO}/progress`, {
      token: studentToken, body: { progressPercent: 100, currentSeconds: 100, durationSeconds: 100 }
    }))
    const after = data(await request('GET', '/api/users/me', { token: studentToken }))
    assert(Number(middle.experience) - Number(before.experience) === 11, '首次视频经验不是11')
    assert(Number(after.experience) === Number(middle.experience), '视频重复发经验')
    assert(Number(middle.level) === 99, `跨过临时阈值后未升级: ${compact(middle)}`)
    data(await request('DELETE', `/api/admin/levels/${temporaryLevelId}`, { token: adminToken }))
    temporaryLevelId = undefined
    const levels = data(await request('GET', '/api/admin/levels', { token: adminToken }))
    assert(!levels.some((item) => Number(item.level) === 99), '临时等级删除后仍存在')
    const afterRestore = data(await request('GET', '/api/users/me', { token: studentToken }))
    assert(Number(afterRestore.experience) === Number(after.experience), '等级变化消耗了累计经验')
    return { first, second, experience: after.experience, upgradedTo: 99, experienceConsumed: false, temporaryLevelDeleted: true }
  })

  await test('LEARN-013', '答题前AI解析应被限制', async () => {
    const response = await request('POST', `/api/learning/questions/${resourceIds.QUESTION}/ai-explanation`, { token: studentToken })
    assert(response.body?.code !== 0, '未答题即可获取AI解析')
    return response.body.message
  })

  await test('LEARN-011/012', '答错不扣经验且答后可取AI解析', async () => {
    const before = data(await request('GET', '/api/users/me', { token: studentToken }))
    const attempt = data(await request('POST', `/api/learning/questions/${resourceIds.QUESTION}/submit`, { token: studentToken, body: { answer: 'A' } }))
    const after = data(await request('GET', '/api/users/me', { token: studentToken }))
    assert(attempt.correct === false, '错误答案被判正确')
    assert(Number(after.experience) === Number(before.experience), '答错被扣除或增加经验')
    const explanation = data(await request('POST', `/api/learning/questions/${resourceIds.QUESTION}/ai-explanation`, { token: studentToken }))
    return { attempt, explanation }
  })

  await test('LEARN-010', '答对后发放一次题目经验', async () => {
    const before = data(await request('GET', '/api/users/me', { token: studentToken }))
    const attempt = data(await request('POST', `/api/learning/questions/${resourceIds.QUESTION}/submit`, { token: studentToken, body: { answer: 'B' } }))
    const after = data(await request('GET', '/api/users/me', { token: studentToken }))
    assert(attempt.correct === true, '正确答案被判错')
    assert(Number(after.experience) - Number(before.experience) === 7, '答对经验不是7')
    return attempt
  })

  await test('LEARN-014/015', '游戏低分不完成，高分完成且只奖励一次', async () => {
    const before = data(await request('GET', '/api/users/me', { token: studentToken }))
    const low = data(await request('POST', `/api/learning/games/${resourceIds.GAME}/complete`, { token: studentToken, body: { score: 59, durationSeconds: 30 } }))
    const afterLow = data(await request('GET', '/api/users/me', { token: studentToken }))
    assert(Number(afterLow.experience) === Number(before.experience), '低分游戏发放经验')
    const high = data(await request('POST', `/api/learning/games/${resourceIds.GAME}/complete`, { token: studentToken, body: { score: 80, durationSeconds: 20 } }))
    const middle = data(await request('GET', '/api/users/me', { token: studentToken }))
    await request('POST', `/api/learning/games/${resourceIds.GAME}/complete`, { token: studentToken, body: { score: 100, durationSeconds: 10 } })
    const after = data(await request('GET', '/api/users/me', { token: studentToken }))
    assert(Number(middle.experience) - Number(afterLow.experience) === 13, '高分游戏经验不是13')
    assert(Number(after.experience) === Number(middle.experience), '游戏重复发经验')
    return { low, high }
  })

  await test('LEARN-016', '代码资源经验只奖励一次', async () => {
    const before = data(await request('GET', '/api/users/me', { token: studentToken }))
    await request('POST', `/api/learning/codes/${resourceIds.CODE}/complete`, { token: studentToken })
    const middle = data(await request('GET', '/api/users/me', { token: studentToken }))
    await request('POST', `/api/learning/codes/${resourceIds.CODE}/complete`, { token: studentToken })
    const after = data(await request('GET', '/api/users/me', { token: studentToken }))
    assert(Number(middle.experience) - Number(before.experience) === 17, '代码经验不是17')
    assert(Number(after.experience) === Number(middle.experience), '代码重复发经验')
    return `experience=${after.experience}`
  })

  await test('LEARN-017', '实验可启动且完成经验只奖励一次', async () => {
    const launch = data(await request('POST', `/api/jupyter/labs/${resourceIds.LAB}/launch`, { token: studentToken }))
    const before = data(await request('GET', '/api/users/me', { token: studentToken }))
    await request('POST', `/api/jupyter/labs/${resourceIds.LAB}/complete`, { token: studentToken })
    const middle = data(await request('GET', '/api/users/me', { token: studentToken }))
    await request('POST', `/api/jupyter/labs/${resourceIds.LAB}/complete`, { token: studentToken })
    const after = data(await request('GET', '/api/users/me', { token: studentToken }))
    assert(Number(middle.experience) - Number(before.experience) === 19, '实验经验不是19')
    assert(Number(after.experience) === Number(middle.experience), '实验重复发经验')
    return launch
  })

  await test('LEARN-018/019', '学习进度、经验流水和错题记录可查询', async () => {
    const progress = data(await request('GET', '/api/users/me/progress', { token: studentToken }))
    const logs = data(await request('GET', '/api/users/me/experience-logs', { token: studentToken }))
    const wrong = data(await request('GET', '/api/users/me/question-attempts?wrongOnly=true', { token: studentToken }))
    assert(logs.length >= 5, `经验流水数量异常: ${logs.length}`)
    assert(wrong.length >= 1, '答错记录未进入错题本')
    return { progress, experienceLogCount: logs.length, wrongCount: wrong.length }
  })

  await test('LEARN-021', '排行榜按累计经验降序', async () => {
    const ranking = data(await request('GET', '/api/learning/ranking'))
    for (let i = 1; i < ranking.length; i++) {
      assert(Number(ranking[i - 1].experience) >= Number(ranking[i].experience), `第${i + 1}名经验高于前一名`)
    }
    return ranking.slice(0, 3)
  })

  await test('LEARN-022', '学生资料更新后可持久读取', async () => {
    const nickname = `已更新${runId.slice(-4)}`
    const updated = data(await request('PUT', '/api/users/me', { token: studentToken, body: { nickname, school: '测试学校', college: '测试学院' } }))
    const current = data(await request('GET', '/api/users/me', { token: studentToken }))
    assert(current.nickname === nickname && current.school === '测试学校', '资料刷新后不一致')
    return updated
  })

  await test('AUTH-024', 'QQ验证码可正常重置本人密码', async () => {
    const sent = data(await request('POST', '/api/auth/send-email-code', { body: { qq: testUser.qq, purpose: 'RESET_PASSWORD' } }))
    assert(/^\d{6}$/.test(String(sent.debugCode || '')), '未取得重置密码调试码')
    const nextPassword = 'Reset654321'
    data(await request('POST', '/api/auth/reset-password', { body: {
      account: testUser.phone, qq: testUser.qq, password: nextPassword, emailCode: String(sent.debugCode)
    } }))
    const oldLogin = await request('POST', '/api/auth/login', { body: { account: testUser.phone, password: currentStudentPassword } })
    assert(oldLogin.body?.code !== 0, '重置后旧密码仍可登录')
    const newLogin = data(await request('POST', '/api/auth/login', { body: { account: testUser.phone, password: nextPassword } }))
    assert(newLogin.user.id === studentId, '新密码登录用户错误')
    currentStudentPassword = nextPassword
    studentToken = newLogin.accessToken
    refreshToken = newLogin.refreshToken
    return { oldPasswordRejected: true, newPasswordAccepted: true }
  })

  let conversationId
  await test('AI-001/002', 'AI自由对话可创建、发送和读取历史', async () => {
    const conversation = data(await request('POST', '/api/ai/conversations', { token: studentToken, body: { title: `E2E对话-${runId}` } }))
    conversationId = Number(conversation.id)
    const sent = data(await request('POST', `/api/ai/conversations/${conversationId}/messages`, { token: studentToken, body: { content: '请用一句话解释线性回归' } }))
    const history = data(await request('GET', `/api/ai/conversations/${conversationId}/messages`, { token: studentToken }))
    assert(sent.length >= 2 && history.length >= 2, '对话消息不完整')
    return { conversationId, messageCount: history.length }
  })

  await test('AI-003', '其他学生不能读取当前用户AI会话', async () => {
    assert(conversationId, 'AI会话前置步骤失败')
    const seedLogin = data(await request('POST', '/api/auth/login', { body: { account: '13800000000', password: '123456' } }))
    const response = await request('GET', `/api/ai/conversations/${conversationId}/messages`, { token: seedLogin.accessToken })
    assert(response.body?.code !== 0 || [403, 404].includes(response.status), '其他用户读取到AI会话')
    return compact(response.body)
  })

  await test('AI-004', 'AI会话删除后不再出现在列表', async () => {
    data(await request('DELETE', `/api/ai/conversations/${conversationId}`, { token: studentToken }))
    const list = data(await request('GET', '/api/ai/conversations', { token: studentToken }))
    assert(!list.some((item) => Number(item.id) === conversationId), '已删除会话仍在列表')
    return `remaining=${list.length}`
  })

  let topicId
  await test('DISC-001/002', '讨论主题与回复闭环', async () => {
    const topic = data(await request('POST', '/api/discussions/topics', { token: studentToken, body: {
      courseId, title: `E2E讨论-${runId}`, content: '这是自动化测试主题'
    } }))
    topicId = Number(topic.id)
    data(await request('POST', `/api/discussions/topics/${topicId}/replies`, { token: studentToken, body: { content: '自动化测试回复' } }))
    const detail = data(await request('GET', `/api/discussions/topics/${topicId}`))
    assert(Array.isArray(detail.replies) && detail.replies.some((reply) => reply.content === '自动化测试回复'), '回复未保存')
    const forbiddenKeys = []
    const inspect = (value) => {
      if (!value || typeof value !== 'object') return
      for (const [key, child] of Object.entries(value)) {
        if (['phone', 'qq', 'password', 'passwordHash'].includes(key)) forbiddenKeys.push(key)
        inspect(child)
      }
    }
    inspect(detail)
    assert(forbiddenKeys.length === 0, `讨论公开数据包含隐私字段: ${forbiddenKeys.join(',')}`)
    return { topicId, replyCount: detail.replies.length }
  })

  await test('DISC-004', '空讨论内容应被拒绝', async () => {
    const response = await request('POST', '/api/discussions/topics', { token: studentToken, body: { courseId, title: '', content: '' } })
    assert(response.body?.code !== 0, '空标题和空正文被创建成功')
    return response.body.message
  })

  await test('ADM-011/012', '文件上传、信息、下载及学生越权', async () => {
    const form = new FormData()
    form.append('file', new Blob(['领域大模型E2E文件'], { type: 'text/plain' }), `e2e-${runId}.txt`)
    form.append('fileType', 'GENERAL')
    const uploaded = data(await request('POST', '/api/files/upload', { token: adminToken, body: form }))
    const fileId = Number(uploaded.id)
    assert(fileId > 0, '上传未返回文件ID')
    const info = data(await request('GET', `/api/files/${fileId}/info`, { token: adminToken }))
    const download = await request('GET', `/api/files/${fileId}/download`, { token: adminToken })
    const forbidden = await request('GET', `/api/files/${fileId}/info`, { token: studentToken })
    assert(download.status === 200 && String(download.body).includes('领域大模型'), '下载内容不一致')
    assert(forbidden.status === 403, `学生文件越权预期403，实际${forbidden.status}`)
    return { fileId, info, studentStatus: forbidden.status }
  })

  await test('ADM-013', 'AI调用统计与日志可读取', async () => {
    const summary = data(await request('GET', '/api/admin/ai/summary', { token: adminToken }))
    const logs = data(await request('GET', '/api/admin/ai/logs', { token: adminToken }))
    assert(summary && Array.isArray(logs), 'AI统计结构异常')
    return { summary, logCount: logs.length }
  })

  // 清理顺序：资源 -> 章节 -> 课程 -> 分类 -> 用户。
  for (const [type, id] of Object.entries(resourceIds).reverse()) {
    await test(`CLEAN-${type}`, `清理${type}测试资源`, async () => data(await request('DELETE', `/api/admin/resources/${id}`, { token: adminToken })))
  }
  if (chapterId) await test('CLEAN-CHAPTER', '清理测试章节', async () => data(await request('DELETE', `/api/admin/chapters/${chapterId}`, { token: adminToken })))
  if (courseId) await test('CLEAN-COURSE', '清理测试课程', async () => data(await request('DELETE', `/api/admin/courses/${courseId}`, { token: adminToken })))
  if (categoryId) await test('CLEAN-CATEGORY', '清理测试分类', async () => data(await request('DELETE', `/api/admin/categories/${categoryId}`, { token: adminToken })))

  await test('ADM-004', '管理员物理删除测试学生', async () => {
    assert(studentId, '测试学生未创建')
    const deleted = data(await request('DELETE', `/api/admin/users/${studentId}`, { token: adminToken }))
    const users = data(await request('GET', '/api/admin/users', { token: adminToken }))
    assert(!users.some((user) => Number(user.id) === Number(studentId)), '删除后用户仍存在')
    return deleted
  })

  await test('ADM-004B', '物理删除后的账号不能登录', async () => {
    const response = await request('POST', '/api/auth/login', { body: { account: testUser.phone, password: currentStudentPassword } })
    assert(response.body?.code !== 0, '已删除用户仍可登录')
    return response.body.message
  })
}

main().catch((error) => {
  results.push({ id: 'RUNNER', title: '脚本运行器', status: 'FAIL', durationMs: 0, actual: error.stack || error.message })
  process.stderr.write(`${error.stack || error.message}\n`)
}).finally(async () => {
  // 前置失败时也尽量回收测试数据。
  for (const id of Object.values(resourceIds).reverse()) await safeDelete(`/api/admin/resources/${id}`)
  if (chapterId) await safeDelete(`/api/admin/chapters/${chapterId}`)
  if (courseId) await safeDelete(`/api/admin/courses/${courseId}`)
  if (categoryId) await safeDelete(`/api/admin/categories/${categoryId}`)
  if (studentId) await safeDelete(`/api/admin/users/${studentId}`)
  if (temporaryLevelId) await safeDelete(`/api/admin/levels/${temporaryLevelId}`)
  if (rewardRuleBackup) {
    try { await request('PUT', `/api/admin/reward-rules/${rewardRuleBackup.id}`, { token: adminToken, body: rewardRuleBackup }) } catch (_) {}
  }
  if (settingBackup) {
    try { await request('PUT', '/api/admin/settings', { token: adminToken, body: { settings: [settingBackup] } }) } catch (_) {}
  }

  const summary = {
    runId,
    startedTarget: BASE,
    generatedAt: new Date().toISOString(),
    total: results.length,
    passed: results.filter((item) => item.status === 'PASS').length,
    failed: results.filter((item) => item.status === 'FAIL').length,
    testUser: { ...testUser, password: '[REDACTED]' },
    results
  }
  const output = path.join(evidenceDir, `api-results-${runId}.json`)
  fs.writeFileSync(output, JSON.stringify(summary, null, 2), 'utf8')
  fs.writeFileSync(path.join(evidenceDir, 'api-results-latest.json'), JSON.stringify(summary, null, 2), 'utf8')
  process.stdout.write(`RESULT ${output}\nPASS=${summary.passed} FAIL=${summary.failed}\n`)
  process.exitCode = summary.failed ? 1 : 0
})
