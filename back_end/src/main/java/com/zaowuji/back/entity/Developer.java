package com.zaowuji.back.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 开发者表：认证申请 + 登录账号
 * 认证状态 status：0待审核 1已通过 2已拒绝（reject_reason 展示给申请人）
 */
@Data
public class Developer {
    private Long id;
    private String username;
    /** BCrypt 加密密码（禁止明文） */
    private String password;
    /** 开发者署名（产品页展示） */
    private String nickname;
    /** 联系方式（QQ/手机/邮箱） */
    private String contact;
    /** 认证申请说明 */
    private String intro;
    /** 0待审核 1已通过 2已拒绝 */
    private Integer status;
    private String rejectReason;
    private LocalDateTime reviewedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
