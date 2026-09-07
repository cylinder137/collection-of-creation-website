-- ============================================================
-- 造物集官网数据库迁移脚本 V5：开发者认证 + 第三方产品归属
-- 背景：官网开放第三方开发者入驻。开发者提交认证申请，管理员审核通过后
--      可登录开发者中心自行上传/维护自己的软件产品进行发售。
--   developer：开发者账号 + 认证申请（BCrypt 密码；状态机：0待审 1通过 2拒绝）
--   product.developer_id：产品归属开发者（NULL = 造物集官方产品）
-- ============================================================

-- 1. 开发者表
CREATE TABLE `developer` (
  `id`            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `username`      VARCHAR(50)  NOT NULL                COMMENT '登录名（唯一）',
  `password`      VARCHAR(100) NOT NULL                COMMENT 'BCrypt 加密密码（禁止明文）',
  `nickname`      VARCHAR(50)  DEFAULT NULL            COMMENT '开发者署名（产品页展示）',
  `contact`       VARCHAR(100) DEFAULT NULL            COMMENT '联系方式（QQ/手机/邮箱，管理员联系用）',
  `intro`         TEXT                                 COMMENT '认证申请说明（想上架什么、软件介绍等）',
  `status`        TINYINT      NOT NULL DEFAULT 0      COMMENT '认证状态：0待审核 1已通过 2已拒绝',
  `reject_reason` VARCHAR(255) DEFAULT NULL            COMMENT '拒绝原因（拒绝时填写，展示给申请人）',
  `reviewed_at`   DATETIME     DEFAULT NULL            COMMENT '审核时间',
  `created_at`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '申请时间',
  `updated_at`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_developer_username` (`username`),
  CONSTRAINT `chk_developer_status` CHECK (`status` IN (0, 1, 2))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='开发者（认证申请 + 登录账号）';

-- 2. 产品表增加归属列（NULL=官方产品）
ALTER TABLE `product`
    ADD COLUMN `developer_id` BIGINT DEFAULT NULL COMMENT '归属开发者（NULL=造物集官方产品）' AFTER `code`,
    ADD KEY `idx_product_developer` (`developer_id`);
