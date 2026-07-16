<template>
  <div ref="pageRoot" class="legacy-home">
    <div class="bg-blobs">
      <div class="blob blob-1"></div>
      <div class="blob blob-2"></div>
      <div class="blob blob-3"></div>
      <div class="blob blob-4"></div>
    </div>
    <header class="home-nav">
      <div class="home-nav-inner">
        <router-link class="home-brand" to="/" aria-label="领域大模型网站首页">
          <span class="home-brand-icon">
            <img src="/images/logo.png" alt="领域大模型 Logo" />
          </span>
          <span class="home-brand-text">
            <strong>领域大模型</strong>
            <small>AiBeginClass</small>
          </span>
        </router-link>

        <nav class="home-nav-links" aria-label="主页导航">
          <a href="#home" @click="closeMobileMenu">首页</a>
          <a href="#products" @click="closeMobileMenu">产品</a>
          <a href="#services" @click="closeMobileMenu">解决方案</a>
          <a href="#news" @click="closeMobileMenu">数据动态</a>
          <button type="button" @click="openAboutVideo">关于我们</button>
          <a href="mailto:support@ai-learning.com">加入我们</a>
        </nav>

        <div class="home-nav-actions">
          <router-link class="home-btn home-btn-secondary" to="/login">登录</router-link>
          <router-link class="home-btn home-btn-primary" to="/register">注册</router-link>
          <button class="home-btn home-btn-guest" type="button" @click="enterGuestMode">访客模式</button>
          <button
            class="home-menu-button"
            type="button"
            :aria-expanded="mobileMenuOpen"
            aria-controls="home-mobile-menu"
            :aria-label="mobileMenuOpen ? '关闭导航菜单' : '打开导航菜单'"
            @click="mobileMenuOpen = !mobileMenuOpen"
          >
            <CloseOutlined v-if="mobileMenuOpen" />
            <MenuOutlined v-else />
          </button>
        </div>
      </div>

      <div id="home-mobile-menu" class="home-mobile-menu" :class="{ open: mobileMenuOpen }">
        <a href="#home" @click="closeMobileMenu">首页</a>
        <a href="#products" @click="closeMobileMenu">产品</a>
        <a href="#services" @click="closeMobileMenu">解决方案</a>
        <a href="#news" @click="closeMobileMenu">数据动态</a>
        <button type="button" @click="openAboutVideo">关于我们</button>
        <router-link to="/login" @click="closeMobileMenu">登录</router-link>
        <router-link to="/register" @click="closeMobileMenu">注册</router-link>
        <button type="button" @click="enterGuestMode">访客模式</button>
      </div>
    </header>

    <main>
      <div class="home-container">
        <section id="home" class="home-hero">
          <div class="home-hero-copy">
            <span class="home-hero-badge">精选</span>
            <h1>领域大模型</h1>
            <p>人工智能通识课AI辅助教学与虚拟仿真实验平台</p>
            <div class="home-hero-actions">
              <button class="home-btn home-btn-primary" type="button" @click="scrollToSection('products')">深入了解</button>
              <button class="home-btn home-btn-secondary" type="button" @click="enterLearningPlatform">查看资源</button>
            </div>
          </div>

          <div class="home-hero-visual" aria-label="AI 模型训练代码示例">
            <div class="home-code-shell">
              <div class="home-code-header">
                <span class="home-code-dot red"></span>
                <span class="home-code-dot yellow"></span>
                <span class="home-code-dot green"></span>
                <span class="home-code-title">lab_session.py</span>
              </div>
              <pre class="home-code-body"><code><span class="home-code-accent">from</span> sklearn.ensemble <span class="home-code-accent">import</span> RandomForestClassifier

X_train, X_test, y_train, y_test = split_dataset(data)

model = RandomForestClassifier(n_estimators=<span class="home-code-string">120</span>)
model.fit(X_train, y_train)

