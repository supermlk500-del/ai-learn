<template>
  <main class="classic-auth-page" :class="{ 'register-auth-page': pageType === 'register' }">
    <button class="classic-auth-back" type="button" @click="router.push('/')">
      <ArrowLeftOutlined /> 返回官网
    </button>

    <section class="classic-auth-card" :class="{ 'is-register': pageType === 'register', 'is-admin': isAdmin }">
      <aside class="classic-auth-intro">
        <div class="classic-auth-brand">
          <img v-if="pageType !== 'register'" src="/images/logo.png" alt="领域大模型" />
          <span>{{ isAdmin ? '管理中心' : '领域大模型' }}</span>
        </div>
        <h1>{{ storyTitle }}</h1>
        <p>{{ storyDescription }}</p>

        <div class="classic-auth-features">
          <div v-for="feature in introFeatures" :key="feature.title">
            <strong>{{ feature.title }}</strong>
            <span>{{ feature.description }}</span>
          </div>
        </div>
      </aside>

      <section class="classic-auth-form-panel">
        <header class="classic-auth-heading">
          <h2>{{ formTitle }}</h2>
          <p>{{ formSubtitle }}</p>
        </header>

        <a-form v-if="pageType === 'login' && !resetMode" class="classic-login-form" layout="vertical" :model="loginForm" @finish="login">
          <a-form-item :label="isAdmin ? '管理员账号' : '手机号 / QQ 号'" name="account" :rules="[{ required: true, message: '请输入账号' }]">
            <a-input v-model:value="loginForm.account" size="large" :placeholder="isAdmin ? '请输入管理员账号' : '请输入手机号或 QQ 号'" autocomplete="username" />
          </a-form-item>
          <a-form-item label="密码" name="password" :rules="[{ required: true, message: '请输入密码' }]">
            <a-input-password v-model:value="loginForm.password" size="large" placeholder="请输入密码" autocomplete="current-password" />
          </a-form-item>

          <div v-if="!isAdmin" class="classic-auth-links">
            <button type="button" @click="resetMode = true">忘记密码？</button>
            <button type="button" @click="router.push('/register')">创建账号</button>
          </div>

          <div class="classic-login-actions" :class="{ single: isAdmin }">
            <a-button type="primary" size="large" html-type="submit" :loading="submitting">
              {{ isAdmin ? '进入管理后台' : '登录' }}
            </a-button>
            <a-button v-if="!isAdmin" size="large" @click="router.push('/register')">注册</a-button>
          </div>
        </a-form>

        <a-form v-else-if="pageType === 'register'" class="classic-register-form" :model="registerForm" @finish="register">
          <a-form-item name="nickname" :rules="[{ required: true, message: '请输入昵称' }]">
            <a-input v-model:value="registerForm.nickname" size="large" placeholder="昵称" aria-label="昵称" />
          </a-form-item>
          <a-form-item name="phone" :rules="[{ required: true, message: '请输入手机号' }]">
            <a-input v-model:value="registerForm.phone" size="large" placeholder="手机号" aria-label="手机号" />
          </a-form-item>
          <a-form-item name="qq" :rules="[{ required: true, message: '请输入 QQ 号' }]">
            <div class="classic-qq-code-row">
              <a-input v-model:value="registerForm.qq" size="large" placeholder="QQ 号" aria-label="QQ 号" />
              <a-button class="classic-inline-code-button" size="large" :loading="sendingCode" @click="sendRegisterCode">发送验证码</a-button>
            </div>
          </a-form-item>
          <a-form-item name="school">
            <a-input v-model:value="registerForm.school" size="large" placeholder="学校（选填）" aria-label="学校" />
          </a-form-item>
          <a-form-item name="college">
            <a-input v-model:value="registerForm.college" size="large" placeholder="学院（选填）" aria-label="学院" />
          </a-form-item>
          <a-form-item name="password" :rules="[{ required: true, min: 6, message: '密码至少 6 位' }]">
            <a-input-password v-model:value="registerForm.password" size="large" placeholder="密码" autocomplete="new-password" aria-label="密码" />
          </a-form-item>
          <a-form-item name="emailCode" :rules="[{ required: true, message: '请输入验证码' }]">
            <a-input v-model:value="registerForm.emailCode" size="large" placeholder="验证码" aria-label="验证码" />
          </a-form-item>
          <a-alert v-if="debugCode" class="mb16" type="success" show-icon :message="`本地调试验证码：${debugCode}`" />
          <a-button class="classic-register-submit" type="primary" size="large" html-type="submit" :loading="submitting">注册</a-button>
          <div class="classic-register-guest">
            <p>先看看平台内容</p>
            <a-button block size="large" @click="enterGuestMode">访客模式</a-button>
          </div>
          <p class="classic-auth-switch">已有账号？<button type="button" @click="router.push('/login')">立即登录</button></p>
        </a-form>

        <a-form v-else class="classic-reset-form" layout="vertical" :model="resetForm" @finish="resetPassword">
          <a-form-item label="登录账号" name="account" :rules="[{ required: true, message: '请输入账号' }]">
            <a-input v-model:value="resetForm.account" size="large" placeholder="手机号或 QQ 号" />
          </a-form-item>
          <a-form-item label="QQ 号" name="qq" :rules="[{ required: true, message: '请输入 QQ 号' }]">
            <a-input v-model:value="resetForm.qq" size="large" placeholder="用于接收邮箱验证码" />
          </a-form-item>
          <a-form-item label="新密码" name="password" :rules="[{ required: true, min: 6, message: '密码至少 6 位' }]">
            <a-input-password v-model:value="resetForm.password" size="large" autocomplete="new-password" />
          </a-form-item>
          <a-button class="classic-code-button" size="large" :loading="sendingCode" @click="sendResetCode">发送 QQ 邮箱验证码</a-button>
          <a-form-item name="emailCode" :rules="[{ required: true, message: '请输入验证码' }]">
            <a-input v-model:value="resetForm.emailCode" size="large" placeholder="验证码" aria-label="验证码" />
          </a-form-item>
          <a-alert v-if="debugCode" class="mb16" type="success" show-icon :message="`本地调试验证码：${debugCode}`" />
          <a-button class="classic-register-submit" type="primary" size="large" html-type="submit" :loading="submitting">重置密码</a-button>
          <p class="classic-auth-switch"><button type="button" @click="resetMode = false">返回登录</button></p>
        </a-form>

        <div v-if="!isAdmin && pageType === 'login' && !resetMode" class="classic-guest-entry">
          <span>快速体验平台</span>
          <a-button block size="large" @click="enterGuestMode">访客模式</a-button>
        </div>
        <p v-if="isAdmin" class="classic-admin-tip"><SafetyCertificateOutlined /> 仅授权管理员可进入</p>
      </section>
    </section>

    <footer class="classic-auth-footer">
      <img src="/images/beian-icon.png" alt="备案图标" />
      <a href="https://beian.miit.gov.cn/" target="_blank" rel="noreferrer">京ICP备2026015161号</a>
      <span>|</span>
      <span>京公网安备11011502039728号</span>
    </footer>
  </main>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import {
  ArrowLeftOutlined,
  SafetyCertificateOutlined
} from '@ant-design/icons-vue'
import { apiPost } from '../api'
import { clearAuthSession, saveAuthSession } from '../authStorage'

