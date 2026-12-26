<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { Lock, User } from '@element-plus/icons-vue'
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
  return '/conversation'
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
    <section class="login-card">
      <div class="login-brand">
        <span class="login-mark">AI</span>
        <div>
          <h1>智能体开发与工具集成平台</h1>
          <p>{{ mode === 'login' ? '登录后开始管理 Agent 与对话' : '注册一个新账号' }}</p>
        </div>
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
          {{ mode === 'login' ? '登录' : '注册并登录' }}
        </el-button>
      </el-form>

      <div class="login-hint">
        <template v-if="mode === 'login'">默认演示账号：admin / 123456</template>
        <template v-else>已有账号？<el-link type="primary" :underline="false" @click="switchMode('login')">去登录</el-link></template>
      </div>
    </section>
  </div>
</template>

<style scoped>
.login-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
  background:
    radial-gradient(circle at 12% 18%, rgba(79, 70, 229, 0.16), transparent 42%),
    radial-gradient(circle at 88% 82%, rgba(124, 58, 237, 0.14), transparent 45%),
    #f5f7fb;
}

.login-card {
  width: 100%;
  max-width: 420px;
  padding: 36px 34px 28px;
  background: #ffffff;
  border: 1px solid #e9ecf5;
  border-radius: 18px;
  box-shadow: 0 20px 60px rgba(24, 39, 75, 0.1);
}

.login-brand {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 22px;
}

.login-mark {
  width: 44px;
  height: 44px;
  border-radius: 13px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  font-size: 16px;
  font-weight: 800;
  letter-spacing: 0.4px;
  background: linear-gradient(135deg, #4f46e5, #7c3aed);
  box-shadow: 0 8px 18px rgba(79, 70, 229, 0.28);
  flex-shrink: 0;
}

.login-brand h1 {
  font-size: 18px;
  font-weight: 700;
  color: #111827;
  letter-spacing: -0.2px;
}

.login-brand p {
  margin-top: 4px;
  color: #8a94a8;
  font-size: 12px;
}

.mode-switch {
  display: flex;
  gap: 6px;
  padding: 4px;
  margin-bottom: 18px;
  background: #f3f5fb;
  border-radius: 10px;
}

.mode-btn {
  flex: 1;
  height: 34px;
  border: none;
  border-radius: 8px;
  background: transparent;
  color: #5b6478;
  font-size: 14px;
  font-weight: 500;
  cursor: pointer;
  transition: all 0.15s ease;
}

.mode-btn.active {
  background: #ffffff;
  color: #4f46e5;
  font-weight: 600;
  box-shadow: 0 2px 8px rgba(24, 39, 75, 0.08);
}

.login-submit {
  width: 100%;
  margin-top: 6px;
}

.login-hint {
  margin-top: 18px;
  text-align: center;
  color: #9aa3b5;
  font-size: 12px;
}
</style>