metrics = evaluate(model, X_test, y_test)
<span class="home-code-comment"># AI反馈：准确率提升 18%</span></code></pre>
            </div>
          </div>
        </section>

        </div>

      <section id="features" class="home-container home-bento-section">
        <h2 class="section-title text-center">平台核心能力</h2>
        <div class="home-bento-grid">
          <!-- Main Feature (Span 2x2) -->
          <article class="glass-card bento-item bento-feature-main" v-reveal>
            <div class="bento-content">
              <span class="bento-tag">核心</span>
              <h2>云端学习平台</h2>
              <p>整合课程、题库与实验，统一学习入口，提供一站式AI学习体验。</p>
            </div>
            <div class="bento-visual">
              <div class="mockup-window">
                <div class="mockup-header"><i></i><i></i><i></i></div>
                <div class="mockup-body">
                  <div class="skeleton-line w-3/4"></div>
                  <div class="skeleton-line w-1/2"></div>
                  <div class="skeleton-box"></div>
                </div>
              </div>
            </div>
          </article>
          
          <!-- Secondary Feature 1 (Span 2x1) -->
          <article class="glass-card bento-item bento-feature-wide bento-bg-gradient-1" v-reveal>
            <div class="bento-content">
              <h2>实训项目矩阵</h2>
              <p>真实业务场景驱动AI实践能力提升，涵盖CV、NLP、推荐系统等领域。</p>
            </div>
          </article>
          
          <!-- Secondary Feature 2 (Span 2x1) -->
          <article class="glass-card bento-item bento-feature-wide bento-bg-gradient-2" v-reveal>
            <div class="bento-content">
              <h2>AI应用支持</h2>
              <p>内置工具链，快速完成模型部署与评估，加速从理论到落地的闭环。</p>
            </div>
          </article>
          
          <!-- Service 1 (Span 1x1) -->
          <article class="glass-card bento-item bento-service" v-reveal>
            <div class="bento-icon">01</div>
            <h3>云数据平台</h3>
            <p>提供稳定的数据处理与训练环境。</p>
          </article>
          
          <!-- Service 2 (Span 1x1) -->
          <article class="glass-card bento-item bento-service" v-reveal>
            <div class="bento-icon">02</div>
            <h3>智能实践</h3>
            <p>模型训练、AI解析、项目评估全覆盖。</p>
          </article>
          
          <!-- Service 3 (Span 2x1) -->
          <article class="glass-card bento-item bento-service-wide" v-reveal>
            <div class="bento-content">
              <div class="bento-icon">03</div>
              <div>
                <h3>行业应用方案</h3>
                <p>面向企业与教学场景的落地，连接产业与课堂。</p>
              </div>
            </div>
          </article>
        </div>
      </section>


      
      <section id="news" class="home-container home-news-section">
        <h2 class="section-title">平台动态</h2>
        <div class="home-news-bento">
          <article class="glass-card home-news-featured" v-reveal>
            <span class="home-section-kicker">最新发布</span>
            <h2>数据新动态</h2>
            <p>了解平台最新课程与产品迭代。我们持续优化学习体验，为您提供更优质的内容。</p>
            <button class="home-btn home-btn-primary mt-auto" style="width: fit-content; margin-top: 20px;">查看全部</button>
          </article>
          
          <div class="home-news-list">
            <article class="glass-card home-news-item" v-reveal>
              <div class="news-date">
                <span class="news-day">20</span>
                <span class="news-month">03 / 2026</span>
              </div>
              <div class="news-content">
                <h3>AI课程更新与实训发布</h3>
                <p>全新深度学习实战课程上线</p>
              </div>
            </article>
            <article class="glass-card home-news-item" v-reveal>
              <div class="news-date">
                <span class="news-day">10</span>
                <span class="news-month">03 / 2026</span>
              </div>
              <div class="news-content">
                <h3>新增大模型应用训练营</h3>
                <p>基于最新开源大模型的应用开发实战</p>
              </div>
            </article>
            <article class="glass-card home-news-item" v-reveal>
              <div class="news-date">
                <span class="news-day">28</span>
                <span class="news-month">02 / 2026</span>
              </div>
              <div class="news-content">
                <h3>发布教学数据监测功能</h3>
                <p>为教师提供全方位的学习行为分析看板</p>
              </div>
            </article>
          </div>
        </div>
      </section>

    </main>

    <footer class="home-footer">
      <div class="home-container home-footer-grid">
        <div>
          <h2>AI教学实践平台</h2>
          <p>面向开发者与学习者的一体化AI学习解决方案。</p>
        </div>
        <div>
          <h3>快速入口</h3>
          <router-link to="/login">登录</router-link>
          <router-link to="/register">注册</router-link>
          <router-link to="/learn">课程资源</router-link>
        </div>
        <div>
          <h3>联系我们</h3>
          <a href="mailto:support@ai-learning.com">support@ai-learning.com</a>
          <a href="mailto:support@ai-learning.com?subject=加入领域大模型">加入我们</a>
        </div>
      </div>
      <div class="home-container home-filing">
        <a href="https://beian.miit.gov.cn/" target="_blank" rel="noreferrer">京ICP备2026015161号</a>
        <span>|</span>
        <a href="https://www.beian.gov.cn/" target="_blank" rel="noreferrer">
          <img src="/images/beian-icon.png" alt="" />
          京公网安备11011502039728号
        </a>
      </div>
    </footer>

    <div v-if="aboutVideoOpen" class="home-video-modal" role="presentation" @click.self="closeAboutVideo">
      <div class="home-video-dialog" role="dialog" aria-modal="true" aria-label="关于领域大模型的视频">
        <button class="home-video-close" type="button" aria-label="关闭视频" @click="closeAboutVideo">
          <CloseOutlined />
        </button>
        <video ref="aboutVideo" controls playsinline preload="metadata">
          <source src="/media/about-platform.mp4" type="video/mp4" />
        </video>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { nextTick, onMounted, onUnmounted, ref } from 'vue'