const props = defineProps<{
  pageType: 'login' | 'register'
  accountType: 'student' | 'admin'
}>()

const router = useRouter()
const submitting = ref(false)
const sendingCode = ref(false)
const resetMode = ref(false)
const debugCode = ref('')
const isAdmin = computed(() => props.accountType === 'admin')
const formTitle = computed(() => {
  if (resetMode.value) return '重置密码'
  if (isAdmin.value) return '管理员登录'
  return props.pageType === 'register' ? '创建账号' : '账号登录'
})
const formSubtitle = computed(() => {
  if (resetMode.value) return '通过 QQ 邮箱验证码设置新密码'
  if (isAdmin.value) return '登录后进入平台运营与内容管理中心'
  return props.pageType === 'register' ? '注册并开启你的学习旅程' : '使用手机号或 QQ 号登录'
})
const storyTitle = computed(() => {
  if (isAdmin.value) return '欢迎回来，继续管理领域大模型平台'
  return props.pageType === 'register' ? '创建学习账号，进入AI成长路径' : '欢迎回来，继续你的 AI 学习之旅'
})
const storyDescription = computed(() => {
  if (isAdmin.value) return '集中维护课程资源、学习数据与平台运行配置。'
  return props.pageType === 'register'
    ? '注册后即可访问课程资源、答题测评与项目实践，建立个人学习档案。'
    : '统一账号后可继续访问课程、实验与学习进度，体验 AI 即时反馈。'
})
const introFeatures = computed(() => {
  if (isAdmin.value) {
    return [
      { title: '内容统一管理', description: '维护课程、章节和配套学习资源。' },
      { title: '学习数据洞察', description: '查看用户成长、进度与平台状态。' }
    ]
  }
  if (props.pageType === 'register') {
    return [
      { title: '课程与实验同步', description: '统一记录你的学习进度与能力等级。' },
      { title: '项目驱动实践', description: '完成真实业务任务并沉淀作品集。' }
    ]
  }
  return [
    { title: '学习进度同步', description: '跨课程、实验与项目保持连贯体验。' },
    { title: 'AI 辅助学习', description: '答题与实验过程获得即时分析建议。' }
  ]
})

