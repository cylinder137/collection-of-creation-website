package com.zaowuji.back.dto;

import lombok.Data;

/**
 * 被拒后重新申请入参（更新资料，状态回到待审核）
 */
@Data
public class DevReapplyParams {
    /** 开发者署名（展示在产品页） */
    private String nickname;
    /** 联系方式 */
    private String contact;
    /** 认证申请说明 */
    private String intro;
}
