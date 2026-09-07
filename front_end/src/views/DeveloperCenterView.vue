<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { Plus, Upload, Picture, SwitchButton } from '@element-plus/icons-vue'
import { developerApi } from '@/api'
import { getDevToken, setDevToken } from '@/api/http'
import type { DeveloperProfile, Product, ProductInput } from '@/types'
import { DEVELOPER_STATUS } from '@/types'

/**
 * 开发者中心（/developer，官网内公开入口）
 *
 * 状态机：
 * - 未登录：申请入驻（注册，管理员审核后生效）/ 已有账号登录
 * - 待审核：查看审核进度
 * - 已拒绝：查看原因 → 修改资料重新提交
 * - 已通过：产品工作台（自助上传封面/收款码/安装包并维护发售）
 *
 * 说明：官网经 Cloudflare 公网隧道，单请求体上限约 100MB；
 * 安装包超过 90MB 请加管理员 QQ 3254328344，由管理员在本机后台上传代你发布。
 */

const ADMIN_QQ = '3254328344'
const MAX_PACKAGE_MB = 90

// ==================== 会话 ====================

type Phase = 'loading' | 'guest' | 'authed'
const phase = ref<Phase>('loading')
const profile = ref<DeveloperProfile | null>(null)

const isApproved = computed(() => profile.value?.status === 1)
const isPending = computed(() => profile.value?.status === 0)
const isRejected = computed(() => profile.value?.status === 2)

async function loadMe() {
  if (!getDevToken()) {
    phase.value = 'guest'
    return
  }
  try {
    profile.value = await developerApi.me()
    phase.value = 'authed'
  } catch {
    setDevToken(null)
    phase.value = 'guest'
  }
}

onMounted(loadMe)

function logout() {
  setDevToken(null)
  profile.value = null
  phase.value = 'guest'
  ElMessage.success('已退出登录')
}

// ==================== 登录 / 注册 ====================

const authMode = ref<'login' | 'register'>('login')

