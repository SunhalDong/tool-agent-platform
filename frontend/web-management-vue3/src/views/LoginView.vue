<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import {
  ChatDotRound,
  Collection,
  Connection,
  Cpu,
  Key,
  Lock,
  User,
} from '@element-plus/icons-vue'
import { useAuthStore } from '@/stores/auth'
import { currentTheme, getThemePreset } from '@/utils/theme'
import ThemeSwitcher from '@/components/ThemeSwitcher.vue'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const formRef = ref<FormInstance>()
const cardRef = ref<HTMLElement | null>(null)
const specularRef = ref<HTMLElement | null>(null)
const spotlightRef = ref<HTMLElement | null>(null)
const orbSkyRef = ref<HTMLElement | null>(null)
const orbIndigoRef = ref<HTMLElement | null>(null)
const orbOceanRef = ref<HTMLElement | null>(null)
const orbRoseRef = ref<HTMLElement | null>(null)
const bgCanvasRef = ref<HTMLCanvasElement | null>(null)

const submitting = ref(false)
const mode = ref<'login' | 'register'>('login')
const focusedField = ref<'none' | 'username' | 'nickname' | 'password' | 'confirm'>('none')
const activeDockIndex = ref<number | null>(null)
const dockInstant = ref(false)
let dockGraceTimer: number | null = null

const form = reactive({
  username: '',
  password: '',
  confirmPassword: '',
  nickname: '',
})

// 遵循 Emil 性能准则：直接写元素 ref.style，避免每帧触发 Vue 重渲染或父级 CSS 变量全树重算
let rafId: number | null = null
let bgAnimFrame: number | null = null
let pendingMouse: { clientX: number; clientY: number } | null = null
let canvasPointer = { x: -9999, y: -9999, active: false }
let prefersReducedMotion = false

function handlePageMouseMove(e: MouseEvent) {
  canvasPointer = { x: e.clientX, y: e.clientY, active: true }
  if (prefersReducedMotion) return
  pendingMouse = { clientX: e.clientX, clientY: e.clientY }
  if (rafId !== null) return
  rafId = window.requestAnimationFrame(() => {
    rafId = null
    const m = pendingMouse
    if (!m) return
    const nx = (m.clientX / window.innerWidth - 0.5) * 2
    const ny = (m.clientY / window.innerHeight - 0.5) * 2
    const mx = nx * 18
    const my = ny * 14
    if (orbSkyRef.value) {
      orbSkyRef.value.style.transform = `translate3d(${(mx * 0.85).toFixed(1)}px, ${(my * 0.85).toFixed(1)}px, 0)`
    }
    if (orbIndigoRef.value) {
      orbIndigoRef.value.style.transform = `translate3d(${(mx * -0.75).toFixed(1)}px, ${(my * 0.75).toFixed(1)}px, 0)`
    }
    if (orbOceanRef.value) {
      orbOceanRef.value.style.transform = `translate3d(${(mx * 0.45).toFixed(1)}px, ${(my * -0.65).toFixed(1)}px, 0)`
    }
    if (orbRoseRef.value) {
      orbRoseRef.value.style.transform = `translate3d(${(mx * -0.55).toFixed(1)}px, ${(my * -0.45).toFixed(1)}px, 0)`
    }
    if (spotlightRef.value) {
      const px = ((m.clientX / window.innerWidth) * 100).toFixed(1)
      const py = ((m.clientY / window.innerHeight) * 100).toFixed(1)
      spotlightRef.value.style.setProperty('--px', `${px}%`)
      spotlightRef.value.style.setProperty('--py', `${py}%`)
      spotlightRef.value.style.opacity = '1'
    }
  })
}

function handlePageMouseLeave() {
  canvasPointer = { x: -9999, y: -9999, active: false }
  if (spotlightRef.value) {
    spotlightRef.value.style.opacity = '0'
  }
}

function handleCardMouseMove(e: MouseEvent) {
  if (prefersReducedMotion) return
  const el = cardRef.value
  if (!el) return
  const rect = el.getBoundingClientRect()
  const px = (e.clientX - rect.left) / rect.width
  const py = (e.clientY - rect.top) / rect.height
  const rx = ((0.5 - py) * 3.6).toFixed(2)
  const ry = ((px - 0.5) * 4.2).toFixed(2)
  el.style.transform = `perspective(1200px) rotateX(${rx}deg) rotateY(${ry}deg)`
  if (specularRef.value) {
    specularRef.value.style.setProperty('--gx', `${(px * 100).toFixed(1)}%`)
    specularRef.value.style.setProperty('--gy', `${(py * 100).toFixed(1)}%`)
    specularRef.value.style.opacity = '1'
  }
}

function handleCardMouseLeave() {
  if (cardRef.value) {
    cardRef.value.style.transform = 'perspective(1200px) rotateX(0deg) rotateY(0deg)'
  }
  if (specularRef.value) {
    specularRef.value.style.opacity = '0'
  }
}

// 遵循 Emil 瞬时 Tooltip 规范：打开第一个提示后，滑动到相邻项零延迟瞬间切换
function handleDockEnter(idx: number) {
  if (dockGraceTimer !== null) {
    window.clearTimeout(dockGraceTimer)
    dockGraceTimer = null
  }
  if (activeDockIndex.value !== null && activeDockIndex.value !== idx) {
    dockInstant.value = true
  }
  activeDockIndex.value = idx
}

function handleDockLeave() {
  activeDockIndex.value = null
  dockGraceTimer = window.setTimeout(() => {
    dockInstant.value = false
    dockGraceTimer = null
  }, 260)
}

// 轻量 60fps 极光粒子节点网络（实时读取当前主题配色）
interface BgParticle {
  x: number
  y: number
  vx: number
  vy: number
  r: number
  colorIndex: number
  alpha: number
  phase: number
}

let resizeHandler: (() => void) | null = null

