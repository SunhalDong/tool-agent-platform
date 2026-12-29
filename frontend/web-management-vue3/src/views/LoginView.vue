<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { Collection, Connection, Cpu, Lock, User } from '@element-plus/icons-vue'
import { useAuthStore } from '@/stores/auth'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const formRef = ref<FormInstance>()
const submitting = ref(false)
const mode = ref<'login' | 'register'>('login')
const form = reactive({
  username: '',
  password: '',
  confirmPassword: '',
  nickname: '',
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
  nickname: mode.value === 'register'
    ? [{ max: 100, message: '昵称长度不能超过 100', trigger: 'blur' }]
    : [],
}))

function switchMode(target: 'login' | 'register') {
  mode.value = target
  form.password = ''
  form.confirmPassword = ''
  formRef.value?.clearValidate()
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
  <div class="login-page">
    <div class="login-shell">
      <section class="login-hero">
        <div class="hero-badge">
          <span class="hero-dot" />
          Agent Studio Workspace
        </div>
        <div class="hero-brand">
          <span class="login-mark">AI</span>
          <div>
            <h1>智能体开发与工具集成平台</h1>
            <p>一站式编排对话智能体、挂载 MCP 工具协议与可复用 Skill 规则</p>
          </div>
        </div>

        <div class="hero-features">
          <div class="hero-feature">
            <div class="feature-icon indigo"><el-icon><Cpu /></el-icon></div>
            <div>
              <h3>可视化 Agent 编排与实时调试</h3>
              <p>灵活配置提示词、模型参数、深度思考与推荐引导问题，草稿阶段即可直接试聊。</p>
            </div>
          </div>
          <div class="hero-feature">
            <div class="feature-icon amber"><el-icon><Connection /></el-icon></div>
            <div>
              <h3>标准 MCP 工具协议集成</h3>
              <p>支持 STDIO / SSE / Streamable HTTP 接入，按工具粒度精细授权并实时追踪调用耗时。</p>
            </div>
          </div>
          <div class="hero-feature">
            <div class="feature-icon emerald"><el-icon><Collection /></el-icon></div>
            <div>
              <h3>可复用 Skill 技能包管理</h3>
              <p>支持在线编写与 ZIP 包导入，按优先级动态注入对话上下文，规范智能体执行流程。</p>
            </div>
          </div>
        </div>
      </section>

      <section class="login-card">
        <div class="card-heading">
          <h2>{{ mode === 'login' ? '欢迎回来' : '创建新账号' }}</h2>
          <p>{{ mode === 'login' ? '登录以进入你的智能体开发工作台' : '注册后即可创建专属 Agent 与 MCP 服务' }}</p>
        </div>

        <div class="mode-switch">
          <button
            type="button"
            class="mode-btn"
            :class="{ active: mode === 'login' }"
            @click="switchMode('login')"
          >
            登录
          </button>
          <button
            type="button"
            class="mode-btn"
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
          @submit.prevent="handleSubmit"
        >
          <el-form-item label="用户名" prop="username">
            <el-input
              v-model="form.username"
              :placeholder="mode === 'register' ? '请输入用户名（唯一）' : '请输入用户名'"
              :prefix-icon="User"
              autocomplete="username"
              @keyup.enter="handleSubmit"
            />
          </el-form-item>

          <el-form-item v-if="mode === 'register'" label="昵称（可选）" prop="nickname">
            <el-input v-model="form.nickname" placeholder="不填默认使用用户名" maxlength="100" />
          </el-form-item>

          <el-form-item label="密码" prop="password">
            <el-input
              v-model="form.password"
              type="password"
              show-password
              :placeholder="mode === 'register' ? '请输入密码（至少 6 位）' : '请输入密码'"
              :prefix-icon="Lock"
              :autocomplete="mode === 'register' ? 'new-password' : 'current-password'"
              @keyup.enter="handleSubmit"
            />
          </el-form-item>

          <el-form-item v-if="mode === 'register'" label="确认密码" prop="confirmPassword">
            <el-input
              v-model="form.confirmPassword"
              type="password"
              show-password
              placeholder="请再次输入密码"
              :prefix-icon="Lock"
              autocomplete="new-password"
              @keyup.enter="handleSubmit"
            />
          </el-form-item>

          <el-button
            type="primary"
            class="login-submit"
            :loading="submitting"
            @click="handleSubmit"
          >
            {{ mode === 'login' ? '立即登录' : '注册并登录' }}
          </el-button>
        </el-form>

        <div class="login-hint">
          <template v-if="mode === 'login'">
            默认演示账号：<code>admin</code> / <code>123456</code>
          </template>
          <template v-else>
            已有账号？<el-link type="primary" :underline="false" @click="switchMode('login')">去登录</el-link>
          </template>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.login-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 28px;
  background:
    radial-gradient(circle at 12% 16%, rgba(56, 189, 248, 0.28), transparent 38%),
    radial-gradient(circle at 86% 18%, rgba(129, 140, 248, 0.24), transparent 40%),
    radial-gradient(circle at 52% 90%, rgba(96, 165, 250, 0.2), transparent 44%),
    radial-gradient(circle at 16% 84%, rgba(244, 114, 182, 0.12), transparent 38%),
    linear-gradient(155deg, #f3f7ff 0%, #eaf1ff 50%, #f5f2ff 100%);
}

.login-shell {
  width: 100%;
  max-width: 1020px;
  display: grid;
  grid-template-columns: minmax(0, 1.15fr) minmax(368px, 430px);
  gap: 38px;
  align-items: center;
}

.login-hero {
  display: flex;
  flex-direction: column;
  gap: 24px;
  padding: 12px 8px;
}

.hero-badge {
  align-self: flex-start;
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 6px 14px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.72);
  backdrop-filter: blur(14px);
  border: 1px solid rgba(255, 255, 255, 0.9);
  color: #2563eb;
  font-size: 12px;
  font-weight: 600;
  box-shadow: 0 6px 20px -6px rgba(37, 99, 235, 0.16);
}