import { CloseOutlined, MenuOutlined } from '@ant-design/icons-vue'
import { useRouter } from 'vue-router'
import { clearAuthSession } from '../authStorage'

const router = useRouter()
const pageRoot = ref<HTMLElement | null>(null)
const aboutVideo = ref<HTMLVideoElement | null>(null)
const mobileMenuOpen = ref(false)
const aboutVideoOpen = ref(false)
let revealObserver: IntersectionObserver | null = null

function closeMobileMenu() {
  mobileMenuOpen.value = false
}

function enterLearningPlatform() {
  closeMobileMenu()
  void router.push('/learn')
}

function enterGuestMode() {
  closeMobileMenu()
  clearAuthSession('student')
  void router.push('/learn')
}

function scrollToSection(id: string) {
  closeMobileMenu()
  const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches
  document.getElementById(id)?.scrollIntoView({ behavior: reducedMotion ? 'auto' : 'smooth', block: 'start' })
}

async function openAboutVideo() {
  closeMobileMenu()
  aboutVideoOpen.value = true
  document.body.style.overflow = 'hidden'
  await nextTick()
  await aboutVideo.value?.play().catch(() => undefined)
}

function closeAboutVideo() {
  aboutVideo.value?.pause()
  if (aboutVideo.value) aboutVideo.value.currentTime = 0
  aboutVideoOpen.value = false
  document.body.style.overflow = ''
}

function handleKeydown(event: KeyboardEvent) {
  if (event.key === 'Escape' && aboutVideoOpen.value) closeAboutVideo()
}

onMounted(() => {
  window.addEventListener('keydown', handleKeydown)
})

onUnmounted(() => {
  revealObserver?.disconnect()
  window.removeEventListener('keydown', handleKeydown)
  document.body.style.overflow = ''
})
</script>

<style scoped>
.legacy-home {
  --home-primary: #6366f1;
  --home-primary-dark: #4f46e5;
  --home-accent-cyan: #06b6d4;
  --home-accent-purple: #8b5cf6;
  --home-text: #0f172a;
  --home-muted: #64748b;
  --home-border: rgba(255, 255, 255, 0.4);
  --home-shadow: 0 20px 40px rgba(15, 23, 42, 0.08);
  min-height: 100vh;
  overflow-x: clip;
  background: #f8fafc;
  color: var(--home-text);
  font-family: "Microsoft YaHei", "PingFang SC", system-ui, sans-serif;
  line-height: 1.6;
  position: relative;
}

.legacy-home * {
  box-sizing: border-box;
}

.legacy-home a {
  color: inherit;
  text-decoration: none;
}

