# 造物集主页

#### 介绍
**大连造物集有限公司**官方项目仓库 —— 造物集官网，提供旗下各软件（如 coBrain 白板笔记编辑器、通讯录信息管理系统等）的展示与安装包下载服务，同时承接网页开发项目。

- 项目类型：课程设计项目（团队 6 人协作）
- 官网地址：https://collectionofcreations.uk
- 仓库地址：https://github.com/cylinder137/collection-of-creation-website.git

#### 业务模式（2026-09 起）
官网**只做产品展示与 exe 自解压安装包下载，不在网页端发售激活码、不显示价格**。购买与激活完全由桌面端驱动：
1. 用户从官网下载对应产品的安装包（exe 自解压格式，下载前需通过滑块拼图人机验证，无需注册、不留手机号）
2. 安装程序（管理员权限）在本机采集硬件指纹生成机器码，向后端发起购买下单
3. 管理员在隐藏后台（`/admin`，全站无任何入口链接）人工核验收款
4. 客户端提交机器码 → 后端 RSA 私钥签发激活码（绑定机器，换机失效）
5. 安装与每次产品启动均做激活校验（本地验签 + 可选在线核验，断网也能用）

> 📘 **思路转变背景**（为何从「网页端在线发售激活码」改为「桌面端闭环授权」）：见 `docs/激活码发售思路转变说明.md`
> 🔌 **客户端接入细节**（RSA 密钥体系 / 机器码规范 / 接口调用）：见 `docs/RSA与激活码接入文档.md`
> 📡 **全部接口文档（含 Base URL / 收款码 / 安装包直链 / 文件上传）**：见 `docs/API接口文档.md`

#### 技术栈
- **前端（front_end）**：Vue 3.5 + Vite 8 + TypeScript + Element Plus + Pinia + Vue Router（hash 模式）+ Axios
- **后端（back_end）**：Java 21 + Spring Boot 3.5 + MyBatis + MySQL 8 + Flyway
- **部署**：本机服务器 + Cloudflare Tunnel 内网穿透，域名 `collectionofcreations.uk`（Cloudflare 提供 HTTPS，无需国内备案）；`/api` 走后端 8080，静态资源由前端静态服务 8081 提供
- **激活码方案**：RSA 2048（SHA256withRSA）签名 + 机器码 SHA-256 绑定；管理端为无状态 RESTful（HMAC 令牌，每次请求回库核验）
- **AI 客服**：官网右下角悬浮窗，后端代理 DeepSeek 多轮对话；API Key 由环境变量注入，不落前端

#### 功能清单
1. 官网首页：公司介绍、产品矩阵（在售产品实时拉取）、安装与激活引导、网页开发服务、关于我们
2. 产品下载：滑块拼图人机验证（防脚本/爬虫）→ 通过后自动下载 exe 安装包，无需注册
3. 桌面端购买流程：客户端下单 → 扫码转账 → 管理员人工核验 → 客户端签发激活码
4. 激活码系统：机器码绑定签发、本地/在线验签、吊销管理
5. 开发者中心：开发者认证申请（人工审核）→ 登录后自助上传、上架发售
6. 管理后台（隐藏入口 `/admin`）：订单核验、买家用户管理、激活码吊销、产品管理与上下架、开发者认证审核
7. 反爬与安全：请求签名（X-Timestamp / X-Nonce / X-Sign）、敏感载荷编码传输、无头/自动化环境检测、网关限流

#### 开发规范（重要！全员必读）
1. **前后端开发日志只增不删**：每次改动代码后，必须在对应目录的 `DEVLOG.md`（front_end/DEVLOG.md 或 back_end/DEVLOG.md）追加本次改动记录（时间、改动内容、提交人）
2. **每次改动必须跟进**：改代码 → 更新 DEVLOG → git 提交 → 推送远程
3. **采用 GitHub Flow 分支策略**：
   - 每次开发任务从 `main` 新建分支：`feature/xxx`（如 `feature/login-page`）
   - 开发完成 → 提交 Pull Request → 负责人 review 通过后合并进 `main`
   - **合并后当场删除该 feature 分支**（本地 + 远程），不留残留分支
   - 下次开发任务再新建新分支，禁止长期复用/堆积分支
4. 项目路径保持纯英文，避免中文目录导致的工具链问题

#### 安装教程

1. 前端：`cd front_end && npm install && npm run dev`（http://localhost:5173）；`npm run build` 构建到 `dist/`；`npm run preview:quick` 一键预览
2. 后端：安装 JDK 21 + Maven，IDEA 打开 `back_end`，配置 MySQL 8 连接后启动（Spring Boot 默认 8080，Flyway 自动执行 `db/migration` 迁移）
3. AI 客服（可选）：设置环境变量 `DEEPSEEK_API_KEY`，未配置时客服不可用，不影响其余功能
4. 部署：nginx 配置见 `deploy/nginx/zaowuji.conf`，经 Cloudflare Tunnel 对外提供 HTTPS

#### 使用说明

1. 访客：打开官网 → 产品下载 → 滑块验证 → 下载安装包 → 安装后按客户端引导购买并激活
2. 开发者：右上角「开发者入驻」→ 提交认证申请 → 管理员审核 → 登录开发者中心自助上架产品
3. 管理员：访问隐藏入口 `/admin` 登录 → 核验订单、管理用户/激活码/产品、审核开发者认证
4. 产品更新：在后台重新上传安装包并更新产品信息即可，下载直链保持稳定

#### 参与贡献

1. Fork 本仓库
2. 从 `main` 新建 `feature/xxx` 分支（命名与上方开发规范一致）
3. 提交代码，并按开发规范同步追加对应 `DEVLOG.md`
4. 新建 Pull Request，review 通过后合并，合并后删除该 feature 分支

#### 目录结构

```
collection-of-creation-website/
├── front_end/              # 前端（Vue3 + Vite + TS），开发日志见 front_end/DEVLOG.md
├── front_end_mock_version/ # 前端 mock 版（静态数据演示）
├── back_end/               # 后端（Spring Boot 3.5），开发日志见 back_end/DEVLOG.md
│   ├── cert/               # 支付与 RSA 密钥
│   ├── sql/                # 数据库 schema
│   └── src/main/resources/db/migration/  # Flyway 版本化迁移
├── deploy/nginx/           # nginx 站点配置（zaowuji.conf）
├── tools/                  # 本地工具：license-checker / license_tool（激活码校验与签发）
├── docs/                   # 设计与接入文档
│   ├── API接口文档.md              # 总接口文档：Base URL / 公开+管理端接口 / 上传
│   ├── RSA与激活码接入文档.md      # 客户端接入：RSA 密钥体系 / 机器码 / 接口调用
│   └── 激活码发售思路转变说明.md   # 业务模式决策：网页发售 → 桌面端驱动激活
├── DEVELOPER_LOG.md        # 开发者入驻与环境记录
├── LICENSE_GUIDE.md        # 授权说明
└── README.md               # 项目说明与开发规范
```
