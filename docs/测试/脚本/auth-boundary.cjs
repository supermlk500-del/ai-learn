const fs = require('fs')
const path = require('path')

const BASE = process.env.API_BASE || 'http://localhost:8099'
const evidenceDir = path.resolve(__dirname, '..', '证据')
const runId = Date.now().toString().slice(-7)
const results = []
const userIds = []
let adminToken = ''

async function request(method, url, body, token) {
  const response = await fetch(`${BASE}${url}`, {
    method,
    headers: { ...(body !== undefined ? { 'Content-Type': 'application/json' } : {}), ...(token ? { Authorization: `Bearer ${token}` } : {}) },
    body: body === undefined ? undefined : JSON.stringify(body)
  })
  return { status: response.status, body: await response.json().catch(() => ({})) }
}

function data(response) {
  if (response.body?.code !== 0) throw new Error(JSON.stringify(response.body))
  return response.body.data
}

async function code(qq) {
  return String(data(await request('POST', '/api/auth/send-email-code', { qq, purpose: 'REGISTER' })).debugCode)
}

async function test(id, title, fn) {
  try {
    const actual = await fn()
    results.push({ id, title, status: 'PASS', actual })
    console.log(`PASS ${id} ${title}`)
  } catch (error) {
    results.push({ id, title, status: 'FAIL', actual: error.message })
    console.log(`FAIL ${id} ${title}: ${error.message}`)
  }
}

(async () => {
  adminToken = data(await request('POST', '/api/auth/login', { account: 'admin', password: 'admin' })).accessToken

  await test('AUTH-009', '注册密码少于6位被后端拒绝', async () => {
    const qq = `91${runId}`
    const response = await request('POST', '/api/auth/register', {
      nickname: '短注册密码', phone: `1310${runId}`, qq, password: '12345', emailCode: await code(qq)
    })
    if (response.body?.code === 0) throw new Error('5位密码注册成功')
    return response.body.message
  })

  await test('AUTH-011', '错误验证码被拒绝', async () => {
    const qq = `92${runId}`
    const correct = await code(qq)
    const wrong = correct === '000000' ? '000001' : '000000'
    const response = await request('POST', '/api/auth/register', {
      nickname: '错误验证码', phone: `1320${runId}`, qq, password: '123456', emailCode: wrong
    })
    if (response.body?.code === 0) throw new Error('错误验证码注册成功')
    return response.body.message
  })

  await test('AUTH-013', '重复手机号被拒绝', async () => {
    const phone = `1330${runId}`
    const qq1 = `93${runId}`
    const first = data(await request('POST', '/api/auth/register', {
      nickname: '手机号账户A', phone, qq: qq1, password: '123456', emailCode: await code(qq1)
    }))
    userIds.push(first.user.id)
    const qq2 = `94${runId}`
    const response = await request('POST', '/api/auth/register', {
      nickname: '手机号账户B', phone, qq: qq2, password: '123456', emailCode: await code(qq2)
    })
    if (response.body?.code === 0) {
      userIds.push(response.body.data.user.id)
      throw new Error('重复手机号注册成功')
    }
    return response.body.message
  })

  await test('AUTH-014', '并发注册仍拒绝重复QQ', async () => {
    const qq = `95${runId}`
    const emailCode = await code(qq)
    const payload = (suffix) => ({ nickname: `并发QQ${suffix}`, phone: `150${suffix}${runId}`, qq, password: '123456', emailCode })
    const responses = await Promise.all([
      request('POST', '/api/auth/register', payload('1')),
      request('POST', '/api/auth/register', payload('2'))
    ])
    const successes = responses.filter((item) => item.body?.code === 0)
    successes.forEach((item) => userIds.push(item.body.data.user.id))
    if (successes.length !== 1) throw new Error(`并发注册成功数量应为1，实际${successes.length}`)
    return responses.map((item) => ({ status: item.status, code: item.body?.code, message: item.body?.message }))
  })

  await test('AUTH-016', '同QQ一分钟内重复发送验证码被限流', async () => {
    const qq = `96${runId}`
    await code(qq)
    const second = await request('POST', '/api/auth/send-email-code', { qq, purpose: 'REGISTER' })
    if (second.body?.code === 0) throw new Error('一分钟内重复发送成功')
    return second.body.message
  })

  await test('NFR-007', '伪造JWT不能访问受限接口', async () => {
    const response = await request('GET', '/api/users/me', undefined, 'not-a-valid-jwt')
    if (![401, 403].includes(response.status)) throw new Error(`预期401/403，实际${response.status}`)
    return `HTTP ${response.status}`
  })
})().catch((error) => {
  results.push({ id: 'RUNNER', title: '边界脚本', status: 'FAIL', actual: error.stack || error.message })
}).finally(async () => {
  for (const id of userIds.reverse()) {
    try { await request('DELETE', `/api/admin/users/${id}`, undefined, adminToken) } catch (_) {}
  }
  const report = {
    generatedAt: new Date().toISOString(), target: BASE,
    total: results.length,
    passed: results.filter((item) => item.status === 'PASS').length,
    failed: results.filter((item) => item.status === 'FAIL').length,
    results
  }
  const suffix = BASE.includes('8100') ? 'mysql' : 'h2'
  fs.writeFileSync(path.join(evidenceDir, `auth-boundary-${suffix}.json`), JSON.stringify(report, null, 2), 'utf8')
  console.log(`PASS=${report.passed} FAIL=${report.failed}`)
  if (report.failed) process.exitCode = 1
})