function initAmbientCanvas() {
  const canvas = bgCanvasRef.value
  if (!canvas || prefersReducedMotion) return
  const ctx = canvas.getContext('2d')
  if (!ctx) return

  let width = window.innerWidth
  let height = window.innerHeight
  const dpr = Math.min(window.devicePixelRatio || 1, 2)

  const syncSize = () => {
    width = window.innerWidth
    height = window.innerHeight
    canvas.width = Math.floor(width * dpr)
    canvas.height = Math.floor(height * dpr)
    canvas.style.width = `${width}px`
    canvas.style.height = `${height}px`
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0)
  }
  syncSize()
  resizeHandler = syncSize
  window.addEventListener('resize', syncSize)

  const count = Math.min(44, Math.max(22, Math.floor((width * height) / 36000)))
  const particles: BgParticle[] = Array.from({ length: count }, (_, idx) => ({
    x: Math.random() * width,
    y: Math.random() * height,
    vx: (Math.random() - 0.5) * 0.4,
    vy: (Math.random() - 0.5) * 0.34,
    r: 1.8 + Math.random() * 2.2,
    colorIndex: idx,
    alpha: 0.24 + Math.random() * 0.3,
    phase: Math.random() * Math.PI * 2,
  }))

  let tick = 0
  const linkDist = 148
  const pointerDist = 185

  const render = () => {
    tick += 0.018
    ctx.clearRect(0, 0, width, height)

    const preset = getThemePreset(currentTheme.value)
    const palette = preset.canvasPalette
    const linkRgb = preset.canvasLinkRgb
    const darkBoost = preset.isDark ? 1.2 : 1

    for (let i = 0; i < particles.length; i++) {
      const p = particles[i]!
      p.x += p.vx
      p.y += p.vy

      if (p.x < -20) p.x = width + 20
      if (p.x > width + 20) p.x = -20
      if (p.y < -20) p.y = height + 20
      if (p.y > height + 20) p.y = -20

      let boost = 0
      if (canvasPointer.active) {
        const dx = canvasPointer.x - p.x
        const dy = canvasPointer.y - p.y
        const dist = Math.hypot(dx, dy)
        if (dist > 16 && dist < pointerDist) {
          const factor = (1 - dist / pointerDist) * 0.013
          p.x += dx * factor
          p.y += dy * factor
          boost = 1 - dist / pointerDist
        }
      }

      for (let j = i + 1; j < particles.length; j++) {
        const q = particles[j]!
        const dx = p.x - q.x
        const dy = p.y - q.y
        const dist = Math.hypot(dx, dy)
        if (dist < linkDist) {
          const lineAlpha = (1 - dist / linkDist) * 0.16 * darkBoost
          ctx.beginPath()
          ctx.moveTo(p.x, p.y)
          ctx.lineTo(q.x, q.y)
          ctx.strokeStyle = `rgba(${linkRgb}, ${lineAlpha.toFixed(3)})`
          ctx.lineWidth = 1
          ctx.stroke()
        }
      }

      if (boost > 0) {
        ctx.beginPath()
        ctx.moveTo(p.x, p.y)
        ctx.lineTo(canvasPointer.x, canvasPointer.y)
        ctx.strokeStyle = `rgba(${linkRgb}, ${(boost * 0.26 * darkBoost).toFixed(3)})`
        ctx.lineWidth = 1
        ctx.stroke()
      }

      const hue = palette[p.colorIndex % palette.length]!
      const breathe = 0.78 + 0.22 * Math.sin(tick + p.phase)
      const radius = p.r * (1 + boost * 0.42)
      const alpha = Math.min(0.88, (p.alpha * breathe + boost * 0.34) * darkBoost)

      ctx.beginPath()
      ctx.arc(p.x, p.y, radius * 2.4, 0, Math.PI * 2)
      ctx.fillStyle = `rgba(${hue}, ${(alpha * 0.18).toFixed(3)})`
      ctx.fill()

      ctx.beginPath()
      ctx.arc(p.x, p.y, radius, 0, Math.PI * 2)
      ctx.fillStyle = `rgba(${hue}, ${alpha.toFixed(3)})`
      ctx.fill()
    }

    bgAnimFrame = window.requestAnimationFrame(render)
  }

  bgAnimFrame = window.requestAnimationFrame(render)
}

onMounted(() => {
  prefersReducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches
  initAmbientCanvas()
})

onBeforeUnmount(() => {
  if (rafId !== null) window.cancelAnimationFrame(rafId)
  if (bgAnimFrame !== null) window.cancelAnimationFrame(bgAnimFrame)
  if (dockGraceTimer !== null) window.clearTimeout(dockGraceTimer)
  if (resizeHandler) window.removeEventListener('resize', resizeHandler)
})

const dockItems = [
  {
    label: 'Agent 编排',
    desc: '可视化提示词、模型参数与实时草稿调试',
    icon: Cpu,
    tone: 'primary',
  },
  {
    label: 'MCP 协议',
    desc: 'STDIO / SSE / HTTP 工具接入与精细授权',
    icon: Connection,
    tone: 'cyan',
  },
  {
    label: 'Skill 注入',
    desc: '在线编写或 ZIP 导入可复用任务技能规则',
    icon: Collection,
    tone: 'emerald',
  },
  {
    label: '流式工作台',
    desc: 'Markdown 渲染与独立工具调用轨迹追踪',
    icon: ChatDotRound,
    tone: 'amber',
  },
]

const islandState = computed(() => {
  if (submitting.value) {
    return {
      key: `busy-${mode.value}`,
      expanded: true,
      tone: 'busy',
      text: mode.value === 'login' ? '正在安全验证身份...' : '正在为你创建工作台...',
    }
  }
  if (focusedField.value === 'password' || focusedField.value === 'confirm') {
    return {
      key: 'secure',
      expanded: true,
      tone: 'secure',
      text: '端到端凭据校验 · 隐私输入保护中',
    }
  }
  if (form.username.trim()) {
    return {
      key: `greet-${mode.value}`,
      expanded: true,
      tone: 'greet',
      text:
        mode.value === 'login'
          ? `欢迎回来，${form.username.trim().slice(0, 16)}`
          : `即将创建账号 · ${form.username.trim().slice(0, 16)}`,
    }
  }
  if (mode.value === 'register') {
    return {
      key: 'idle-register',
      expanded: false,
      tone: 'idle',
      text: '新建 Agent Studio 工作台账号',
    }
  }
  return {
    key: 'idle-login',
    expanded: false,
    tone: 'idle',
    text: 'Agent Studio · MCP & Skills Ready',
  }
})