.home-container {
  width: min(1200px, 92vw);
  margin: 0 auto;
}

.home-nav-inner {
  display: grid;
  grid-template-columns: minmax(190px, 1fr) auto minmax(310px, 1fr);
  align-items: center;
  gap: 24px;
  min-height: 64px;
  padding: 0 24px;
}

.home-brand {
  display: flex;
  align-items: center;
  gap: 12px;
  min-width: 0;
  justify-self: start;
}

.home-brand-icon {
  display: grid;
  width: 38px;
  height: 38px;
  flex: 0 0 auto;
  place-items: center;
  overflow: hidden;
  border-radius: 8px;
  background: #fff;
}

.home-brand-icon img {
  width: 100%;
  height: 100%;
  object-fit: contain;
}

.home-brand-text {
  display: grid;
  line-height: 1.1;
}

.home-brand-text strong {
  color: #111827;
  font-size: 18px;
  font-weight: 700;
}

.home-brand-text small {
  margin-top: 4px;
  color: #94a3b8;
  font-size: 10px;
}

.home-nav-links {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: clamp(16px, 2vw, 26px);
  white-space: nowrap;
}

.home-nav-links a,
.home-nav-links button {
  position: relative;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  height: 64px;
  padding: 0;
  border: 0;
  background: transparent;
  color: #334155;
  font: inherit;
  font-size: 14px;
  font-weight: 600;
  cursor: pointer;
}

.home-nav-links a::after,
.home-nav-links button::after {
  position: absolute;
  right: 0;
  bottom: 0;
  left: 0;
  height: 2px;
  background: var(--home-primary);
  content: "";
  opacity: 0;
  transform: scaleX(0);
  transition: opacity 180ms ease, transform 180ms ease;
}

.home-nav-links a:hover,
.home-nav-links button:hover,
.home-nav-links a:focus-visible,
.home-nav-links button:focus-visible {
  color: var(--home-primary);
}

.home-nav-links a:hover::after,
.home-nav-links button:hover::after,
.home-nav-links a:focus-visible::after,
.home-nav-links button:focus-visible::after {
  opacity: 1;
  transform: scaleX(1);
}

.home-nav-actions {
  display: flex;
  align-items: center;
  justify-self: end;
  gap: 10px;
}

.home-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 42px;
  padding: 0 19px;
  border: 1px solid rgba(0,0,0,0.1);
  border-radius: 999px;
  background: #fff;
  color: var(--home-text);
  font: inherit;
  font-size: 14px;
  font-weight: 700;
  white-space: nowrap;
  cursor: pointer;
  transition: transform 180ms ease, border-color 180ms ease, color 180ms ease, background 180ms ease;
}

.home-btn:hover {
  border-color: var(--home-primary);
  color: var(--home-primary);
  transform: translateY(-1px);
}

.home-btn-primary {
  border-color: transparent;
  background: var(--home-primary);
  color: #fff;
  box-shadow: 0 12px 26px rgba(99, 102, 241, 0.28);
}

.home-btn-primary:hover {
  border-color: transparent;
  background: var(--home-primary-dark);
  color: #fff;
}

.home-btn-guest {
  border-color: #dbe2ff;
  background: #eef2ff;
  color: #3a5bdc;
}

.home-menu-button {
  display: none;
  width: 40px;
  height: 40px;
  border: 1px solid var(--home-border);
  border-radius: 8px;
  background: #fff;
  color: #334155;
  font-size: 18px;
  cursor: pointer;
}

.home-mobile-menu {
  display: none;
}

.home-hero {
  display: grid;
  grid-template-columns: 1.05fr 0.95fr;
  align-items: center;
  gap: 64px;
  padding: 66px 0 42px;
}

.home-hero-copy {
  padding-left: 4px;
}

.home-hero-badge {
  display: inline-flex;
  margin-bottom: 16px;
  padding: 6px 14px;
  border-radius: 999px;
  background: rgba(99, 102, 241, 0.1);
  color: var(--home-primary);
  font-size: 12px;
  font-weight: 700;
}

.home-hero h1 {
  margin: 0 0 18px;
  color: #0b1328;
  font-size: 42px;
  font-weight: 800;
  line-height: 1.15;
  letter-spacing: 0;
}

