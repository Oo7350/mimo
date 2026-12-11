<template>
  <AuthLayout>
    <div class="auth-form">
      <h2 class="auth-form__title">
        <ShinyText
          text="欢迎回来"
          color="#0f172a"
          shine-color="#7c3aed"
          :speed="3"
        />
      </h2>
      <p class="auth-form__desc">登录你的 Mimo 账号，继续团队协作</p>

      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-position="top"
        class="auth-form__body"
        @keyup.enter="handleLogin"
      >
        <el-form-item label="用户名" prop="username">
          <el-input
            v-model="form.username"
            placeholder="请输入用户名"
            prefix-icon="User"
            size="large"
          />
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input
            v-model="form.password"
            type="password"
            placeholder="请输入密码"
            prefix-icon="Lock"
            show-password
            size="large"
          />
        </el-form-item>
        <el-form-item>
          <el-button
            type="primary"
            size="large"
            :loading="loading"
            class="auth-form__submit"
            @click="handleLogin"
          >
            登 录
          </el-button>
        </el-form-item>
      </el-form>

      <div class="auth-form__footer">
        还没有账号？
        <router-link to="/register">立即注册</router-link>
      </div>
    </div>
  </AuthLayout>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from "vue"
import { useRoute, useRouter } from "vue-router"
import { ElMessage } from "element-plus"
import { useUserStore } from "@/store/user"
import type { FormInstance, FormRules } from "element-plus"
import AuthLayout from "@/components/layout/AuthLayout.vue"
import ShinyText from "@/components/common/ShinyText.vue"

const userStore = useUserStore()
const formRef = ref<FormInstance>()
const loading = ref(false)

// 会话过期被踢回来时（request.ts 带 expired=1 整页跳过来），这里补一句原因：
// 不补的话，用户只看到自己突然回到了登录页，不知道为什么。
const route = useRoute()
const router = useRouter()
onMounted(() => {
  if (route.query.disabled) {
    // v2.22.38：账号被停用 —— 和"登录过期"不是一回事，别用同一句话糊过去
    ElMessage.error("账号已被停用，请联系管理员恢复后再登录")
    router.replace({ path: "/login" })
  } else if (route.query.expired) {
    ElMessage.warning("登录已过期，请重新登录")
    router.replace({ path: "/login" })
  }
})

const form = reactive({
  username: "",
  password: "",
})

const rules: FormRules = {
  username: [
    { required: true, message: "请输入用户名", trigger: "blur" },
    { min: 3, max: 50, message: "用户名长度 3-50 字符", trigger: "blur" },
  ],
  password: [
    { required: true, message: "请输入密码", trigger: "blur" },
    { min: 6, message: "密码至少 6 位", trigger: "blur" },
  ],
}

async function handleLogin() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  loading.value = true
  try {
    await userStore.login(form.username, form.password)
  } finally {
    loading.value = false
  }
}
</script>

<style scoped lang="scss">
.auth-form {
  &__title {
    font-size: 32px;
    font-weight: 800;
    color: var(--text-primary);
    letter-spacing: -0.8px;
    margin-bottom: 10px;
    line-height: 1.2;
  }

  &__desc {
    color: var(--text-secondary);
    font-size: 15px;
    margin-bottom: 36px;
    line-height: 1.6;
  }

  &__body {
    :deep(.el-form-item__label) {
      font-weight: 650;
      font-size: 13.5px;
      color: var(--text-primary);
      letter-spacing: -0.1px;
      padding-bottom: 8px;
    }
    :deep(.el-input) {
      .el-input__wrapper {
        border-radius: var(--border-radius-md);
        padding: 4px 16px;
        box-shadow: 0 0 0 1px var(--border-color);
        transition: border-color 0.15s;

        &:hover { border-color: var(--text-muted); }
        &.is-focus {
          border-color: var(--text-primary);
          box-shadow: none;
        }
      }
      .el-input__inner { height: 44px; font-size: 14.5px; }
    }
  }

  &__submit {
    width: 100%;
    height: 48px;
    font-size: 16px;
    font-weight: 700;
    border-radius: var(--border-radius-md);
    /* 原来用 --text-primary 当底色：暗色下它是近白色，白字压上去等于按钮消失 */
    background: var(--color-primary-solid);
    border: none;
    letter-spacing: 2px;
    color: #fff;
    transition: opacity 0.15s;

    &:hover { opacity: 0.85; }
    &:active { transform: scale(0.97); }
  }

  &__footer {
    text-align: center;
    margin-top: 28px;
    font-size: 14px;
    color: var(--text-secondary);

    a {
      font-weight: 700;
      margin-left: 4px;
      color: var(--color-primary);
      text-decoration: none;
      transition: all 0.2s ease;

      &:hover {
        color: var(--color-primary-dark);
        text-decoration: underline;
        text-underline-offset: 3px;
      }
    }
  }
}
</style>