const rules = computed<FormRules>(() => ({
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    ...(mode.value === 'register'
      ? [{ min: 6, max: 100, message: '密码长度需在 6~100 之间', trigger: 'blur' }]
      : []),
  ],
  confirmPassword:
    mode.value === 'register'
      ? [
          { required: true, message: '请再次输入密码', trigger: 'blur' },
          {
            validator: (_rule: unknown, value: string, callback: (err?: Error) => void) => {
              if (value !== form.password) {
                callback(new Error('两次输入的密码不一致'))
              } else {
                callback()
              }
            },
            trigger: 'blur',
          },
        ]
      : [],
  nickname:
    mode.value === 'register'
      ? [{ max: 100, message: '昵称长度不能超过 100', trigger: 'blur' }]
      : [],
}))

function switchMode(target: 'login' | 'register') {
  mode.value = target
  form.password = ''
  form.confirmPassword = ''
  formRef.value?.clearValidate()
}

function fillDemoAccount() {
  mode.value = 'login'
  form.username = 'admin'
  form.password = '123456'
  formRef.value?.clearValidate()
  ElMessage.info('已填充演示账号 admin / 123456')
}

function resolveRedirect(): string {
  const raw = route.query.redirect
  const value = Array.isArray(raw) ? raw[0] : raw
  if (typeof value === 'string' && value.startsWith('/') && value !== '/login') {
    return value
  }
  return '/agents'
}

