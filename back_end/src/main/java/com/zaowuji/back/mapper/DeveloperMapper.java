package com.zaowuji.back.mapper;

import com.zaowuji.back.entity.Developer;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 开发者表 Mapper
 */
@Mapper
public interface DeveloperMapper {

    Developer selectById(@Param("id") Long id);

    Developer selectByUsername(@Param("username") String username);

    /** 全部开发者（管理后台，新申请在前） */
    List<Developer> selectAll();

    /** 新增（注册申请） */
    int insert(Developer developer);

    /** 更新认证状态与审核信息 */
    int updateReview(@Param("id") Long id,
                     @Param("status") Integer status,
                     @Param("rejectReason") String rejectReason);

    /** 重新申请（被拒后修改资料再次提交：资料更新 + 状态回到待审核） */
    int reapply(Developer developer);
}
