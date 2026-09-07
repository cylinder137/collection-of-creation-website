package com.zaowuji.back.dto;

import lombok.Data;

/**
 * 开发者认证申请入参（注册）
 */
@Data
public class DevRegisterParams {
    /** 登录名（字母/数字/下划线，3-20 位） */
    private String username;
    /** 密码（至少 6 位） */
    private String password;
    /** 开发者署名（展示在产品页） */
    private String nickname;
    /** 联系方式（QQ/手机/邮箱，管理员联系用） */
    private String contact;
    /** 认证申请说明 */
    private String intro;
}