async function handleSubmit() {
  const formEl = formRef.value
  if (!formEl || submitting.value) return
  try {
    await formEl.validate()
  } catch {
    return
  }
  submitting.value = true
  try {
    if (mode.value === 'login') {
      await auth.login({ username: form.username.trim(), password: form.password })
      ElMessage.success('登录成功')
    } else {
      await auth.register({
        username: form.username.trim(),
        password: form.password,
        nickname: form.nickname.trim() || undefined,
      })
      ElMessage.success('注册成功，已自动登录')
    }
    await router.replace(resolveRedirect())
  } catch {
    // http 拦截器已展示错误提示
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <div
    class="apple-login-page"
    :data-view-theme="currentTheme"
    @mousemove="handlePageMouseMove"
    @mouseleave="handlePageMouseLeave"
  >
    <!-- 动态呼吸弥散极光 + 流动光带 + 涟漪环 + 交互粒子网络 -->
    <div class="ambient-layer" aria-hidden="true">
      <span class="aurora-ribbon ribbon-one" />
      <span class="aurora-ribbon ribbon-two" />
      <span ref="orbSkyRef" class="aurora-orb orb-sky" />
      <span ref="orbIndigoRef" class="aurora-orb orb-indigo" />
      <span ref="orbOceanRef" class="aurora-orb orb-ocean" />
      <span ref="orbRoseRef" class="aurora-orb orb-rose" />
      <div ref="spotlightRef" class="cursor-spotlight" />
      <div class="ambient-ripples">
        <span class="ripple-ring r1" />
        <span class="ripple-ring r2" />
        <span class="ripple-ring r3" />
      </div>
      <div class="ambient-grid" />
      <canvas ref="bgCanvasRef" class="ambient-canvas" />
    </div>

    <!-- 右上角主题切换悬浮入口 -->
    <div class="login-theme-float">
      <ThemeSwitcher />
    </div>

    <!-- 顶部 Apple 灵动岛状态胶囊 -->
    <header class="dynamic-island-wrap">
      <div
        class="dynamic-island"
        :class="[islandState.tone, { expanded: islandState.expanded }]"
      >
        <span class="island-pulse" />
        <Transition name="island-blur" mode="out-in">
          <span :key="islandState.key" class="island-text">{{ islandState.text }}</span>
        </Transition>
      </div>
    </header>

    <!-- 居中液态玻璃主舞台 -->
    <main class="login-stage">
      <div
        ref="cardRef"
        class="liquid-card-wrap"
        :class="{ focused: focusedField !== 'none' || submitting }"
        @mousemove="handleCardMouseMove"
        @mouseleave="handleCardMouseLeave"
      >
        <div class="card-glow-ring" aria-hidden="true" />

        <section class="liquid-card">
          <div ref="specularRef" class="glass-specular" aria-hidden="true" />

          <div class="brand-orb-header">
            <div class="ai-orb" :class="{ active: focusedField !== 'none', busy: submitting }">
              <span class="ai-orb-ring ring-a" />
              <span class="ai-orb-ring ring-b" />
              <span class="ai-orb-core">AI</span>
            </div>
            <h1>智能体开发与工具集成平台</h1>
            <p class="brand-subtitle">
              {{ mode === 'login' ? '使用账号登录你的 Agent Studio 工作台' : '创建一个新的个人工作台账号' }}
            </p>
          </div>

          <!-- iOS 风格弹性滑块切换（critically damped ease-in-out，220ms 无过冲） -->
          <div class="segmented-control" role="tablist" aria-label="登录或注册">
            <span
              class="segmented-thumb"
              :class="{ right: mode === 'register' }"
              aria-hidden="true"
            />
            <button
              type="button"
              role="tab"
              :aria-selected="mode === 'login'"
              class="segmented-btn"
              :class="{ active: mode === 'login' }"
              @click="switchMode('login')"
            >
              登录
            </button>
            <button
              type="button"
              role="tab"
              :aria-selected="mode === 'register'"
              class="segmented-btn"
              :class="{ active: mode === 'register' }"
              @click="switchMode('register')"
            >
              注册
            </button>
          </div>

          <el-form
            ref="formRef"
            :model="form"
            :rules="rules"
            label-position="top"
            size="large"
            class="apple-form"
            @submit.prevent="handleSubmit"
          >
            <el-form-item label="用户名" prop="username">
              <el-input
                v-model="form.username"
                :placeholder="mode === 'register' ? '请输入用户名（唯一）' : '请输入用户名'"
                :prefix-icon="User"
                autocomplete="username"
                @focus="focusedField = 'username'"
                @blur="focusedField = 'none'"
                @keyup.enter="handleSubmit"
              />
            </el-form-item>

            <Transition name="field-slide">
              <el-form-item v-if="mode === 'register'" label="昵称（可选）" prop="nickname">
                <el-input
                  v-model="form.nickname"
                  placeholder="不填默认使用用户名"
                  maxlength="100"
                  @focus="focusedField = 'nickname'"
                  @blur="focusedField = 'none'"
                />
              </el-form-item>
            </Transition>

            <el-form-item label="密码" prop="password">
              <el-input
                v-model="form.password"
                type="password"
                show-password
                :placeholder="mode === 'register' ? '请输入密码（至少 6 位）' : '请输入密码'"
                :prefix-icon="Lock"
                :autocomplete="mode === 'register' ? 'new-password' : 'current-password'"
                @focus="focusedField = 'password'"
                @blur="focusedField = 'none'"
                @keyup.enter="handleSubmit"
              />
            </el-form-item>

            <Transition name="field-slide">
              <el-form-item v-if="mode === 'register'" label="确认密码" prop="confirmPassword">
                <el-input
                  v-model="form.confirmPassword"
                  type="password"
                  show-password
                  placeholder="请再次输入密码"
                  :prefix-icon="Lock"
                  autocomplete="new-password"
                  @focus="focusedField = 'confirm'"
                  @blur="focusedField = 'none'"
                  @keyup.enter="handleSubmit"
                />
              </el-form-item>
            </Transition>

            <el-button
              type="primary"
              class="apple-submit-btn"
              :loading="submitting"
              @click="handleSubmit"
            >
              <span>{{ mode === 'login' ? '继续进入工作台' : '创建账号并进入' }}</span>
            </el-button>
          </el-form>

          <div class="card-footer-hint">
            <template v-if="mode === 'login'">
              <button type="button" class="demo-fill-pill" @click="fillDemoAccount">
                <el-icon><Key /></el-icon>
                <span>一键填入演示账号</span>
                <code>admin / 123456</code>
              </button>
            </template>
            <template v-else>
              已有账号？
              <el-link type="primary" :underline="false" @click="switchMode('login')">
                返回登录
              </el-link>
            </template>
          </div>
        </section>
      </div>

      <!-- 底部 macOS Dock 风格悬浮能力胶囊（首开动效 + 相邻项 0ms 瞬切） -->
      <footer class="capability-dock" aria-label="平台核心能力" @mouseleave="handleDockLeave">
        <div
          v-for="(item, idx) in dockItems"
          :key="item.label"
          class="dock-pill"
          :class="{ active: activeDockIndex === idx }"
          @mouseenter="handleDockEnter(idx)"
        >
          <span class="dock-icon" :class="item.tone">
            <el-icon><component :is="item.icon" /></el-icon>
          </span>
          <span class="dock-label">{{ item.label }}</span>
          <div
            class="dock-tooltip"
            :class="{ visible: activeDockIndex === idx, instant: dockInstant }"
            role="tooltip"
          >
            {{ item.desc }}
          </div>
        </div>
      </footer>
    </main>
  </div>
</template>

<style scoped>
.apple-login-page {
  position: relative;
  min-height: 100vh;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 84px 20px 36px;
  overflow: hidden;
  background: var(--canvas-gradient);
}

.login-theme-float {
  position: fixed;
  top: 22px;
  right: 24px;
  z-index: 25;
}

/* ==================== 动态呼吸弥散极光背景（随主题实时联动） ==================== */
.ambient-layer {
  position: fixed;
  inset: 0;
  pointer-events: none;
  overflow: hidden;
  z-index: 0;
}

.ambient-grid {
  position: absolute;
  inset: 0;
  background-image: radial-gradient(rgba(var(--brand-rgb), 0.13) 1px, transparent 1px);
  background-size: 28px 28px;
  mask-image: radial-gradient(circle at 50% 48%, rgba(0, 0, 0, 0.45), transparent 76%);
  -webkit-mask-image: radial-gradient(circle at 50% 48%, rgba(0, 0, 0, 0.45), transparent 76%);
}

.ambient-canvas {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
}

.aurora-ribbon {
  position: absolute;
  width: 140vw;
  height: 260px;
  left: -20vw;
  border-radius: 50%;
  filter: blur(64px);
  opacity: 0.42;
  will-change: transform, opacity;
}

.ribbon-one {
  top: 10%;
  background: linear-gradient(
    90deg,
    transparent,
    var(--orb-1) 28%,
    var(--orb-2) 56%,
    var(--orb-3) 78%,
    transparent
  );
  animation: ribbon-drift-a 18s ease-in-out infinite alternate;
}

.ribbon-two {
  bottom: 12%;
  height: 220px;
  background: linear-gradient(
    90deg,
    transparent,
    var(--orb-4) 24%,
    var(--orb-1) 55%,
    var(--orb-2) 80%,
    transparent
  );
  animation: ribbon-drift-b 23s ease-in-out infinite alternate;
}

@keyframes ribbon-drift-a {
  0% {
    transform: translate3d(-6%, -18px, 0) rotate(-7deg) scaleY(1);
    opacity: 0.34;
  }
  50% {
    opacity: 0.52;
  }
  100% {
    transform: translate3d(6%, 26px, 0) rotate(5deg) scaleY(1.16);
    opacity: 0.38;
  }
}

@keyframes ribbon-drift-b {
  0% {
    transform: translate3d(7%, 20px, 0) rotate(6deg) scaleY(1.1);
    opacity: 0.3;
  }
  100% {
    transform: translate3d(-7%, -22px, 0) rotate(-6deg) scaleY(0.95);
    opacity: 0.48;
  }
}

.cursor-spotlight {
  --px: 50%;
  --py: 42%;
  position: absolute;
  inset: 0;
  background: radial-gradient(
    420px circle at var(--px) var(--py),
    rgba(var(--brand-accent-rgb), 0.17),
    rgba(var(--brand-rgb), 0.06) 38%,
    transparent 70%
  );
  opacity: 0;
  transition: opacity 280ms var(--ease-out);
}

.ambient-ripples {
  position: absolute;
  top: 50%;
  left: 50%;
  width: 0;
  height: 0;
}

.ripple-ring {
  position: absolute;
  top: 0;
  left: 0;
  width: 340px;
  height: 340px;
  border-radius: 50%;
  border: 1px solid rgba(var(--brand-rgb), 0.2);
  transform: translate(-50%, -50%) scale(0.75);
  opacity: 0;
  animation: ripple-expand 10.5s var(--ease-out) infinite;
}

.ripple-ring.r2 {
  animation-delay: 3.5s;
}

.ripple-ring.r3 {
  animation-delay: 7s;
}

@keyframes ripple-expand {
  0% {
    transform: translate(-50%, -50%) scale(0.72);
    opacity: 0;
  }
  18% {
    opacity: 0.42;
  }
  100% {
    transform: translate(-50%, -50%) scale(3.1);
    opacity: 0;
  }
}

.aurora-orb {
  position: absolute;
  border-radius: 50%;
  filter: blur(72px);
  will-change: transform;
  transition: transform 240ms var(--ease-out);
}

.orb-sky {
  width: 480px;
  height: 480px;
  top: -120px;
  left: -80px;
  background: radial-gradient(circle, var(--orb-1), transparent 70%);
}

.orb-indigo {
  width: 520px;
  height: 520px;
  top: -100px;
  right: -110px;
  background: radial-gradient(circle, var(--orb-2), transparent 70%);
}

.orb-ocean {
  width: 540px;
  height: 540px;
  bottom: -180px;
  left: 34%;
  background: radial-gradient(circle, var(--orb-3), transparent 72%);
}

.orb-rose {
  width: 380px;
  height: 380px;
  bottom: -80px;
  left: 6%;
  background: radial-gradient(circle, var(--orb-4), transparent 70%);
}

/* ==================== 顶部 Apple 灵动岛 ==================== */
.dynamic-island-wrap {
  position: fixed;
  top: 22px;
  left: 50%;
  transform: translateX(-50%);
  z-index: 20;
}

.dynamic-island {
  display: inline-flex;
  align-items: center;
  gap: 9px;
  height: 36px;
  padding: 0 16px;
  border-radius: 999px;
  background: var(--surface-card);
  backdrop-filter: blur(22px) saturate(185%);
  -webkit-backdrop-filter: blur(22px) saturate(185%);
  border: 1px solid var(--glass-border);
  box-shadow: var(--shadow-sm);
  color: var(--text-body);
  font-size: 12.5px;
  font-weight: 500;
  white-space: nowrap;
  transition:
    padding 240ms var(--ease-out),
    background-color 200ms ease,
    box-shadow 220ms var(--ease-out),
    transform 240ms var(--ease-out);
}

.dynamic-island.expanded {
  padding: 0 20px;
  background: var(--surface-card-strong);
  box-shadow: var(--shadow-md);
  transform: scale(1.03);
}

.island-pulse {
  width: 8px;
  height: 8px;
  flex-shrink: 0;
  border-radius: 50%;
  background: var(--brand);
  box-shadow: 0 0 0 0 rgba(var(--brand-rgb), 0.45);
  animation: island-breathe 2.4s ease-out infinite;
}

.dynamic-island.secure .island-pulse {
  background: #06b6d4;
}

.dynamic-island.busy .island-pulse {
  background: #10b981;
  animation-duration: 1s;
}

.island-text {
  letter-spacing: -0.01em;
}

/* Emil Blur-Mask 交叉淡变，避免文字切换重影 */
.island-blur-enter-active,
.island-blur-leave-active {
  transition:
    opacity 150ms var(--ease-out),
    filter 150ms var(--ease-out);
}

.island-blur-enter-from,
.island-blur-leave-to {
  opacity: 0;
  filter: blur(2px);
}

@keyframes island-breathe {
  0% {
    box-shadow: 0 0 0 0 rgba(var(--brand-rgb), 0.42);
  }
  70% {
    box-shadow: 0 0 0 8px rgba(var(--brand-rgb), 0);
  }
  100% {
    box-shadow: 0 0 0 0 rgba(var(--brand-rgb), 0);
  }
}

/* ==================== 居中液态玻璃主舞台 ==================== */
.login-stage {
  position: relative;
  z-index: 2;
  width: 100%;
  max-width: 446px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 20px;
  animation: stage-enter 280ms var(--ease-out) both;
}

@keyframes stage-enter {
  from {
    opacity: 0;
    transform: translateY(12px) scale(0.975);
  }
  to {
    opacity: 1;
    transform: translateY(0) scale(1);
  }
}

.liquid-card-wrap {
  position: relative;
  width: 100%;
  border-radius: 28px;
  padding: 1.5px;
  transition: transform 220ms var(--ease-out);
  will-change: transform;
}

.card-glow-ring {
  position: absolute;
  inset: -1px;
  border-radius: 29px;
  background: var(--ring-conic);
  opacity: 0.36;
  filter: blur(1px);
  transition: opacity 240ms var(--ease-out);
  animation: ring-spin 12s linear infinite;
}

@media (hover: hover) and (pointer: fine) {
  .liquid-card-wrap:hover .card-glow-ring {
    opacity: 0.72;
  }
}

.liquid-card-wrap.focused .card-glow-ring {
  opacity: 0.74;
}

@keyframes ring-spin {
  to {
    filter: blur(1px) hue-rotate(360deg);
  }
}

.liquid-card {
  position: relative;
  z-index: 1;
  width: 100%;
  padding: 36px 34px 28px;
  border-radius: 27px;
  background: var(--surface-card);
  backdrop-filter: blur(28px) saturate(190%);
  -webkit-backdrop-filter: blur(28px) saturate(190%);
  border: 1px solid var(--glass-border);
  box-shadow: var(--shadow-md);
  overflow: hidden;
}

.glass-specular {
  --gx: 50%;
  --gy: 24%;
  position: absolute;
  inset: 0;
  pointer-events: none;
  background: radial-gradient(
    360px circle at var(--gx) var(--gy),
    rgba(255, 255, 255, 0.42),
    rgba(var(--brand-accent-rgb), 0.08) 42%,
    transparent 70%
  );
  opacity: 0;
  transition: opacity 240ms var(--ease-out);
}

/* ==================== 动态 AI 能量球徽标 ==================== */
.brand-orb-header {
  position: relative;
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
  margin-bottom: 24px;
}

.ai-orb {
  position: relative;
  width: 64px;
  height: 64px;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 16px;
}

.ai-orb-ring {
  position: absolute;
  inset: 0;
  border-radius: 50%;
  transition:
    transform 240ms var(--ease-out),
    opacity 200ms ease;
}

.ring-a {
  background: var(--ring-conic);
  filter: blur(8px);
  opacity: 0.68;
  animation: orb-spin 7s linear infinite;
}

.ring-b {
  inset: 4px;
  border: 1.5px solid var(--glass-border);
  background: linear-gradient(145deg, var(--surface-card), var(--brand-soft));
}

.ai-orb.active .ring-a {
  transform: scale(1.12);
  opacity: 0.88;
}

.ai-orb.busy .ring-a {
  animation-duration: 1.4s;
  transform: scale(1.16);
}

.ai-orb-core {
  position: relative;
  z-index: 2;
  width: 46px;
  height: 46px;
  flex-shrink: 0;
  border-radius: 15px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  color: #ffffff;
  font-size: 16px;
  font-weight: 800;
  letter-spacing: 0.5px;
  background: var(--brand-gradient);
  box-shadow:
    0 10px 22px -4px rgba(var(--brand-rgb), 0.45),
    inset 0 1px 0 rgba(255, 255, 255, 0.4);
}

@keyframes orb-spin {
  to {
    transform: rotate(360deg);
  }
}

.brand-orb-header h1 {
  font-size: 21px;
  font-weight: 700;
  color: var(--text-primary);
  letter-spacing: -0.025em;
  line-height: 1.3;
  text-wrap: balance;
}

.brand-subtitle {
  margin-top: 6px;
  font-size: 13px;
  color: var(--app-muted);
}

/* ==================== iOS 分段切换（220ms ease-in-out，零弹跳噪音） ==================== */
.segmented-control {
  position: relative;
  display: grid;
  grid-template-columns: 1fr 1fr;
  padding: 4px;
  margin-bottom: 22px;
  border-radius: 14px;
  background: var(--surface-muted);
  border: 1px solid var(--glass-border);
  box-shadow: inset 0 1px 2px rgba(15, 23, 42, 0.06);
}

.segmented-thumb {
  position: absolute;
  top: 4px;
  left: 4px;
  width: calc(50% - 4px);
  height: calc(100% - 8px);
  border-radius: 10px;
  background: var(--surface-card-strong);
  box-shadow:
    0 3px 10px rgba(var(--brand-rgb), 0.16),
    0 1px 2px rgba(15, 23, 42, 0.06);
  transition: transform 220ms var(--ease-in-out);
}

.segmented-thumb.right {
  transform: translateX(100%);
}

.segmented-btn {
  position: relative;
  z-index: 1;
  height: 36px;
  border: none;
  background: transparent;
  color: var(--text-secondary);
  font-size: 14px;
  font-weight: 500;
  cursor: pointer;
  transition:
    color var(--duration-fast) ease,
    transform var(--duration-press) var(--ease-out);
}

.segmented-btn:active {
  transform: scale(0.97);
}

.segmented-btn.active {
  color: var(--brand);
  font-weight: 600;
}

/* ==================== 表单与过渡动效 ==================== */
.apple-form :deep(.el-form-item) {
  margin-bottom: 18px;
}

.apple-form :deep(.el-form-item__label) {
  font-size: 13px;
  font-weight: 500;
  color: var(--text-body);
  padding-bottom: 6px;
}

.apple-form :deep(.el-input__wrapper) {
  height: 44px;
  border-radius: 12px !important;
  background: var(--surface-input) !important;
}

.apple-form :deep(.el-input__wrapper.is-focus) {
  background: var(--surface-input-focus) !important;
}

.field-slide-enter-active,
.field-slide-leave-active {
  transition:
    opacity 200ms var(--ease-out),
    transform 200ms var(--ease-out),
    max-height 200ms var(--ease-out),
    margin-bottom 200ms var(--ease-out);
  overflow: hidden;
}

.field-slide-enter-from,
.field-slide-leave-to {
  opacity: 0;
  transform: translateY(-6px);
  max-height: 0;
  margin-bottom: 0;
}

.field-slide-enter-to,
.field-slide-leave-from {
  opacity: 1;
  transform: translateY(0);
  max-height: 92px;
}

.apple-submit-btn {
  width: 100%;
  height: 46px;
  margin-top: 6px;
  border-radius: 13px;
  font-size: 15px;
  font-weight: 600;
  letter-spacing: 0.01em;
  background: var(--brand-gradient);
  border: none;
  box-shadow:
    0 10px 24px -6px rgba(var(--brand-rgb), 0.44),
    inset 0 1px 0 rgba(255, 255, 255, 0.3);
  transition:
    transform var(--duration-press) var(--ease-out),
    box-shadow var(--duration-ui) var(--ease-out),
    filter var(--duration-fast) ease;
}

@media (hover: hover) and (pointer: fine) {
  .apple-submit-btn:hover {
    transform: translateY(-1px);
    filter: brightness(1.05);
    box-shadow:
      0 14px 28px -6px rgba(var(--brand-rgb), 0.5),
      inset 0 1px 0 rgba(255, 255, 255, 0.36);
  }
}

.apple-submit-btn:active {
  transform: scale(0.97);
}

.card-footer-hint {
  margin-top: 20px;
  padding-top: 16px;
  border-top: 1px solid var(--divider-soft);
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  font-size: 12.5px;
  color: var(--app-muted);
}

.demo-fill-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 5px 12px;
  border-radius: 999px;
  border: 1px solid var(--app-border);
  background: var(--surface-card);
  color: var(--text-secondary);
  font-size: 12px;
  cursor: pointer;
  transition:
    transform var(--duration-press) var(--ease-out),
    border-color var(--duration-fast) ease,
    background-color var(--duration-fast) ease,
    color var(--duration-fast) ease;
}

@media (hover: hover) and (pointer: fine) {
  .demo-fill-pill:hover {
    border-color: var(--brand-border);
    background: var(--surface-card-strong);
    color: var(--brand);
  }
}

.demo-fill-pill:active {
  transform: scale(0.97);
}

.demo-fill-pill code {
  padding: 1px 6px;
  border-radius: 6px;
  background: var(--brand-soft);
  color: var(--brand-deep);
  font-family: ui-monospace, Consolas, monospace;
}

/* ==================== 底部 macOS Dock 能力胶囊条 ==================== */
.capability-dock {
  display: flex;
  align-items: center;
  justify-content: center;
  flex-wrap: wrap;
  gap: 8px;
  padding: 8px 10px;
  border-radius: 18px;
  background: var(--surface-card);
  backdrop-filter: blur(20px) saturate(175%);
  -webkit-backdrop-filter: blur(20px) saturate(175%);
  border: 1px solid var(--glass-border);
  box-shadow: var(--shadow-sm);
}

.dock-pill {
  position: relative;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 6px 11px;
  border-radius: 12px;
  background: var(--surface-subtle);
  border: 1px solid var(--glass-border);
  color: var(--text-body);
  font-size: 12px;
  font-weight: 500;
  cursor: default;
  transition:
    transform 180ms var(--ease-out),
    background-color var(--duration-fast) ease,
    box-shadow 180ms var(--ease-out),
    color var(--duration-fast) ease;
}

@media (hover: hover) and (pointer: fine) {
  .dock-pill:hover {
    transform: translateY(-3px);
    background: var(--surface-card-strong);
    box-shadow: 0 8px 18px -6px rgba(var(--brand-rgb), 0.24);
    color: var(--text-primary);
  }
}

.dock-icon {
  width: 22px;
  height: 22px;
  flex-shrink: 0;
  border-radius: 7px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 13px;
}

.dock-icon.primary {
  background: var(--brand-soft);
  color: var(--brand);
}

.dock-icon.cyan {
  background: rgba(6, 182, 212, 0.14);
  color: #0891b2;
}

.dock-icon.emerald {
  background: rgba(16, 185, 129, 0.14);
  color: #059669;
}

.dock-icon.amber {
  background: rgba(245, 158, 11, 0.14);
  color: #d97706;
}

/* 遵循 Emil Tooltip 规范：transform-origin 锚定底部触发源，相邻项 instant 零延迟切换 */
.dock-tooltip {
  position: absolute;
  bottom: calc(100% + 10px);
  left: 50%;
  padding: 7px 12px;
  border-radius: 10px;
  background: rgba(15, 23, 42, 0.9);
  backdrop-filter: blur(12px);
  color: #f8fafc;
  font-size: 12px;
  font-weight: 400;
  white-space: nowrap;
  pointer-events: none;
  box-shadow: 0 10px 24px rgba(15, 23, 42, 0.24);

  transform-origin: bottom center;
  opacity: 0;
  visibility: hidden;
  transform: translate(-50%, 4px) scale(0.97);
  transition:
    opacity 125ms var(--ease-out),
    transform 125ms var(--ease-out),
    visibility 125ms;
}

.dock-tooltip.visible {
  opacity: 1;
  visibility: visible;
  transform: translate(-50%, 0) scale(1);
  transition:
    opacity 125ms var(--ease-out),
    transform 125ms var(--ease-out),
    visibility 0ms;
}

.dock-tooltip.instant {
  transition-duration: 0ms;
}

@media (max-width: 640px) {
  .login-theme-float {
    top: 14px;
    right: 14px;
  }

  .dynamic-island-wrap {
    top: 60px;
  }

  .apple-login-page {
    padding-top: 112px;
  }
}

@media (max-width: 520px) {
  .liquid-card {
    padding: 28px 22px 24px;
  }

  .capability-dock {
    width: 100%;
  }

  .dock-tooltip {
    display: none;
  }
}

@media (prefers-reduced-motion: reduce) {
  .aurora-orb,
  .aurora-ribbon,
  .ripple-ring,
  .card-glow-ring,
  .ring-a,
  .island-pulse,
  .login-stage {
    animation: none !important;
  }

  .liquid-card-wrap,
  .dynamic-island.expanded,
  .dock-pill:hover,
  .apple-submit-btn:hover,
  .apple-submit-btn:active,
  .demo-fill-pill:active,
  .segmented-btn:active {
    transform: none !important;
  }

  .dock-tooltip,
  .dock-tooltip.visible {
    transform: translate(-50%, 0);
  }
}

/* 「宣纸墨韵」登录页专属水墨书笺视觉：克制无霓虹，朱砂印章 + 双线宣纸信笺 */
.apple-login-page[data-view-theme='ink'] {
  background-color: #f5f1e8;
  background-image:
    radial-gradient(rgba(28, 25, 23, 0.05) 0.75px, transparent 0.75px),
    linear-gradient(180deg, #f8f4ec 0%, #efe9dc 100%);
  background-size: 16px 16px, 100% 100%;
}

.apple-login-page[data-view-theme='ink'] .aurora-ribbon,
.apple-login-page[data-view-theme='ink'] .card-glow-ring {
  opacity: 0 !important;
}

.apple-login-page[data-view-theme='ink'] .liquid-card {
  border-radius: 10px;
  background: #fcfaf4;
  backdrop-filter: none;
  -webkit-backdrop-filter: none;
  border: 1px solid rgba(36, 33, 29, 0.16);
  box-shadow:
    inset 0 0 0 5px #fcfaf4,
    inset 0 0 0 6px rgba(36, 33, 29, 0.07),
    0 20px 48px -18px rgba(28, 25, 23, 0.18);
}

.apple-login-page[data-view-theme='ink'] .ai-orb-core {
  border-radius: 7px;
  background: #b93a2b;
  font-family: var(--font-display);
  box-shadow:
    inset 0 0 0 2px rgba(252, 250, 244, 0.5),
    0 6px 16px -4px rgba(185, 58, 43, 0.32);
}

.apple-login-page[data-view-theme='ink'] .ring-a {
  opacity: 0.22;
}

.apple-login-page[data-view-theme='ink'] .brand-orb-header h1 {
  font-family: var(--font-display);
  font-size: 23px;
  letter-spacing: 0.01em;
}

.apple-login-page[data-view-theme='ink'] .segmented-control {
  border-radius: 8px;
}

.apple-login-page[data-view-theme='ink'] .segmented-thumb {
  border-radius: 5px;
}

.apple-login-page[data-view-theme='ink'] .apple-submit-btn {
  border-radius: 7px;
  background: #1c1917;
  box-shadow: 0 6px 16px -4px rgba(28, 25, 23, 0.26);
}

@media (hover: hover) and (pointer: fine) {
  .apple-login-page[data-view-theme='ink'] .apple-submit-btn:hover {
    background: #b93a2b;
    filter: none;
    box-shadow: 0 8px 20px -4px rgba(185, 58, 43, 0.32);
  }
}

.apple-login-page[data-view-theme='ink'] .capability-dock,
.apple-login-page[data-view-theme='ink'] .dynamic-island {
  border-radius: 8px;
  background: #fcfaf4;
  backdrop-filter: none;
  -webkit-backdrop-filter: none;
}

.apple-login-page[data-view-theme='ink'] .dock-pill {
  border-radius: 6px;
}

/* 「克劳德暖笺 · Claude」登录页：静谧暖白极简人文风格 */
.apple-login-page[data-view-theme='claude'] {
  background: #f6f5f0;
}

.apple-login-page[data-view-theme='claude'] .aurora-ribbon,
.apple-login-page[data-view-theme='claude'] .card-glow-ring {
  opacity: 0 !important;
}

.apple-login-page[data-view-theme='claude'] .liquid-card {
  border-radius: 22px;
  background: #ffffff;
  backdrop-filter: none;
  -webkit-backdrop-filter: none;
  border: 1px solid rgba(31, 30, 29, 0.1);
  box-shadow:
    0 2px 6px rgba(31, 30, 29, 0.04),
    0 22px 54px -20px rgba(31, 30, 29, 0.12);
}

.apple-login-page[data-view-theme='claude'] .ai-orb-core {
  border-radius: 14px;
  background: #c96442;
  font-family: var(--font-display);
  box-shadow: 0 8px 18px -6px rgba(201, 100, 66, 0.38);
}

.apple-login-page[data-view-theme='claude'] .ring-a {
  opacity: 0.18;
}

.apple-login-page[data-view-theme='claude'] .brand-orb-header h1 {
  font-family: var(--font-display);
  font-weight: 600;
  font-size: 24px;
}

.apple-login-page[data-view-theme='claude'] .apple-submit-btn {
  background: #c96442;
  box-shadow: 0 4px 12px -2px rgba(201, 100, 66, 0.32);
}

@media (hover: hover) and (pointer: fine) {
  .apple-login-page[data-view-theme='claude'] .apple-submit-btn:hover {
    background: #b85838;
    filter: none;
    box-shadow: 0 8px 18px -4px rgba(201, 100, 66, 0.36);
  }
}

.apple-login-page[data-view-theme='claude'] .capability-dock,
.apple-login-page[data-view-theme='claude'] .dynamic-island {
  background: #ffffff;
  backdrop-filter: none;
  -webkit-backdrop-filter: none;
  border-color: rgba(31, 30, 29, 0.1);
}

/* 「轻盈雾白 · WorkBuddy」登录页：清爽低饱和极简桌面工作台风格 */
.apple-login-page[data-view-theme='workbuddy'] {
  background: linear-gradient(180deg, #fafbfc 0%, #f3f5f9 100%);
}

.apple-login-page[data-view-theme='workbuddy'] .aurora-ribbon,
.apple-login-page[data-view-theme='workbuddy'] .card-glow-ring {
  opacity: 0 !important;
}

.apple-login-page[data-view-theme='workbuddy'] .liquid-card {
  border-radius: 18px;
  background: #ffffff;
  backdrop-filter: none;
  -webkit-backdrop-filter: none;
  border: 1px solid #e6e9ef;
  box-shadow:
    0 2px 6px rgba(16, 24, 40, 0.04),
    0 18px 44px -18px rgba(16, 24, 40, 0.1);
}

.apple-login-page[data-view-theme='workbuddy'] .ai-orb-core {
  border-radius: 13px;
  background: #181b20;
  box-shadow: 0 6px 16px -4px rgba(16, 24, 40, 0.24);
}

.apple-login-page[data-view-theme='workbuddy'] .ring-a {
  opacity: 0.16;
}

.apple-login-page[data-view-theme='workbuddy'] .apple-submit-btn {
  border-radius: 11px;
  background: #4f6ef7;
  box-shadow: 0 3px 10px -2px rgba(79, 110, 247, 0.28);
}

@media (hover: hover) and (pointer: fine) {
  .apple-login-page[data-view-theme='workbuddy'] .apple-submit-btn:hover {
    background: #3f5de5;
    filter: none;
    box-shadow: 0 6px 16px -4px rgba(79, 110, 247, 0.34);
  }
}

.apple-login-page[data-view-theme='workbuddy'] .capability-dock,
.apple-login-page[data-view-theme='workbuddy'] .dynamic-island {
  border-radius: 14px;
  background: #ffffff;
  backdrop-filter: none;
  -webkit-backdrop-filter: none;
  border-color: #e6e9ef;
}
</style>
