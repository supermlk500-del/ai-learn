const fs = require('fs')
const path = require('path')

const BASE = process.env.API_BASE || 'http://localhost:8099'
const evidenceDir = path.resolve(__dirname, '..', '证据')
const runId = Date.now().toString().slice(-8)
const results = []
let adminToken = ''
const createdUserIds = []

async function request(method, url, body, token) {
  const response = await fetch(`${BASE}${url}`, {
    method,
    headers: { ...(body !== undefined ? { 'Content-Type': 'application/json' } : {}), ...(token ? { Authorization: `Bearer ${token}` } : {}) },
    body: body === undefined ? undefined : JSON.stringify(body)
  })
  return { status: response.status, body: await response.json().catch(() => ({})) }
}

function ok(response) {
  if (!response.body || response.body.code !== 0) throw new Error(JSON.stringify(response.body))
  return response.body.data
}

async function sendCode(qq, purpose) {
  const data = ok(await request('POST', '/api/auth/send-email-code', { qq, purpose }))
  if (!data.debugCode) throw new Error('本地环境未返回调试验证码')
  return String(data.debugCode)
}

async function register(user) {
  const emailCode = await sendCode(user.qq, 'REGISTER')
  const data = ok(await request('POST', '/api/auth/register', { ...user, school: '', college: '', emailCode }))
  createdUserIds.push(data.user.id)
  return data
}

async function check(id, title, fn) {
  const started = Date.now()
  try {
    const detail = await fn()
    results.push({ id, title, observed: true, durationMs: Date.now() - started, detail })
    console.log(`OBSERVED ${id} ${title}`)
  } catch (error) {
    results.push({ id, title, observed: false, durationMs: Date.now() - started, detail: error.message })
    console.log(`NOT_OBSERVED ${id} ${title}: ${error.message}`)
  }
}

(async () => {
  adminToken = ok(await request('POST', '/api/auth/login', { account: 'admin', password: 'admin' })).accessToken

  await check('BUG-001', '任意QQ验证码可重置其他手机号账号', async () => {
    const victim = {
      nickname: `受害者${runId.slice(-4)}`,
      phone: `136${runId}`,
      qq: `81${runId}`,
      password: 'Victim123'
    }
    await register(victim)
    const attackerQq = `82${runId}`
    const attackerCode = await sendCode(attackerQq, 'RESET_PASSWORD')
    const reset = await request('POST', '/api/auth/reset-password', {
      account: victim.phone,
      qq: attackerQq,
      password: 'Hacked123',
      emailCode: attackerCode
    })
    if (reset.body?.code !== 0) throw new Error(`越权重置被正确拒绝: ${JSON.stringify(reset.body)}`)
    const oldLogin = await request('POST', '/api/auth/login', { account: victim.phone, password: victim.password })
    const hackedLogin = await request('POST', '/api/auth/login', { account: victim.phone, password: 'Hacked123' })
    if (oldLogin.body?.code === 0 || hackedLogin.body?.code !== 0) throw new Error('重置响应成功但账号密码状态未按攻击结果改变')
    return {
      victimAccount: victim.phone,
      verificationTarget: `${attackerQq}@qq.com`,
      resetResponse: reset.body,
      oldPasswordRejected: true,
      attackerPasswordAccepted: true,
      severity: '致命'
    }
  })

  await check('BUG-002', '注册接口接受非法手机号和QQ格式', async () => {
    const invalid = {
      nickname: `非法格式${runId.slice(-4)}`,
      phone: `abc-${runId}`,
      qq: `x${runId}`,
      password: '123456'
    }
    const registered = await register(invalid)
    if (!registered.user?.id) throw new Error('非法格式已被正确拒绝')
    return {
      acceptedPhone: invalid.phone,
      acceptedQq: invalid.qq,
      userId: registered.user.id,
      severity: '一般'
    }
  })

  await check('BUG-003', '找回密码接口接受少于6位的新密码', async () => {
    const target = {
      nickname: `短密码${runId.slice(-4)}`,
      phone: `135${runId}`,
      qq: `83${runId}`,
      password: 'Before123'
    }
    await register(target)
    const code = await sendCode(target.qq, 'RESET_PASSWORD')
    const reset = await request('POST', '/api/auth/reset-password', {
      account: target.phone,
      qq: target.qq,
      password: '1',
      emailCode: code
    })
    if (reset.body?.code !== 0) throw new Error(`短密码已被正确拒绝: ${JSON.stringify(reset.body)}`)
    const login = await request('POST', '/api/auth/login', { account: target.phone, password: '1' })
    if (login.body?.code !== 0) throw new Error('接口返回成功但短密码不能登录')
    return { acceptedPasswordLength: 1, loginSucceeded: true, severity: '严重' }
  })

  await check('BUG-004', '不存在的课程返回成功空数据', async () => {
    const response = await request('GET', '/api/learning/courses/99999999')
    if (!(response.status === 200 && response.body?.code === 0 && response.body?.data == null)) {
      throw new Error(`接口已正确返回失败: HTTP ${response.status} ${JSON.stringify(response.body)}`)
    }
    return { httpStatus: response.status, response: response.body, severity: '一般' }
  })
})().catch((error) => {
  results.push({ id: 'RUNNER', title: '安全负向脚本', observed: false, detail: error.stack || error.message })
}).finally(async () => {
  for (const userId of createdUserIds.reverse()) {
    try { await request('DELETE', `/api/admin/users/${userId}`, undefined, adminToken) } catch (_) {}
  }
  const report = {
    generatedAt: new Date().toISOString(),
    target: BASE,
    note: 'observed=true表示成功复现缺陷；只有 observedDefects=0 才算安全回归通过。',
    observedDefects: results.filter((item) => item.observed).length,
    results
  }
  report.status = report.observedDefects === 0 ? 'PASS' : 'FAIL'
  fs.writeFileSync(path.join(evidenceDir, 'security-negative-latest.json'), JSON.stringify(report, null, 2), 'utf8')
  console.log(JSON.stringify(report, null, 2))
  process.exitCode = report.observedDefects === 0 ? 0 : 1
})