.hero-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #2563eb;
  box-shadow: 0 0 0 3px rgba(37, 99, 235, 0.2);
}

.hero-brand {
  display: flex;
  align-items: flex-start;
  gap: 15px;
}

.login-mark {
  width: 48px;
  height: 48px;
  border-radius: 15px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  color: #ffffff;
  font-size: 17px;
  font-weight: 800;
  letter-spacing: 0.4px;
  background: linear-gradient(135deg, #2563eb 0%, #3b82f6 55%, #6366f1 100%);
  box-shadow: 0 10px 26px rgba(37, 99, 235, 0.34), inset 0 1px 0 rgba(255, 255, 255, 0.35);
  flex-shrink: 0;
}

.hero-brand h1 {
  font-size: 27px;
  font-weight: 800;
  color: #0f172a;
  letter-spacing: -0.025em;
  line-height: 1.25;
}

.hero-brand p {
  margin-top: 8px;
  color: #475569;
  font-size: 14px;
  line-height: 1.65;
}

.hero-features {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.hero-feature {
  display: flex;
  align-items: flex-start;
  gap: 14px;
  padding: 15px 18px;
  border-radius: 16px;
  background: rgba(255, 255, 255, 0.62);
  backdrop-filter: blur(18px) saturate(160%);
  -webkit-backdrop-filter: blur(18px) saturate(160%);
  border: 1px solid rgba(255, 255, 255, 0.88);
  box-shadow: 0 8px 24px -10px rgba(37, 99, 235, 0.12), inset 0 1px 0 rgba(255, 255, 255, 0.9);
  transition: transform 0.18s ease, background-color 0.18s ease;
}

.hero-feature:hover {
  transform: translateY(-1px);
  background: rgba(255, 255, 255, 0.78);
}

.feature-icon {
  width: 38px;
  height: 38px;
  border-radius: 12px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 18px;
  flex-shrink: 0;
}

.feature-icon.indigo {
  background: rgba(37, 99, 235, 0.12);
  color: #2563eb;
}

.feature-icon.amber {
  background: rgba(245, 158, 11, 0.14);
  color: #d97706;
}

.feature-icon.emerald {
  background: rgba(16, 185, 129, 0.14);
  color: #059669;
}

.hero-feature h3 {
  font-size: 14px;
  font-weight: 600;
  color: #0f172a;
}

.hero-feature p {
  margin-top: 4px;
  font-size: 13px;
  color: #475569;
  line-height: 1.55;
}

.login-card {
  width: 100%;
  padding: 36px 34px 28px;
  background: rgba(255, 255, 255, 0.74);
  backdrop-filter: blur(24px) saturate(180%);
  -webkit-backdrop-filter: blur(24px) saturate(180%);
  border: 1px solid rgba(255, 255, 255, 0.9);
  border-radius: 22px;
  box-shadow:
    0 24px 60px -14px rgba(37, 99, 235, 0.18),
    0 6px 18px -6px rgba(15, 23, 42, 0.06),
    inset 0 1px 0 rgba(255, 255, 255, 0.95);
}

.card-heading {
  margin-bottom: 20px;
}

.card-heading h2 {
  font-size: 21px;
  font-weight: 700;
  color: #0f172a;
  letter-spacing: -0.02em;
}

.card-heading p {
  margin-top: 6px;
  font-size: 13px;
  color: #64748b;
}

.mode-switch {
  display: flex;
  gap: 6px;
  padding: 4px;
  margin-bottom: 20px;
  background: rgba(226, 236, 252, 0.58);
  border: 1px solid rgba(255, 255, 255, 0.72);
  border-radius: 12px;
}

.mode-btn {
  flex: 1;
  height: 36px;
  border: none;
  border-radius: 9px;
  background: transparent;
  color: #475569;
  font-size: 14px;
  font-weight: 500;
  cursor: pointer;
  transition: all 0.18s ease;
}

.mode-btn.active {
  background: rgba(255, 255, 255, 0.94);
  color: #2563eb;
  font-weight: 600;
  box-shadow: 0 3px 10px rgba(37, 99, 235, 0.12);
}

.login-submit {
  width: 100%;
  height: 44px;
  margin-top: 8px;
  font-size: 14px;
  font-weight: 600;
}

.login-hint {
  margin-top: 18px;
  padding-top: 14px;
  border-top: 1px solid rgba(203, 213, 225, 0.45);
  text-align: center;
  color: #64748b;
  font-size: 12px;
}

.login-hint code {
  padding: 2px 7px;
  border-radius: 6px;
  background: rgba(255, 255, 255, 0.85);
  border: 1px solid rgba(203, 213, 225, 0.55);
  color: #1e293b;
  font-family: ui-monospace, Consolas, monospace;
}

@media (max-width: 900px) {
  .login-shell {
    grid-template-columns: 1fr;
    max-width: 440px;
  }

  .login-hero {
    display: none;
  }
}
</style>