.home-hero p {
  margin: 0 0 26px;
  color: var(--home-muted);
  font-size: 17px;
}

.home-hero-actions {
  display: flex;
  gap: 12px;
}

.home-hero-visual {
  display: flex;
  position: relative;
  align-items: center;
  justify-content: center;
  height: 420px;
  padding: 28px;
  overflow: hidden;
  border: 1px solid rgba(255, 255, 255, 0.7);
  border-radius: 30px;
  background: rgba(255, 255, 255, 0.4);
  backdrop-filter: blur(12px);
  box-shadow: 0 8px 32px 0 rgba(31, 38, 135, 0.05);
}

.home-code-shell {
  position: relative;
  width: 100%;
  overflow: hidden;
  border: 1px solid rgba(255, 255, 255, 0.12);
  border-radius: 20px;
  background: #0f172a;
  box-shadow: 0 20px 46px rgba(15, 23, 42, 0.32);
}

.home-code-shell::after {
  position: absolute;
  inset: -120% 0 0;
  background: linear-gradient(120deg, transparent 30%, rgba(255, 255, 255, 0.16) 50%, transparent 70%);
  content: "";
  pointer-events: none;
  animation: home-code-glow 6s ease-in-out infinite;
}

@keyframes home-code-glow {
  0%, 65% { opacity: 0; transform: translateY(0); }
  75% { opacity: 1; transform: translateY(65%); }
  100% { opacity: 0; transform: translateY(120%); }
}

.home-code-header {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 14px 18px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.08);
  background: rgba(255, 255, 255, 0.04);
}

.home-code-dot {
  width: 10px;
  height: 10px;
  border-radius: 50%;
}