const loginForm = reactive({ account: '', password: '' })
const registerForm = reactive({ nickname: '', phone: '', qq: '', school: '', college: '', password: '', emailCode: '' })
const resetForm = reactive({ account: '', qq: '', password: '', emailCode: '' })

async function login() {
  submitting.value = true
  try {
    const result: any = await apiPost('/api/auth/login', loginForm)
    if (isAdmin.value && result.user?.role !== 'ADMIN') {
      throw new Error('该账号没有管理员权限')
    }
    saveSession(result)
    message.success('登录成功')
    await router.replace(result.user?.role === 'ADMIN' ? '/admin' : '/learn')
  } catch (error: any) {
    message.error(error?.message || '登录失败，请检查账号和密码')
  } finally {
    submitting.value = false
  }
}

async function sendRegisterCode() {
  await sendCode(registerForm.qq, 'REGISTER')
}

async function sendResetCode() {
  await sendCode(resetForm.qq, 'RESET_PASSWORD')
}

async function sendCode(qq: string, purpose: string) {
  if (!qq.trim()) {
    message.warning('请先填写 QQ 号')
    return
  }
  sendingCode.value = true
  try {
    const result: any = await apiPost('/api/auth/send-email-code', { qq, purpose })
    debugCode.value = result.debugCode || ''
    message.success(`验证码已发送到 ${result.target}`)
  } catch (error: any) {
    message.error(error?.message || '验证码发送失败')
  } finally {
    sendingCode.value = false
  }
}

async function register() {
  submitting.value = true
  try {
    const result: any = await apiPost('/api/auth/register', registerForm)
    saveSession(result)
    message.success('注册成功，欢迎开始学习')
    await router.replace('/learn')
  } catch (error: any) {
    message.error(error?.message || '注册失败，请检查填写内容')
  } finally {
    submitting.value = false
  }
}

async function resetPassword() {
  submitting.value = true
  try {
    await apiPost('/api/auth/reset-password', resetForm)
    message.success('密码已重置，请使用新密码登录')
    resetMode.value = false
    debugCode.value = ''
  } catch (error: any) {
    message.error(error?.message || '密码重置失败')
  } finally {
    submitting.value = false
  }
}

function saveSession(result: any) {
  saveAuthSession(isAdmin.value ? 'admin' : 'student', result)
}

function enterGuestMode() {
  clearAuthSession('student')
  void router.push('/learn')
}
</script>
