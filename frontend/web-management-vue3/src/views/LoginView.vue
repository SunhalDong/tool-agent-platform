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

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const formRef = ref<FormInstance>()
const cardRef = ref<HTMLElement | null>(null)
const bgCanvasRef = ref<HTMLCanvasElement | null>(null)
const submitting = ref(false)
const mode = ref<'login' | 'register'>('login')
const focusedField = ref<'none' | 'username' | 'nickname' | 'password' | 'confirm'>('none')
const activeDockIndex = ref<number | null>(null)

const form = reactive({
  username: '',
  password: '',
  confirmPassword: '',
  nickname: '',
})

// 苹果级微视差、背景光标光晕与液态玻璃高光追踪
const pageMouse = reactive({ x: 0, y: 0, px: 50, py: 42, active: false })
const cardTilt = reactive({ rx: 0, ry: 0, gx: 50, gy: 24, active: false })
let rafId: number | null = null
let bgAnimFrame: number | null = null
let canvasPointer = { x: -9999, y: -9999, active: false }

function handlePageMouseMove(e: MouseEvent) {
  canvasPointer = { x: e.clientX, y: e.clientY, active: true }
  if (rafId !== null) return
  rafId = window.requestAnimationFrame(() => {
    const nx = (e.clientX / window.innerWidth - 0.5) * 2
    const ny = (e.clientY / window.innerHeight - 0.5) * 2
    pageMouse.x = Number((nx * 20).toFixed(2))
    pageMouse.y = Number((ny * 16).toFixed(2))
    pageMouse.px = Number(((e.clientX / window.innerWidth) * 100).toFixed(1))
    pageMouse.py = Number(((e.clientY / window.innerHeight) * 100).toFixed(1))
    pageMouse.active = true
    rafId = null
  })
}

function handlePageMouseLeave() {
  pageMouse.active = false
  canvasPointer = { x: -9999, y: -9999, active: false }
}

function handleCardMouseMove(e: MouseEvent) {
  const el = cardRef.value
  if (!el) return
  const rect = el.getBoundingClientRect()
  const px = (e.clientX - rect.left) / rect.width
  const py = (e.clientY - rect.top) / rect.height
  cardTilt.gx = Number((px * 100).toFixed(1))
  cardTilt.gy = Number((py * 100).toFixed(1))
  cardTilt.rx = Number(((0.5 - py) * 4.2).toFixed(2))
  cardTilt.ry = Number(((px - 0.5) * 4.8).toFixed(2))
  cardTilt.active = true
}

function handleCardMouseLeave() {
  cardTilt.rx = 0
  cardTilt.ry = 0
  cardTilt.gx = 50
  cardTilt.gy = 24
  cardTilt.active = false
}

// 轻量 60fps 青玉极光粒子节点网络（象征 Agent / MCP / Skill 协同连接）
interface BgParticle {
  x: number
  y: number
  vx: number
  vy: number
  r: number
  hue: string
  alpha: number
  phase: number
}

let resizeHandler: (() => void) | null = null