.home-code-dot.red { background: #f87171; }
.home-code-dot.yellow { background: #fbbf24; }
.home-code-dot.green { background: #34d399; }

.home-code-title {
  margin-left: 8px;
  color: #cbd5f5;
  font-size: 12px;
}

.home-code-body {
  margin: 0;
  padding: 24px 22px;
  overflow-x: auto;
  color: #e2e8f0;
  font-family: Consolas, "Courier New", monospace;
  font-size: 12px;
  line-height: 1.75;
  white-space: pre;
}

.home-code-accent { color: #93c5fd; }
.home-code-string { color: #fcd34d; }
.home-code-comment { color: #94a3b8; }

.home-footer {
  padding: 44px 0 26px;
  background: #0f172a;
  color: #eef2ff;
}

.home-footer-grid {
  display: grid;
  grid-template-columns: 1.2fr 1fr 1fr;
  gap: 28px;
}

.home-footer h2,
.home-footer h3 {
  margin: 0 0 12px;
  color: #fff;
  font-size: 15px;
}

.home-footer p {
  margin: 0;
  color: #94a3b8;
  font-size: 13px;
}

.home-footer-grid a {
  display: block;
  width: fit-content;
  margin-bottom: 8px;
  color: #94a3b8;
  font-size: 13px;
}

.home-footer-grid a:hover {
  color: #fff;
}

.home-filing {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 10px;
  margin-top: 30px;
  padding-top: 20px;
  border-top: 1px solid rgba(255, 255, 255, 0.12);
  color: #64748b;
  font-size: 12px;
}

.home-filing a {
  display: inline-flex;
  align-items: center;
  gap: 5px;
}

.home-filing img {
  width: 15px;
  height: 15px;
}

.reveal-item {
  opacity: 0;
  transform: translateY(30px);
  transition: opacity 700ms cubic-bezier(0.22, 1, 0.36, 1), transform 700ms cubic-bezier(0.22, 1, 0.36, 1);
}

.reveal-item.is-visible {
  opacity: 1;
  transform: translateY(0);
}

.home-video-modal {
  display: grid;
  position: fixed;
  z-index: 200;
  inset: 0;
  place-items: center;
  padding: 24px;
  background: rgba(15, 23, 42, 0.76);
}

.home-video-dialog {
  position: relative;
  width: min(920px, 94vw);
  overflow: hidden;
  border-radius: 16px;
  background: #020617;
  box-shadow: 0 28px 70px rgba(2, 6, 23, 0.45);
}

.home-video-dialog video {
  display: block;
  width: 100%;
  max-height: 82vh;
  background: #000;
}

.home-video-close {
  display: grid;
  position: absolute;
  z-index: 2;
  top: 12px;
  right: 12px;
  width: 38px;
  height: 38px;
  place-items: center;
  border: 0;
  border-radius: 50%;
  background: rgba(15, 23, 42, 0.78);
  color: #fff;
  font-size: 18px;
  cursor: pointer;
}

@media (max-width: 1100px) {
  .home-nav-inner {
    grid-template-columns: minmax(180px, 1fr) auto;
  }
  .home-nav-links {
    display: none;
  }
  .home-hero {
    gap: 36px;
  }
}

@media (max-width: 768px) {
  .home-nav-inner {
    min-height: 62px;
    padding: 0 18px;
  }
  .home-brand-text small,
  .home-nav-actions > .home-btn {
    display: none;
  }
  .home-menu-button {
    display: grid;
    place-items: center;
  }
  .home-mobile-menu {
    display: grid;
    grid-template-rows: repeat(8, minmax(0, 0fr));
    max-height: 0;
    padding: 0 18px;
    overflow: hidden;
    opacity: 0;
    transition: max-height 220ms ease, opacity 180ms ease, padding 220ms ease;
  }
  .home-mobile-menu.open {
    grid-template-rows: repeat(8, minmax(44px, auto));
    max-height: 420px;
    padding-bottom: 14px;
    opacity: 1;
  }
  .home-mobile-menu a,
  .home-mobile-menu button {
    display: flex;
    align-items: center;
    min-height: 44px;
    padding: 0 6px;
    border: 0;
    border-bottom: 1px solid rgba(0,0,0,0.05);
    background: transparent;
    color: #334155;
    font: inherit;
    font-size: 14px;
    font-weight: 600;
    text-align: left;
  }
  .home-hero {
    grid-template-columns: 1fr;
    gap: 32px;
    padding: 48px 0 30px;
  }
  .home-hero-copy {
    padding: 0;
    text-align: center;
  }
  .home-hero h1 {
    font-size: 36px;
  }
  .home-hero p {
    max-width: 330px;
    margin-right: auto;
    margin-left: auto;
    font-size: 15px;
  }
  .home-hero-actions {
    justify-content: center;
  }
  .home-hero-visual {
    height: 330px;
    padding: 18px;
    border-radius: 22px;
  }
  .home-code-body {
    padding: 18px 16px;
    font-size: 10px;
  }
  .home-footer-grid {
    grid-template-columns: 1fr;
  }
  .home-filing {
    flex-wrap: wrap;
    text-align: center;
  }
}

@media (max-width: 420px) {
  .home-container {
    width: min(100% - 28px, 1200px);
  }
  .home-brand-text strong {
    font-size: 16px;
  }
  .home-hero h1 {
    font-size: 32px;
  }
  .home-hero-actions {
    display: grid;
    grid-template-columns: 1fr 1fr;
  }
  .home-btn {
    padding: 0 14px;
  }
  .home-hero-visual {
    height: 300px;
  }
  .home-code-shell {
    border-radius: 14px;
  }
  .home-code-body {
    font-size: 9px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .home-code-shell::after {
    display: none;
  }
  .reveal-item {
    opacity: 1;
    transform: none;
    transition: none;
  }
}
/* --- Glassmorphism & Background Blobs --- */
.bg-blobs {
  position: absolute;
  top: 0;
  left: 0;
  width: 100%;
  height: 100%;
  overflow: hidden;
  z-index: 0;
  pointer-events: none;
}

.blob {
  position: absolute;
  filter: blur(120px);
  border-radius: 50%;
  opacity: 0.6;
  animation: float 20s infinite alternate ease-in-out;
}

.blob-1 {
  top: -10%;
  left: -10%;
  width: 50vw;
  height: 50vw;
  background: rgba(99, 102, 241, 0.3); /* Indigo */
}

.blob-2 {
  top: 20%;
  right: -20%;
  width: 60vw;
  height: 60vw;
  background: rgba(6, 182, 212, 0.25); /* Cyan */
  animation-delay: -5s;
}

.blob-3 {
  bottom: -20%;
  left: 20%;
  width: 50vw;
  height: 50vw;
  background: rgba(139, 92, 246, 0.25); /* Purple */
  animation-delay: -10s;
}

.blob-4 {
  bottom: 30%;
  right: 10%;
  width: 40vw;
  height: 40vw;
  background: rgba(59, 130, 246, 0.2); /* Blue */
  animation-delay: -15s;
}

@keyframes float {
  0% { transform: translate(0, 0) scale(1); }
  50% { transform: translate(5%, 5%) scale(1.1); }
  100% { transform: translate(-5%, 10%) scale(0.9); }
}

.glass-card {
  background: rgba(255, 255, 255, 0.5);
  backdrop-filter: blur(24px);
  -webkit-backdrop-filter: blur(24px);
  border: 1px solid rgba(255, 255, 255, 0.8);
  box-shadow: 0 8px 32px 0 rgba(31, 38, 135, 0.05);
  border-radius: 24px;
  position: relative;
  overflow: hidden;
}

/* Make sure content sits above blobs */
.home-nav, main, .home-footer {
  position: relative;
  z-index: 10;
}

/* --- Floating Nav --- */
.home-nav {
  margin: 16px auto 0;
  width: min(1200px, 92vw);
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.6);
  backdrop-filter: blur(24px);
  border: 1px solid rgba(255, 255, 255, 0.8);
  box-shadow: 0 4px 24px -2px rgba(15, 23, 42, 0.05);
}

/* --- Bento Grid Layout --- */
.section-title {
  margin: 0 0 40px;
  font-size: 32px;
  font-weight: 800;
  color: #0b1328;
}

.text-center { text-align: center; }

.home-bento-section {
  padding: 80px 0 40px;
}

.home-bento-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  grid-auto-rows: minmax(180px, auto);
  gap: 24px;
}

.bento-item {
  padding: 32px;
  display: flex;
  flex-direction: column;
  transition: transform 0.3s ease, box-shadow 0.3s ease;
}

.bento-item:hover {
  transform: translateY(-4px);
  box-shadow: 0 12px 40px 0 rgba(31, 38, 135, 0.1);
}

.bento-content {
  position: relative;
  z-index: 2;
}

.bento-tag {
  display: inline-block;
  padding: 4px 12px;
  border-radius: 999px;
  background: var(--home-primary);
  color: white;
  font-size: 12px;
  font-weight: 700;
  margin-bottom: 16px;
}

.bento-item h2, .bento-item h3 {
  color: #0f172a;
  font-weight: 800;
  margin: 0 0 12px 0;
}

.bento-item h2 { font-size: 24px; }
.bento-item h3 { font-size: 18px; }

.bento-item p {
  color: var(--home-text-secondary, #475569);
  margin: 0;
  font-size: 15px;
  line-height: 1.6;
}

/* Specific Bento Items */
.bento-feature-main {
  grid-column: span 2;
  grid-row: span 2;
  background: linear-gradient(135deg, rgba(255, 255, 255, 0.7), rgba(255, 255, 255, 0.4));
  justify-content: space-between;
}

.bento-visual {
  margin-top: 32px;
  flex-grow: 1;
  display: flex;
  align-items: flex-end;
}

.mockup-window {
  width: 100%;
  height: 180px;
  background: #0f172a;
  border-radius: 16px 16px 0 0;
  padding: 16px;
  position: relative;
  border: 1px solid rgba(255, 255, 255, 0.2);
  border-bottom: none;
}

.mockup-header {
  display: flex;
  gap: 6px;
  margin-bottom: 16px;
}

.mockup-header i {
  width: 10px;
  height: 10px;
  border-radius: 50%;
  background: #334155;
}
.mockup-header i:nth-child(1) { background: #ef4444; }
.mockup-header i:nth-child(2) { background: #eab308; }
.mockup-header i:nth-child(3) { background: #22c55e; }

.skeleton-line {
  height: 12px;
  background: rgba(255, 255, 255, 0.1);
  border-radius: 6px;
  margin-bottom: 12px;
}
.w-3-4 { width: 75%; }
.w-1-2 { width: 50%; }
.skeleton-box {
  height: 60px;
  background: rgba(255, 255, 255, 0.05);
  border-radius: 8px;
  margin-top: 16px;
}

.bento-feature-wide {
  grid-column: span 2;
  grid-row: span 1;
  justify-content: center;
}

.bento-bg-gradient-1 {
  background: linear-gradient(135deg, rgba(99, 102, 241, 0.1), rgba(255, 255, 255, 0.5));
}

.bento-bg-gradient-2 {
  background: linear-gradient(135deg, rgba(6, 182, 212, 0.1), rgba(255, 255, 255, 0.5));
}

.bento-icon {
  width: 48px;
  height: 48px;
  border-radius: 14px;
  background: linear-gradient(135deg, var(--home-primary), var(--home-accent-purple));
  color: white;
  display: flex;
  align-items: center;
  justify-content: center;
  font-family: Consolas, monospace;
  font-weight: bold;
  font-size: 18px;
  margin-bottom: 20px;
  box-shadow: 0 8px 16px rgba(99, 102, 241, 0.25);
}

.bento-service {
  grid-column: span 1;
  grid-row: span 1;
}

.bento-service-wide {
  grid-column: span 2;
  grid-row: span 1;
}

.bento-service-wide .bento-content {
  display: flex;
  gap: 24px;
  align-items: flex-start;
}
.bento-service-wide .bento-icon {
  margin-bottom: 0;
  flex-shrink: 0;
}

/* --- News Bento --- */
.home-news-section {
  padding: 40px 0 80px;
}

.home-news-bento {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 24px;
}

.home-news-featured {
  padding: 40px;
  display: flex;
  flex-direction: column;
  background: linear-gradient(135deg, rgba(255, 255, 255, 0.8), rgba(255, 255, 255, 0.4));
}

.home-news-featured h2 {
  font-size: 32px;
  margin: 12px 0 16px;
  font-weight: 800;
}

.home-news-featured p {
  font-size: 16px;
  line-height: 1.6;
  color: #475569;
}

.home-news-list {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.home-news-item {
  padding: 24px;
  display: flex;
  align-items: center;
  gap: 24px;
  transition: transform 0.2s ease, background 0.2s;
  cursor: pointer;
}

.home-news-item:hover {
  transform: translateX(8px);
  background: rgba(255, 255, 255, 0.7);
}

.news-date {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  width: 72px;
  height: 72px;
  border-radius: 16px;
  background: rgba(99, 102, 241, 0.1);
  color: var(--home-primary);
  flex-shrink: 0;
}

.news-day {
  font-size: 24px;
  font-weight: 800;
  line-height: 1;
}

.news-month {
  font-size: 11px;
  font-weight: 600;
  margin-top: 4px;
}

.news-content h3 {
  margin: 0 0 8px 0;
  font-size: 17px;
  font-weight: 700;
  color: #0f172a;
}

.news-content p {
  margin: 0;
  font-size: 14px;
  color: #64748b;
}

/* --- Responsive Adjustments --- */
@media (max-width: 1024px) {
  .home-bento-grid {
    grid-template-columns: repeat(2, 1fr);
  }
  
  .home-news-bento {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 768px) {
  .home-nav {
    margin: 8px auto 0;
    width: calc(100% - 16px);
  }
  
  .home-bento-grid {
    grid-template-columns: 1fr;
  }
  
  .bento-feature-main,
  .bento-feature-wide,
  .bento-service,
  .bento-service-wide {
    grid-column: span 1;
    grid-row: auto;
  }
  
  .bento-service-wide .bento-content {
    flex-direction: column;
    gap: 16px;
  }
  
  .home-news-item {
    flex-direction: column;
    align-items: flex-start;
    gap: 16px;
  }
  
  .news-date {
    width: auto;
    height: auto;
    flex-direction: row;
    gap: 8px;
    background: transparent;
    color: #64748b;
  }
  
  .news-day, .news-month {
    font-size: 14px;
    margin: 0;
  }
  
  .news-month::before {
    content: "/ ";
  }
}

</style>