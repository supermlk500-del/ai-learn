const fs = require('fs')
const path = require('path')

const BASE = process.env.API_BASE || 'http://localhost:8099'
const evidenceDir = path.resolve(__dirname, '..', '证据')
const runId = Date.now().toString().slice(-8)
let token = ''
let categoryId
let courseId
let chapterId
let resourceId

async function request(method, url, body) {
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

(async () => {
  token = data(await request('POST', '/api/auth/login', { account: 'admin', password: 'admin' })).accessToken
  categoryId = Number(data(await request('POST', '/api/admin/categories', { name: `CASCADE-${runId}`, levelRequired: 1, sortOrder: 999 })).id)
  courseId = Number(data(await request('POST', '/api/admin/courses', { courseCode: `cascade-course-${runId}`, categoryId, title: `CASCADE-${runId}`, description: '级联删除测试', difficulty: 1, totalExperience: 1, sortOrder: 999 })).id)
  chapterId = Number(data(await request('POST', '/api/admin/chapters', { chapterCode: `cascade-chapter-${runId}`, courseId, title: `CASCADE-${runId}`, description: '级联删除测试', sortOrder: 1 })).id)
  resourceId = Number(data(await request('POST', '/api/admin/resources', { chapterId, type: 'CODE', title: `CASCADE-${runId}`, fileName: 'cascade.py', difficulty: 1, experience: 1, sortOrder: 1 })).id)
  data(await request('DELETE', `/api/admin/categories/${categoryId}`))

  const categories = data(await request('GET', '/api/admin/categories'))
  const courses = data(await request('GET', '/api/admin/courses'))
  const chapters = data(await request('GET', '/api/admin/chapters'))
  const resources = data(await request('GET', '/api/admin/resources'))
  const result = {
    generatedAt: new Date().toISOString(), target: BASE, status: 'PASS',
    deleted: { categoryId, courseId, chapterId, resourceId },
    remaining: {
      category: categories.some((item) => Number(item.id) === categoryId),
      course: courses.some((item) => Number(item.id) === courseId),
      chapter: chapters.some((item) => Number(item.id) === chapterId),
      resource: resources.some((item) => Number(item.id) === resourceId)
    }
  }
  if (Object.values(result.remaining).some(Boolean)) throw new Error(`级联删除留下孤儿数据: ${JSON.stringify(result)}`)
  const suffix = BASE.includes('8100') ? 'mysql' : 'h2'
  fs.writeFileSync(path.join(evidenceDir, `admin-cascade-${suffix}.json`), JSON.stringify(result, null, 2), 'utf8')
  console.log(JSON.stringify(result, null, 2))
})().catch(async (error) => {
  // 逆序兜底，避免失败场景污染测试库。
  if (resourceId) await request('DELETE', `/api/admin/resources/${resourceId}`).catch(() => {})
  if (chapterId) await request('DELETE', `/api/admin/chapters/${chapterId}`).catch(() => {})
  if (courseId) await request('DELETE', `/api/admin/courses/${courseId}`).catch(() => {})
  if (categoryId) await request('DELETE', `/api/admin/categories/${categoryId}`).catch(() => {})
  console.error(error.stack || error.message)
  process.exitCode = 1
})