function initAmbientCanvas() {
  const canvas = bgCanvasRef.value
  if (!canvas) return
  if (window.matchMedia('(prefers-reduced-motion: reduce)').matches) return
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

  const palette = ['13, 148, 136', '20, 184, 166', '6, 182, 212', '16, 185, 129', '245, 158, 11']
  const count = Math.min(46, Math.max(24, Math.floor((width * height) / 34000)))
  const particles: BgParticle[] = Array.from({ length: count }, (_, idx) => ({
    x: Math.random() * width,
    y: Math.random() * height,
    vx: (Math.random() - 0.5) * 0.42,
    vy: (Math.random() - 0.5) * 0.36,
    r: 1.8 + Math.random() * 2.4,
    hue: palette[idx % palette.length]!,
    alpha: 0.25 + Math.random() * 0.32,
    phase: Math.random() * Math.PI * 2,
  }))

  let tick = 0
  const linkDist = 148
  const pointerDist = 185

  const render = () => {
    tick += 0.018
    ctx.clearRect(0, 0, width, height)

    for (let i = 0; i < particles.length; i++) {
      const p = particles[i]!
      p.x += p.vx
      p.y += p.vy

      // 柔和边界回绕
      if (p.x < -20) p.x = width + 20
      if (p.x > width + 20) p.x = -20
      if (p.y < -20) p.y = height + 20
      if (p.y > height + 20) p.y = -20

      // 鼠标接近时柔和向心微吸与提亮
      let boost = 0
      if (canvasPointer.active) {
        const dx = canvasPointer.x - p.x
        const dy = canvasPointer.y - p.y
        const dist = Math.hypot(dx, dy)
        if (dist > 16 && dist < pointerDist) {
          const factor = (1 - dist / pointerDist) * 0.014
          p.x += dx * factor
          p.y += dy * factor
          boost = 1 - dist / pointerDist
        }
      }

      // 粒子间连线
      for (let j = i + 1; j < particles.length; j++) {
        const q = particles[j]!
        const dx = p.x - q.x
        const dy = p.y - q.y
        const dist = Math.hypot(dx, dy)
        if (dist < linkDist) {
          const lineAlpha = (1 - dist / linkDist) * 0.16
          ctx.beginPath()
          ctx.moveTo(p.x, p.y)
          ctx.lineTo(q.x, q.y)
          ctx.strokeStyle = `rgba(13, 148, 136, ${lineAlpha.toFixed(3)})`
          ctx.lineWidth = 1
          ctx.stroke()
        }
      }

      // 鼠标与粒子之间的微光连线
      if (boost > 0) {
        ctx.beginPath()
        ctx.moveTo(p.x, p.y)
        ctx.lineTo(canvasPointer.x, canvasPointer.y)
        ctx.strokeStyle = `rgba(20, 184, 166, ${(boost * 0.24).toFixed(3)})`
        ctx.lineWidth = 1
        ctx.stroke()
      }

      // 呼吸光点
      const breathe = 0.78 + 0.22 * Math.sin(tick + p.phase)
      const radius = p.r * (1 + boost * 0.45)
      const alpha = Math.min(0.85, p.alpha * breathe + boost * 0.35)

      ctx.beginPath()
      ctx.arc(p.x, p.y, radius * 2.4, 0, Math.PI * 2)
      ctx.fillStyle = `rgba(${p.hue}, ${(alpha * 0.18).toFixed(3)})`
      ctx.fill()

      ctx.beginPath()
      ctx.arc(p.x, p.y, radius, 0, Math.PI * 2)
      ctx.fillStyle = `rgba(${p.hue}, ${alpha.toFixed(3)})`
      ctx.fill()
    }

    bgAnimFrame = window.requestAnimationFrame(render)
  }

  bgAnimFrame = window.requestAnimationFrame(render)
}

onMounted(() => {
  initAmbientCanvas()
})

onBeforeUnmount(() => {
  if (rafId !== null) window.cancelAnimationFrame(rafId)
  if (bgAnimFrame !== null) window.cancelAnimationFrame(bgAnimFrame)
  if (resizeHandler) window.removeEventListener('resize', resizeHandler)
})

const dockItems = [
  {
    label: 'Agent 编排',
    desc: '可视化提示词、模型参数与实时草稿调试',
    icon: Cpu,
    tone: 'blue',
  },
  {
    label: 'MCP 协议',
    desc: 'STDIO / SSE / HTTP 工具接入与精细授权',
    icon: Connection,
    tone: 'indigo',
  },
  {
    label: 'Skill 注入',
    desc: '在线编写或 ZIP 导入可复用任务技能规则',
    icon: Collection,
    tone: 'sky',
  },
  {
    label: '流式工作台',
    desc: 'Markdown 渲染与独立工具调用轨迹追踪',
    icon: ChatDotRound,
    tone: 'violet',
  },
]

// 顶部灵动岛（Dynamic Island）实时状态
const islandState = computed(() => {
  if (submitting.value) {
    return {
      expanded: true,
      tone: 'busy',
      text: mode.value === 'login' ? '正在安全验证身份...' : '正在为你创建工作台...',
    }
  }
  if (focusedField.value === 'password' || focusedField.value === 'confirm') {
    return {
      expanded: true,
      tone: 'secure',
      text: '端到端凭据校验 · 隐私输入保护中',
    }
  }
  if (form.username.trim()) {
    return {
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
      expanded: false,
      tone: 'idle',
      text: '新建 Agent Studio 工作台账号',
    }
  }
  return {
    expanded: false,
    tone: 'idle',
    text: 'Agent Studio · MCP & Skills Ready',
  }
})