const loginFormRef = ref<FormInstance>()
const loginForm = reactive({ username: '', password: '' })
const loginRules: FormRules = {
  username: [{ required: true, message: '请输入登录名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }],
}
const loginLoading = ref(false)

async function handleLogin() {
  if (!loginFormRef.value) return
  const valid = await loginFormRef.value.validate().catch(() => false)
  if (!valid) return
  loginLoading.value = true
  try {
    const res = await developerApi.login(loginForm.username.trim(), loginForm.password)
    setDevToken(res.token)
    profile.value = await developerApi.me()
    phase.value = 'authed'
    if (profile.value.status === 1) {
      await loadProducts()
    }
    ElMessage.success('登录成功')
  } catch {
    /* 错误提示已由 http 层统一弹出 */
  } finally {
    loginLoading.value = false
  }
}

const regFormRef = ref<FormInstance>()
const regForm = reactive({
  username: '',
  password: '',
  nickname: '',
  contact: '',
  intro: '',
})
const regRules: FormRules = {
  username: [
    { required: true, message: '请输入登录名', trigger: 'blur' },
    { pattern: /^[A-Za-z0-9_]{3,20}$/, message: '3-20 位字母/数字/下划线', trigger: 'blur' },
  ],
  password: [
    { required: true, message: '请设置密码', trigger: 'blur' },
    { min: 6, max: 64, message: '密码长度需在 6-64 位之间', trigger: 'blur' },
  ],
  nickname: [{ required: true, message: '请填写开发者署名', trigger: 'blur' }],
  contact: [{ required: true, message: '请填写联系方式', trigger: 'blur' }],
  intro: [{ required: true, message: '请填写申请说明', trigger: 'blur' }],
}
const regLoading = ref(false)

async function handleRegister() {
  if (!regFormRef.value) return
  const valid = await regFormRef.value.validate().catch(() => false)
  if (!valid) return
  regLoading.value = true
  try {
    await developerApi.register({
      username: regForm.username.trim(),
      password: regForm.password,
      nickname: regForm.nickname.trim(),
      contact: regForm.contact.trim(),
      intro: regForm.intro.trim(),
    })
    ElMessage.success('申请已提交，请等待管理员审核')
    // 清空注册表单，切到登录 tab 提示用账号查询审核进度
    authMode.value = 'login'
    regForm.username = ''
    regForm.password = ''
    regForm.nickname = ''
    regForm.contact = ''
    regForm.intro = ''
  } catch {
    /* 已由 http 层提示 */
  } finally {
    regLoading.value = false
  }
}

// ==================== 被拒后重新申请 ====================

const reapplyFormRef = ref<FormInstance>()
const reapplyForm = reactive({ nickname: '', contact: '', intro: '' })
const reapplyRules: FormRules = {
  nickname: [{ required: true, message: '请填写开发者署名', trigger: 'blur' }],
  contact: [{ required: true, message: '请填写联系方式', trigger: 'blur' }],
  intro: [{ required: true, message: '请填写申请说明', trigger: 'blur' }],
}
const reapplyLoading = ref(false)
/** 重新申请表单是否展开 */
const reapplyVisible = ref(false)

function fillReapplyFromProfile() {
  reapplyForm.nickname = profile.value?.nickname ?? ''
  reapplyForm.contact = profile.value?.contact ?? ''
  reapplyForm.intro = profile.value?.intro ?? ''
  reapplyVisible.value = true
}

async function handleReapply() {
  if (!reapplyFormRef.value) return
  const valid = await reapplyFormRef.value.validate().catch(() => false)
  if (!valid) return
  reapplyLoading.value = true
  try {
    profile.value = await developerApi.reapply({
      nickname: reapplyForm.nickname.trim(),
      contact: reapplyForm.contact.trim(),
      intro: reapplyForm.intro.trim(),
    })
    ElMessage.success('已重新提交申请，请等待管理员审核')
  } catch {
    /* 已由 http 层提示 */
  } finally {
    reapplyLoading.value = false
  }
}

// ==================== 我的产品 ====================

const products = ref<Product[]>([])
const productsLoading = ref(false)

async function loadProducts() {
  productsLoading.value = true
  try {
    products.value = await developerApi.listMyProducts()
  } finally {
    productsLoading.value = false
  }
}

// ==================== 新建/编辑对话框 ====================

const PRODUCT_TITLES = { create: '发布新产品', edit: '编辑产品' } as const
/** 上架指引折叠面板 */
const howtoOpen = ref<string[]>(['howto'])
const productDialog = ref(false)
const productSaving = ref(false)
const editingId = ref<number | null>(null)
const productFormRef = ref<FormInstance>()
const productForm = reactive<ProductInput>({
  name: '',
  code: '',
  description: '',
  version: '',
  coverUrl: '',
  payQrUrl: '',
  downloadUrl: '',
  price: 0,
  status: 1,
  sort: 0,
})
const productRules: FormRules = {
  name: [{ required: true, message: '请输入产品名称', trigger: 'blur' }],
  code: [
    { required: true, message: '请输入产品编码', trigger: 'blur' },
    { pattern: /^[A-Za-z0-9_-]{1,64}$/, message: '仅限字母/数字/下划线/中划线（1-64位）', trigger: 'blur' },
  ],
  description: [{ required: true, message: '请输入产品简介', trigger: 'blur' }],
  price: [{ required: true, message: '请输入价格（0 表示免费）', trigger: 'blur' }],
}

function openCreate() {
  editingId.value = null
  Object.assign(productForm, {
    name: '',
    code: '',
    description: '',
    version: '',
    coverUrl: '',
    payQrUrl: '',
    downloadUrl: '',
    price: 0,
    status: 1,
    sort: 0,
  })
  productDialog.value = true
}

function openEdit(row: Product) {
  editingId.value = row.id
  Object.assign(productForm, {
    name: row.name,
    code: row.code,
    description: row.description ?? '',
    version: row.version ?? '',
    coverUrl: row.coverUrl ?? '',
    payQrUrl: '',
    downloadUrl: row.downloadUrl ?? '',
    price: row.price,
    status: row.status,
    sort: row.sort,
  })
  productDialog.value = true
}

async function saveProduct() {
  if (!productFormRef.value) return
  const valid = await productFormRef.value.validate().catch(() => false)
  if (!valid) return
  productSaving.value = true
  try {
    const data: ProductInput = { ...productForm }
    if (editingId.value == null) {
      await developerApi.createProduct(data)
      ElMessage.success('发布成功，产品已展示在官网')
    } else {
      await developerApi.updateProduct(editingId.value, data)
      ElMessage.success('已保存')
    }
    productDialog.value = false
    await loadProducts()
  } catch {
    /* 已由 http 层提示 */
  } finally {
    productSaving.value = false
  }
}

async function toggleStatus(row: Product) {
  const next = row.status === 1 ? 0 : 1
  try {
    await developerApi.setProductStatus(row.id, next)
    ElMessage.success(next === 1 ? '已上架' : '已下架')
    await loadProducts()
  } catch {
    /* 已由 http 层提示 */
  }
}

async function removeProduct(row: Product) {
  try {
    await ElMessageBox.confirm(
      `确认删除「${row.name}」？删除后官网立即下架。\n若该产品已有订单/激活码记录，系统会拒绝删除（可改为下架）。`,
      '删除产品',
      { type: 'warning', confirmButtonText: '确认删除', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  await developerApi.deleteProduct(row.id)
  ElMessage.success('已删除')
  await loadProducts()
}

// ==================== 文件上传（对话框内） ====================

const uploadingKind = ref<'cover' | 'qr' | 'package' | null>(null)

async function pickAndUpload(kind: 'cover' | 'qr' | 'package') {
  // 动态建 input[type=file]，避免常驻隐藏 input 的浏览器兼容问题
  const input = document.createElement('input')
  input.type = 'file'
  input.accept = kind === 'package'
    ? '.exe,.msi,.zip,.7z'
    : 'image/png,image/jpeg,image/webp,image/gif,image/svg+xml,.png,.jpg,.jpeg,.webp,.gif,.svg'
  input.onchange = async () => {
    const file = input.files?.[0]
    if (!file) return
    if (kind === 'package' && file.size > MAX_PACKAGE_MB * 1024 * 1024) {
      ElMessage.warning(
        `安装包超过 ${MAX_PACKAGE_MB}MB（公网隧道限制），请加管理员 QQ ${ADMIN_QQ}，由管理员在本机后台代为上传发布`,
      )
      return
    }
    uploadingKind.value = kind
    try {
      const { url } = await developerApi.uploadFile(file, kind)
      if (kind === 'cover') productForm.coverUrl = url
      else if (kind === 'qr') productForm.payQrUrl = url
      else productForm.downloadUrl = url
      ElMessage.success('上传成功')
    } catch {
      /* 已由 http 层提示 */
    } finally {
      uploadingKind.value = null
    }
  }
  input.click()
}

function clearUrl(kind: 'cover' | 'qr' | 'package') {
  if (kind === 'cover') productForm.coverUrl = ''
  else if (kind === 'qr') productForm.payQrUrl = ''
  else productForm.downloadUrl = ''
}

function fmtTime(v: string | null | undefined): string {
  if (!v) return '—'
  return v.replace('T', ' ').slice(0, 19)
}
</script>

<template>
  <div class="dev-center">
    <!-- ============ 顶栏横幅 ============ -->
    <section class="banner">
      <div class="container banner-inner">
        <div class="banner-copy">
          <span class="banner-eyebrow">DEVELOPER PROGRAM</span>
          <h1 class="banner-title">开发者中心</h1>
          <p class="banner-desc">
            把你的软件上架到造物集，面向全体访客分发。提交认证、审核通过后即可自助发布产品。
          </p>
          <div class="banner-steps">
            <div class="banner-step">
              <span class="banner-step-no">1</span>
              <span>提交开发者认证申请</span>
            </div>
            <div class="banner-step">
              <span class="banner-step-no">2</span>
              <span>管理员人工审核</span>
            </div>
            <div class="banner-step">
              <span class="banner-step-no">3</span>
              <span>自助上传软件 · 上架发售</span>
            </div>
          </div>
        </div>
      </div>
    </section>

    <section class="container dev-body">
      <!-- 加载中 -->
      <div v-if="phase === 'loading'" class="center-box">
        <el-skeleton :rows="4" animated style="width: 100%" />
      </div>

      <!-- ============ 未登录：申请 / 登录 ============ -->
      <div v-else-if="phase === 'guest'" class="center-box">
        <el-tabs v-model="authMode" class="auth-tabs" stretch>
          <el-tab-pane label="申请开发者认证" name="register">
            <p class="form-tip">
              填写资料提交认证申请，管理员审核通过后即可登录发布产品。请如实填写，便于我们联系你。
            </p>
            <el-form
              ref="regFormRef"
              :model="regForm"
              :rules="regRules"
              label-width="92px"
              class="auth-form"
            >
              <el-form-item label="登录名" prop="username">
                <el-input v-model="regForm.username" placeholder="3-20 位字母/数字/下划线，用于登录" maxlength="20" />
              </el-form-item>
              <el-form-item label="登录密码" prop="password">
                <el-input v-model="regForm.password" type="password" show-password placeholder="至少 6 位" maxlength="64" />
              </el-form-item>
              <el-form-item label="开发者署名" prop="nickname">
                <el-input v-model="regForm.nickname" placeholder="将展示在你的产品卡片上" maxlength="50" />
              </el-form-item>
              <el-form-item label="联系方式" prop="contact">
                <el-input v-model="regForm.contact" placeholder="QQ / 手机 / 邮箱，管理员联系你用" maxlength="100" />
              </el-form-item>
              <el-form-item label="申请说明" prop="intro">
                <el-input
                  v-model="regForm.intro"
                  type="textarea"
                  :rows="4"
                  maxlength="500"
                  show-word-limit
                  placeholder="介绍一下你自己和想上架的软件：名称、功能、目标用户、定价方式等"
                />
              </el-form-item>
              <el-form-item>
                <el-button type="primary" size="large" :loading="regLoading" @click="handleRegister">
                  提交认证申请
                </el-button>
              </el-form-item>
            </el-form>
            <el-alert
              type="info"
              :closable="false"
              show-icon
              title="审核期间无法登录？"
              description="提交申请后需等待管理员审核（一般 1-2 个工作日）。审核结果出来后，你可以用刚注册的账号登录查看进度与原因。"
            />
          </el-tab-pane>

          <el-tab-pane label="已有账号登录" name="login">
            <el-form
              ref="loginFormRef"
              :model="loginForm"
              :rules="loginRules"
              label-width="92px"
              class="auth-form"
            >
              <el-form-item label="登录名" prop="username">
                <el-input v-model="loginForm.username" placeholder="认证时填写的登录名" maxlength="20" />
              </el-form-item>
              <el-form-item label="密码" prop="password">
                <el-input v-model="loginForm.password" type="password" show-password placeholder="登录密码" @keyup.enter="handleLogin" />
              </el-form-item>
              <el-form-item>
                <el-button type="primary" size="large" :loading="loginLoading" @click="handleLogin">
                  登 录
                </el-button>
              </el-form-item>
            </el-form>
          </el-tab-pane>
        </el-tabs>
      </div>

      <!-- ============ 已登录 ============ -->
      <div v-else class="center-box">
        <!-- 顶部用户条 -->
        <div class="me-bar">
          <div class="me-info">
            <span class="me-avatar">{{ (profile?.nickname || profile?.username || 'D').slice(0, 1) }}</span>
            <div>
              <div class="me-name">
                {{ profile?.nickname || profile?.username }}
                <el-tag :type="DEVELOPER_STATUS[profile?.status ?? 0].type" size="small" effect="light" round>
                  {{ DEVELOPER_STATUS[profile?.status ?? 0].label }}
                </el-tag>
              </div>
              <div class="me-sub">
                登录名 {{ profile?.username }} · 申请于 {{ fmtTime(profile?.createdAt) }}
              </div>
            </div>
          </div>
          <el-button :icon="SwitchButton" plain @click="logout">退出登录</el-button>
        </div>

        <!-- ===== 待审核 ===== -->
        <el-result
          v-if="isPending"
          icon="info"
          title="认证申请审核中"
          sub-title="管理员正在人工审核你的申请（一般 1-2 个工作日）。审核通过后刷新本页即可进入产品工作台。如有疑问可联系管理员 QQ 3254328344。"
        >
          <template #extra>
            <el-button type="primary" @click="loadMe">刷新审核状态</el-button>
          </template>
        </el-result>

        <!-- ===== 已拒绝 ===== -->
        <div v-else-if="isRejected" class="rejected-box">
          <el-result
            icon="error"
            title="认证申请未通过"
            sub-title="可以修改资料后重新提交申请，或联系管理员 QQ 3254328344 咨询"
          >
            <template #extra>
              <el-button type="primary" @click="fillReapplyFromProfile">修改资料重新申请</el-button>
            </template>
          </el-result>
          <el-alert
            v-if="profile?.rejectReason"
            type="error"
            :closable="false"
            show-icon
            class="reject-reason"
          >
            <template #title>
              拒绝原因：{{ profile.rejectReason }}
            </template>
          </el-alert>
          <el-form
            v-if="reapplyVisible"
            ref="reapplyFormRef"
            :model="reapplyForm"
            :rules="reapplyRules"
            label-width="92px"
            class="auth-form"
          >
            <el-form-item label="开发者署名" prop="nickname">
              <el-input v-model="reapplyForm.nickname" maxlength="50" />
            </el-form-item>
            <el-form-item label="联系方式" prop="contact">
              <el-input v-model="reapplyForm.contact" maxlength="100" />
            </el-form-item>
            <el-form-item label="申请说明" prop="intro">
              <el-input v-model="reapplyForm.intro" type="textarea" :rows="4" maxlength="500" show-word-limit />
            </el-form-item>
            <el-form-item>
              <el-button type="primary" :loading="reapplyLoading" @click="handleReapply">重新提交申请</el-button>
              <el-button @click="reapplyVisible = false">取消</el-button>
            </el-form-item>
          </el-form>
        </div>

        <!-- ===== 已通过：产品工作台 ===== -->
        <template v-else>
          <div class="workbench">
            <!-- 上架指引 -->
            <el-alert type="warning" :closable="false" show-icon class="mb-16">
              <template #title>
                安装包超过 {{ MAX_PACKAGE_MB }}MB 或上传失败？公网隧道有大小限制——请加管理员 QQ {{ ADMIN_QQ }}，由管理员在本机后台上传代你发布，不影响产品展示。
              </template>
            </el-alert>

            <el-collapse class="howto-collapse" v-model="howtoOpen">
              <el-collapse-item name="howto" title="📦 发布后如何发售？">
                <p>
                  1. 产品上架后，会展示在官网「产品下载」区，访客可直接下载你的安装包；
                  2. 官网不代收交易款。若你的软件需要购买/激活，请在客户端内自行集成造物集激活接口
                  （安装包下载后即通过桌面端完成交易与激活，官网页面不展示价格）；
                  3. 定价与收款码由你在客户端内配置，产品资料中的「收款码」字段可在桌面端购买流程展示；
                  4. 请确保上传的软件合规、无病毒捆绑；违规产品管理员有权下架或删除。
                </p>
              </el-collapse-item>
            </el-collapse>

            <!-- 产品列表 -->
            <div class="list-head">
              <h3 class="list-title">我的产品（{{ products.length }}）</h3>
              <el-button type="primary" :icon="Plus" @click="openCreate">发布新产品</el-button>
            </div>

            <el-table
              v-loading="productsLoading"
              :data="products"
              class="prod-table"
              empty-text="还没有产品，点击右上角「发布新产品」开始"
            >
              <el-table-column label="产品" min-width="180">
                <template #default="{ row }">
                  <div class="prod-cell">
                    <span class="prod-logo">{{ row.name.slice(0, 1) }}</span>
                    <div>
                      <div class="prod-name">{{ row.name }}</div>
                      <div class="prod-sub">
                        {{ row.code }}<template v-if="row.version"> · v{{ row.version }}</template>
                      </div>
                    </div>
                  </div>
                </template>
              </el-table-column>
              <el-table-column label="状态" width="96">
                <template #default="{ row }">
                  <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small" effect="light">
                    {{ row.status === 1 ? '已上架' : '已下架' }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column label="安装包" width="120">
                <template #default="{ row }">
                  <span v-if="row.downloadUrl" class="ok-text">已上传</span>
                  <el-tooltip v-else content="联系管理员 QQ 代传，或编辑时自行上传（≤90MB）" placement="top">
                    <span class="warn-text">待补充</span>
                  </el-tooltip>
                </template>
              </el-table-column>
              <el-table-column label="操作" width="220" fixed="right">
                <template #default="{ row }">
                  <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
                  <el-button link :type="row.status === 1 ? 'warning' : 'success'" @click="toggleStatus(row)">
                    {{ row.status === 1 ? '下架' : '上架' }}
                  </el-button>
                  <el-button link type="danger" @click="removeProduct(row)">删除</el-button>
                </template>
              </el-table-column>
            </el-table>
          </div>
        </template>
      </div>
    </section>

    <!-- ============ 产品新建/编辑对话框 ============ -->
    <el-dialog
      v-model="productDialog"
      :title="editingId == null ? PRODUCT_TITLES.create : PRODUCT_TITLES.edit"
      width="640px"
      align-center
      destroy-on-close
      @closed="productFormRef?.clearValidate?.()"
    >
      <el-form ref="productFormRef" :model="productForm" :rules="productRules" label-width="92px">
        <el-form-item label="产品名称" prop="name">
          <el-input v-model="productForm.name" placeholder="如：某某工具箱" maxlength="100" />
        </el-form-item>
        <el-form-item label="产品编码" prop="code">
          <el-input
            v-model="productForm.code"
            placeholder="英文唯一编码，如 MyTool（创建后建议不要修改）"
            maxlength="64"
            :disabled="editingId != null"
          />
        </el-form-item>
        <el-form-item label="版本号" prop="version">
          <el-input v-model="productForm.version" placeholder="如 1.0.0（可留空）" maxlength="50" />
        </el-form-item>
        <el-form-item label="产品简介" prop="description">
          <el-input v-model="productForm.description" type="textarea" :rows="3" maxlength="500" show-word-limit
            placeholder="介绍功能与适用场景，会展示在官网产品卡片上" />
        </el-form-item>
        <el-form-item label="价格(元)" prop="price">
          <el-input-number v-model="productForm.price" :min="0" :max="999999" :precision="2" :step="10" />
          <span class="field-hint">仅客户端交易流程参考，官网首页不展示价格</span>
        </el-form-item>
        <el-form-item label="封面图" prop="coverUrl">
          <div class="upload-row">
            <img v-if="productForm.coverUrl" :src="productForm.coverUrl" class="cover-preview" alt="封面预览" />
            <el-button :icon="Upload" :loading="uploadingKind === 'cover'" @click="pickAndUpload('cover')">
              {{ productForm.coverUrl ? '重新上传' : '上传封面' }}
            </el-button>
            <el-button v-if="productForm.coverUrl" link type="danger" @click="clearUrl('cover')">移除</el-button>
          </div>
        </el-form-item>
        <el-form-item label="收款码" prop="payQrUrl">
          <div class="upload-row">
            <img v-if="productForm.payQrUrl" :src="productForm.payQrUrl" class="qr-preview" alt="收款码预览" />
            <el-button :icon="Picture" :loading="uploadingKind === 'qr'" @click="pickAndUpload('qr')">
              {{ productForm.payQrUrl ? '重新上传' : '上传收款码' }}
            </el-button>
            <el-button v-if="productForm.payQrUrl" link type="danger" @click="clearUrl('qr')">移除</el-button>
          </div>
        </el-form-item>
        <el-form-item label="安装包" prop="downloadUrl">
          <div class="upload-row upload-row--col">
            <div class="upload-row">
              <el-button :icon="Upload" type="primary" plain :loading="uploadingKind === 'package'" @click="pickAndUpload('package')">
                上传安装包（≤{{ MAX_PACKAGE_MB }}MB）
              </el-button>
              <el-button v-if="productForm.downloadUrl" link type="danger" @click="clearUrl('package')">移除</el-button>
            </div>
            <div v-if="productForm.downloadUrl" class="pkg-name">
              ✅ {{ productForm.downloadUrl.split('/').pop() }}
            </div>
            <div v-else class="pkg-empty">
              未上传。超过 {{ MAX_PACKAGE_MB }}MB 的安装包请加管理员 QQ {{ ADMIN_QQ }} 由后台代传
            </div>
          </div>
        </el-form-item>
        <el-form-item label="上架状态" prop="status">
          <el-switch
            v-model="productForm.status"
            :active-value="1"
            :inactive-value="0"
            active-text="立即上架"
            inactive-text="暂不上架"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="productDialog = false">取消</el-button>
        <el-button type="primary" :loading="productSaving" @click="saveProduct">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.banner {
  background:
    radial-gradient(1000px 420px at 15% -20%, rgba(79, 110, 247, 0.16), transparent 60%),
    radial-gradient(800px 380px at 90% 0%, rgba(168, 85, 247, 0.14), transparent 62%),
    var(--bg-page);
  border-bottom: 1px solid var(--border-color);
  padding: 48px 0 40px;
}

.banner-eyebrow {
  font-size: 13px;
  font-weight: 700;
  letter-spacing: 0.08em;
  color: var(--brand-color);
}

.banner-title {
  font-size: 36px;
  font-weight: 800;
  margin: 10px 0 12px;
}

.banner-desc {
  font-size: 15.5px;
  color: var(--text-secondary);
  max-width: 640px;
  line-height: 1.8;
}

.banner-steps {
  display: flex;
  gap: 26px;
  margin-top: 22px;
  flex-wrap: wrap;
}

.banner-step {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 14px;
  color: var(--text-secondary);
}

.banner-step-no {
  width: 22px;
  height: 22px;
  border-radius: 50%;
  background: var(--brand-gradient);
  color: #fff;
  font-size: 12px;
  font-weight: 700;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.dev-body {
  padding: 32px 0 72px;
}

.center-box {
  background: #fff;
  border: 1px solid var(--border-color);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-sm);
  padding: 32px;
}

.auth-tabs {
  max-width: 620px;
  margin: 0 auto;
}

.form-tip {
  font-size: 13.5px;
  color: var(--text-tertiary);
  margin: -4px 0 18px;
  line-height: 1.7;
}

.auth-form {
  margin-top: 8px;
}

.me-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding-bottom: 20px;
  border-bottom: 1px dashed var(--border-color);
  margin-bottom: 24px;
}

.me-info {
  display: flex;
  align-items: center;
  gap: 12px;
}

.me-avatar {
  width: 44px;
  height: 44px;
  border-radius: 12px;
  background: var(--brand-gradient);
  color: #fff;
  font-size: 18px;
  font-weight: 700;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.me-name {
  font-size: 17px;
  font-weight: 700;
  display: flex;
  align-items: center;
  gap: 8px;
}

.me-sub {
  font-size: 12.5px;
  color: var(--text-tertiary);
  margin-top: 2px;
}

.rejected-box .reject-reason {
  margin: 0 auto 20px;
  max-width: 560px;
}

.rejected-box .auth-form {
  max-width: 560px;
  margin: 0 auto;
}

.reapply-btn {
  display: block;
  margin: 0 auto 18px;
}

.workbench {
  min-height: 260px;
}

.mb-16 {
  margin-bottom: 16px;
}

.howto-collapse {
  margin-bottom: 22px;
  border: none;
}

.howto-collapse :deep(.el-collapse-item__header) {
  font-size: 14.5px;
  font-weight: 600;
}

.howto-collapse :deep(.el-collapse-item__content) {
  font-size: 13.5px;
  color: var(--text-secondary);
  line-height: 1.9;
}

.list-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 14px;
}

.list-title {
  font-size: 17px;
  font-weight: 700;
}

.prod-table {
  width: 100%;
}

.prod-cell {
  display: flex;
  align-items: center;
  gap: 10px;
}

.prod-logo {
  width: 36px;
  height: 36px;
  border-radius: 10px;
  background: var(--brand-gradient);
  color: #fff;
  font-size: 15px;
  font-weight: 700;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.prod-name {
  font-weight: 600;
  font-size: 14px;
}

.prod-sub {
  font-size: 12px;
  color: var(--text-tertiary);
}

.ok-text {
  color: var(--success-color, #52c41a);
  font-size: 13px;
}

.warn-text {
  color: #e6a23c;
  font-size: 13px;
  cursor: help;
}

.field-hint {
  margin-left: 12px;
  font-size: 12.5px;
  color: var(--text-tertiary);
}

.upload-row {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.upload-row--col {
  flex-direction: column;
  align-items: flex-start;
}

.cover-preview {
  width: 120px;
  height: 68px;
  object-fit: cover;
  border-radius: 8px;
  border: 1px solid var(--border-color);
}

.qr-preview {
  width: 68px;
  height: 68px;
  object-fit: cover;
  border-radius: 8px;
  border: 1px solid var(--border-color);
}

.pkg-name {
  font-size: 13px;
  color: var(--success-color, #52c41a);
}

.pkg-empty {
  font-size: 12.5px;
  color: var(--text-tertiary);
}

@media (max-width: 720px) {
  .banner-title {
    font-size: 28px;
  }

  .center-box {
    padding: 18px;
  }

  .me-bar {
    flex-direction: column;
    align-items: flex-start;
  }
}
</style>
