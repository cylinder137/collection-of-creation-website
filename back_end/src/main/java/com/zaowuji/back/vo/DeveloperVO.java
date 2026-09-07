package com.zaowuji.back.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 开发者信息 VO（不含密码）
 */
@Data
public class DeveloperVO {
    private Long id;
    private String username;
    /** 开发者署名 */
    private String nickname;
    /** 联系方式 */
    private String contact;
    /** 认证申请说明 */
    private String intro;
    /** 0待审核 1已通过 2已拒绝 */
    private Integer status;
    private String rejectReason;
    private LocalDateTime reviewedAt;
    private LocalDateTime createdAt;
    /** 名下产品数（管理后台列表用） */
    private Long productCount;
}