const cardDynamicStyle = computed(() => ({
  '--gx': `${cardTilt.gx}%`,
  '--gy': `${cardTilt.gy}%`,
  transform: `perspective(1200px) rotateX(${cardTilt.rx}deg) rotateY(${cardTilt.ry}deg)`,
}))

const orbParallaxStyle = computed(() => ({
  '--mx': `${pageMouse.x}px`,
  '--my': `${pageMouse.y}px`,
  '--px': `${pageMouse.px}%`,
  '--py': `${pageMouse.py}%`,
}))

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
    :style="orbParallaxStyle"
    @mousemove="handlePageMouseMove"
    @mouseleave="handlePageMouseLeave"
  >
    <!-- 动态呼吸弥散极光 + 流动光带 + 涟漪环 + 交互粒子网络 -->
    <div class="ambient-layer" aria-hidden="true">
      <span class="aurora-ribbon ribbon-one" />
      <span class="aurora-ribbon ribbon-two" />
      <span class="aurora-orb orb-sky" />
      <span class="aurora-orb orb-indigo" />
      <span class="aurora-orb orb-ocean" />
      <span class="aurora-orb orb-rose" />
      <div class="cursor-spotlight" :class="{ active: pageMouse.active }" />
      <div class="ambient-ripples">
        <span class="ripple-ring r1" />
        <span class="ripple-ring r2" />
        <span class="ripple-ring r3" />
      </div>
      <div class="ambient-grid" />
      <canvas ref="bgCanvasRef" class="ambient-canvas" />
    </div>

    <!-- 顶部 Apple 灵动岛状态胶囊 -->
    <header class="dynamic-island-wrap">
      <div
        class="dynamic-island"
        :class="[islandState.tone, { expanded: islandState.expanded }]"
      >
        <span class="island-pulse" />
        <span class="island-text">{{ islandState.text }}</span>
      </div>
    </header>

    <!-- 居中液态玻璃主舞台 -->
    <main class="login-stage">
      <div
        ref="cardRef"
        class="liquid-card-wrap"
        :class="{ focused: focusedField !== 'none' || submitting }"
        :style="cardDynamicStyle"
        @mousemove="handleCardMouseMove"
        @mouseleave="handleCardMouseLeave"
      >
        <!-- Apple Intelligence 流动虹彩边框光环 -->
        <div class="card-glow-ring" aria-hidden="true" />

        <section class="liquid-card">
          <!-- 液态玻璃鼠标镜面高光层 -->
          <div
            class="glass-specular"
            :class="{ visible: cardTilt.active }"
            aria-hidden="true"
          />

          <!-- 动态呼吸 AI 能量徽标 -->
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

          <!-- iOS 风格弹性滑块切换 -->
          <div class="segmented-control" role="tablist" aria-label="登录或注册">
            <span
              class="segmented-thumb"
              :class="{ right: mode === 'register' }"
              aria-hidden="true"
            />
            <button
              type="button"
              role="tab"
              class="segmented-btn"
              :class="{ active: mode === 'login' }"
              @click="switchMode('login')"
            >
              登录
            </button>
            <button
              type="button"
              role="tab"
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

      <!-- 底部 macOS Dock 风格悬浮能力胶囊 -->
      <footer class="capability-dock" aria-label="平台核心能力">
        <div
          v-for="(item, idx) in dockItems"
          :key="item.label"
          class="dock-pill"
          :class="{ active: activeDockIndex === idx }"
          @mouseenter="activeDockIndex = idx"
          @mouseleave="activeDockIndex = null"
        >
          <span class="dock-icon" :class="item.tone">
            <el-icon><component :is="item.icon" /></el-icon>
          </span>
          <span class="dock-label">{{ item.label }}</span>
          <Transition name="tip-pop">
            <div v-if="activeDockIndex === idx" class="dock-tooltip">
              {{ item.desc }}
            </div>
          </Transition>
        </div>
      </footer>
    </main>
  </div>
</template>

<style scoped>
.apple-login-page {
  --mx: 0px;
  --my: 0px;
  position: relative;
  min-height: 100vh;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 84px 20px 36px;
  overflow: hidden;
  background: linear-gradient(155deg, #f2fbf9 0%, #eaf6f4 50%, #f5faf5 100%);
}

/* ==================== 动态呼吸弥散极光背景（翡翠青玉极光） ==================== */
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
  background-image: radial-gradient(rgba(13, 148, 136, 0.12) 1px, transparent 1px);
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

/* 流动极光丝带（macOS 动态壁纸灵感） */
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
    rgba(45, 212, 191, 0),
    rgba(45, 212, 191, 0.42) 28%,
    rgba(6, 182, 212, 0.36) 56%,
    rgba(16, 185, 129, 0.28) 78%,
    rgba(45, 212, 191, 0)
  );
  animation: ribbon-drift-a 18s ease-in-out infinite alternate;
}

.ribbon-two {
  bottom: 12%;
  height: 220px;
  background: linear-gradient(
    90deg,
    rgba(16, 185, 129, 0),
    rgba(251, 191, 36, 0.2) 24%,
    rgba(20, 184, 166, 0.34) 55%,
    rgba(6, 182, 212, 0.26) 80%,
    rgba(16, 185, 129, 0)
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
    transform: translate3d(6%, 26px, 0) rotate(5deg) scaleY(1.18);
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

/* 光标柔和极光追踪聚光 */
.cursor-spotlight {
  position: absolute;
  inset: 0;
  background: radial-gradient(
    420px circle at var(--px, 50%) var(--py, 42%),
    rgba(45, 212, 191, 0.18),
    rgba(6, 182, 212, 0.08) 38%,
    transparent 70%
  );
  opacity: 0;
  transition: opacity 0.4s ease;
}

.cursor-spotlight.active {
  opacity: 1;
}

/* 居中扩散的液态青玉涟漪环 */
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
  border: 1px solid rgba(13, 148, 136, 0.2);
  transform: translate(-50%, -50%) scale(0.75);
  opacity: 0;
  animation: ripple-expand 10.5s cubic-bezier(0.22, 1, 0.36, 1) infinite;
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
    opacity: 0.45;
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
}

.orb-sky {
  width: 480px;
  height: 480px;
  top: -120px;
  left: -80px;
  background: radial-gradient(circle, rgba(45, 212, 191, 0.34), rgba(45, 212, 191, 0) 70%);
  transform: translate3d(calc(var(--mx) * 0.9), calc(var(--my) * 0.9), 0);
  animation: orb-float-a 16s ease-in-out infinite alternate;
}

.orb-indigo {
  width: 520px;
  height: 520px;
  top: -100px;
  right: -110px;
  background: radial-gradient(circle, rgba(6, 182, 212, 0.28), rgba(6, 182, 212, 0) 70%);
  transform: translate3d(calc(var(--mx) * -0.8), calc(var(--my) * 0.8), 0);
  animation: orb-float-b 19s ease-in-out infinite alternate;
}

.orb-ocean {
  width: 540px;
  height: 540px;
  bottom: -180px;
  left: 34%;
  background: radial-gradient(circle, rgba(16, 185, 129, 0.24), rgba(16, 185, 129, 0) 72%);
  transform: translate3d(calc(var(--mx) * 0.5), calc(var(--my) * -0.7), 0);
  animation: orb-float-c 22s ease-in-out infinite alternate;
}

.orb-rose {
  width: 380px;
  height: 380px;
  bottom: -80px;
  left: 6%;
  background: radial-gradient(circle, rgba(251, 191, 36, 0.16), rgba(251, 191, 36, 0) 70%);
  transform: translate3d(calc(var(--mx) * -0.6), calc(var(--my) * -0.5), 0);
  animation: orb-float-a 20s ease-in-out infinite alternate-reverse;
}

@keyframes orb-float-a {
  0% {
    margin-top: 0;
    margin-left: 0;
    scale: 1;
  }
  100% {
    margin-top: 38px;
    margin-left: 44px;
    scale: 1.09;
  }
}

@keyframes orb-float-b {
  0% {
    margin-top: 0;
    margin-right: 0;
    scale: 1;
  }
  100% {
    margin-top: 46px;
    margin-right: 36px;
    scale: 1.12;
  }
}

@keyframes orb-float-c {
  0% {
    margin-bottom: 0;
    scale: 1;
  }
  100% {
    margin-bottom: 42px;
    scale: 1.08;
  }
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
  background: rgba(255, 255, 255, 0.72);
  backdrop-filter: blur(22px) saturate(185%);
  -webkit-backdrop-filter: blur(22px) saturate(185%);
  border: 1px solid rgba(255, 255, 255, 0.92);
  box-shadow:
    0 10px 30px -8px rgba(13, 148, 136, 0.18),
    inset 0 1px 0 rgba(255, 255, 255, 0.96);
  color: #1e293b;
  font-size: 12.5px;
  font-weight: 500;
  white-space: nowrap;
  transition: all 0.42s cubic-bezier(0.34, 1.56, 0.64, 1);
}

.dynamic-island.expanded {
  height: 40px;
  padding: 0 20px;
  background: rgba(255, 255, 255, 0.86);
  box-shadow:
    0 14px 36px -8px rgba(13, 148, 136, 0.24),
    inset 0 1px 0 #ffffff;
}

.island-pulse {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: #0d9488;
  box-shadow: 0 0 0 0 rgba(13, 148, 136, 0.45);
  animation: island-breathe 2.4s ease-out infinite;
  flex-shrink: 0;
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

@keyframes island-breathe {
  0% {
    box-shadow: 0 0 0 0 rgba(13, 148, 136, 0.42);
  }
  70% {
    box-shadow: 0 0 0 8px rgba(13, 148, 136, 0);
  }
  100% {
    box-shadow: 0 0 0 0 rgba(13, 148, 136, 0);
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
  gap: 22px;
  animation: stage-enter 0.65s cubic-bezier(0.22, 1, 0.36, 1) both;
}

@keyframes stage-enter {
  from {
    opacity: 0;
    transform: translateY(18px) scale(0.975);
  }
  to {
    opacity: 1;
    transform: translateY(0) scale(1);
  }
}

.liquid-card-wrap {
  --gx: 50%;
  --gy: 24%;
  position: relative;
  width: 100%;
  border-radius: 28px;
  padding: 1.5px;
  transition: transform 0.24s cubic-bezier(0.22, 1, 0.36, 1);
  will-change: transform;
}

/* Apple Intelligence 流动青玉极光边框 */
.card-glow-ring {
  position: absolute;
  inset: -1px;
  border-radius: 29px;
  background: conic-gradient(
    from 0deg,
    rgba(45, 212, 191, 0.6),
    rgba(13, 148, 136, 0.5),
    rgba(16, 185, 129, 0.55),
    rgba(251, 191, 36, 0.42),
    rgba(6, 182, 212, 0.52),
    rgba(45, 212, 191, 0.6)
  );
  opacity: 0.36;
  filter: blur(1px);
  transition: opacity 0.35s ease;
  animation: ring-spin 12s linear infinite;
}

.liquid-card-wrap:hover .card-glow-ring,
.liquid-card-wrap.focused .card-glow-ring {
  opacity: 0.72;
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
  background: rgba(255, 255, 255, 0.74);
  backdrop-filter: blur(28px) saturate(190%);
  -webkit-backdrop-filter: blur(28px) saturate(190%);
  border: 1px solid rgba(255, 255, 255, 0.9);
  box-shadow:
    0 28px 70px -16px rgba(13, 148, 136, 0.2),
    0 10px 24px -10px rgba(15, 23, 42, 0.08),
    inset 0 1px 0 rgba(255, 255, 255, 0.96);
  overflow: hidden;
}

/* 跟随鼠标的苹果液态玻璃反光 */
.glass-specular {
  position: absolute;
  inset: 0;
  pointer-events: none;
  background: radial-gradient(
    360px circle at var(--gx) var(--gy),
    rgba(255, 255, 255, 0.6),
    rgba(20, 184, 166, 0.06) 42%,
    transparent 70%
  );
  opacity: 0;
  transition: opacity 0.3s ease;
}

.glass-specular.visible {
  opacity: 1;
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
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 16px;
}

.ai-orb-ring {
  position: absolute;
  inset: 0;
  border-radius: 50%;
  transition: transform 0.4s cubic-bezier(0.34, 1.56, 0.64, 1);
}

.ring-a {
  background: conic-gradient(
    from 0deg,
    rgba(13, 148, 136, 0.74),
    rgba(45, 212, 191, 0.68),
    rgba(16, 185, 129, 0.74),
    rgba(251, 191, 36, 0.48),
    rgba(13, 148, 136, 0.74)
  );
  filter: blur(8px);
  opacity: 0.68;
  animation: orb-spin 7s linear infinite;
}

.ring-b {
  inset: 4px;
  border: 1.5px solid rgba(255, 255, 255, 0.85);
  background: linear-gradient(145deg, rgba(255, 255, 255, 0.58), rgba(20, 184, 166, 0.16));
  box-shadow: inset 0 1px 2px rgba(255, 255, 255, 0.9);
}

.ai-orb.active .ring-a {
  transform: scale(1.14);
  opacity: 0.88;
}

.ai-orb.busy .ring-a {
  animation-duration: 1.6s;
  transform: scale(1.18);
}

.ai-orb-core {
  position: relative;
  z-index: 2;
  width: 46px;
  height: 46px;
  border-radius: 15px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  color: #ffffff;
  font-size: 16px;
  font-weight: 800;
  letter-spacing: 0.5px;
  background: linear-gradient(135deg, #0f766e 0%, #0d9488 52%, #10b981 100%);
  box-shadow:
    0 10px 22px -4px rgba(13, 148, 136, 0.45),
    inset 0 1px 0 rgba(255, 255, 255, 0.42);
}

@keyframes orb-spin {
  to {
    transform: rotate(360deg);
  }
}

.brand-orb-header h1 {
  font-size: 21px;
  font-weight: 700;
  color: #0f172a;
  letter-spacing: -0.025em;
  line-height: 1.3;
}

.brand-subtitle {
  margin-top: 6px;
  font-size: 13px;
  color: #64748b;
}

/* ==================== iOS 弹性滑块切换 ==================== */
.segmented-control {
  position: relative;
  display: grid;
  grid-template-columns: 1fr 1fr;
  padding: 4px;
  margin-bottom: 22px;
  border-radius: 14px;
  background: rgba(217, 242, 237, 0.65);
  border: 1px solid rgba(255, 255, 255, 0.82);
  box-shadow: inset 0 1px 3px rgba(15, 23, 42, 0.05);
}

.segmented-thumb {
  position: absolute;
  top: 4px;
  left: 4px;
  width: calc(50% - 4px);
  height: calc(100% - 8px);
  border-radius: 10px;
  background: rgba(255, 255, 255, 0.96);
  box-shadow:
    0 4px 12px rgba(13, 148, 136, 0.15),
    0 1px 2px rgba(15, 23, 42, 0.06);
  transition: transform 0.36s cubic-bezier(0.34, 1.56, 0.64, 1);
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
  color: #475569;
  font-size: 14px;
  font-weight: 500;
  cursor: pointer;
  transition: color 0.2s ease;
}

.segmented-btn.active {
  color: #0d9488;
  font-weight: 600;
}

/* ==================== 表单与过渡动效 ==================== */
.apple-form :deep(.el-form-item) {
  margin-bottom: 18px;
}

.apple-form :deep(.el-form-item__label) {
  font-size: 13px;
  font-weight: 500;
  color: #334155;
  padding-bottom: 6px;
}

.apple-form :deep(.el-input__wrapper) {
  height: 44px;
  border-radius: 12px !important;
  background: rgba(255, 255, 255, 0.78) !important;
  box-shadow: 0 0 0 1px rgba(203, 213, 225, 0.68) inset !important;
}

.apple-form :deep(.el-input__wrapper.is-focus) {
  background: #ffffff !important;
  box-shadow:
    0 0 0 1.5px #0d9488 inset,
    0 0 0 4px rgba(13, 148, 136, 0.14) !important;
}

.field-slide-enter-active,
.field-slide-leave-active {
  transition: all 0.26s cubic-bezier(0.22, 1, 0.36, 1);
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
  background: linear-gradient(135deg, #0f766e 0%, #0d9488 52%, #10b981 100%);
  border: none;
  box-shadow:
    0 10px 24px -6px rgba(13, 148, 136, 0.44),
    inset 0 1px 0 rgba(255, 255, 255, 0.32);
  transition: transform 0.2s cubic-bezier(0.34, 1.56, 0.64, 1), box-shadow 0.2s ease, filter 0.2s ease;
}

.apple-submit-btn:hover {
  transform: translateY(-1px);
  filter: brightness(1.04);
  box-shadow:
    0 14px 28px -6px rgba(13, 148, 136, 0.5),
    inset 0 1px 0 rgba(255, 255, 255, 0.38);
}

.apple-submit-btn:active {
  transform: translateY(0) scale(0.985);
}

.card-footer-hint {
  margin-top: 20px;
  padding-top: 16px;
  border-top: 1px solid rgba(203, 213, 225, 0.45);
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  font-size: 12.5px;
  color: #64748b;
}

.demo-fill-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 5px 12px;
  border-radius: 999px;
  border: 1px solid rgba(203, 213, 225, 0.72);
  background: rgba(255, 255, 255, 0.72);
  color: #475569;
  font-size: 12px;
  cursor: pointer;
  transition: all 0.2s ease;
}

.demo-fill-pill:hover {
  border-color: rgba(20, 184, 166, 0.48);
  background: rgba(255, 255, 255, 0.96);
  color: #0d9488;
  transform: translateY(-1px);
}

.demo-fill-pill code {
  padding: 1px 6px;
  border-radius: 6px;
  background: rgba(13, 148, 136, 0.1);
  color: #0f766e;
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
  background: rgba(255, 255, 255, 0.62);
  backdrop-filter: blur(20px) saturate(175%);
  -webkit-backdrop-filter: blur(20px) saturate(175%);
  border: 1px solid rgba(255, 255, 255, 0.88);
  box-shadow:
    0 12px 32px -10px rgba(13, 148, 136, 0.15),
    inset 0 1px 0 rgba(255, 255, 255, 0.92);
}

.dock-pill {
  position: relative;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 6px 11px;
  border-radius: 12px;
  background: rgba(255, 255, 255, 0.62);
  border: 1px solid rgba(255, 255, 255, 0.82);
  color: #334155;
  font-size: 12px;
  font-weight: 500;
  cursor: default;
  transition: transform 0.28s cubic-bezier(0.34, 1.56, 0.64, 1), background-color 0.2s ease, box-shadow 0.2s ease;
}

.dock-pill:hover {
  transform: translateY(-4px) scale(1.04);
  background: rgba(255, 255, 255, 0.96);
  box-shadow: 0 8px 18px -6px rgba(13, 148, 136, 0.24);
  color: #0f172a;
}

.dock-icon {
  width: 22px;
  height: 22px;
  border-radius: 7px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 13px;
}

.dock-icon.blue {
  background: rgba(13, 148, 136, 0.13);
  color: #0d9488;
}

.dock-icon.indigo {
  background: rgba(6, 182, 212, 0.14);
  color: #0891b2;
}

.dock-icon.sky {
  background: rgba(16, 185, 129, 0.14);
  color: #059669;
}

.dock-icon.violet {
  background: rgba(217, 119, 6, 0.13);
  color: #b45309;
}

.dock-tooltip {
  position: absolute;
  bottom: calc(100% + 10px);
  left: 50%;
  transform: translateX(-50%);
  padding: 7px 12px;
  border-radius: 10px;
  background: rgba(15, 23, 42, 0.86);
  backdrop-filter: blur(12px);
  color: #f8fafc;
  font-size: 12px;
  font-weight: 400;
  white-space: nowrap;
  pointer-events: none;
  box-shadow: 0 10px 24px rgba(15, 23, 42, 0.2);
}

.tip-pop-enter-active,
.tip-pop-leave-active {
  transition: opacity 0.18s ease, transform 0.22s cubic-bezier(0.34, 1.56, 0.64, 1);
}

.tip-pop-enter-from,
.tip-pop-leave-to {
  opacity: 0;
  transform: translate(-50%, 4px) scale(0.95);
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
  .island-pulse {
    animation: none !important;
  }

  .liquid-card-wrap {
    transform: none !important;
  }
}
</style>
