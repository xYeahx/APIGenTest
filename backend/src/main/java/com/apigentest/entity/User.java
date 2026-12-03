package com.apigentest.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户表实体
 */
@Data
@TableName("`user`")
public class User {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String username;

    /** 加密存储，不对外序列化 */
    @JsonIgnore
    private String password;

    private String nickname;

    /** 头像 URL（/uploads/...） */
    private String avatarUrl;

    private String email;

    /** 联系方式（手机号 / 微信等） */
    private String phone;

    /** 1 普通用户 / 2 管理员 */
    private Integer role;

    /** 1 启用 / 0 禁用 */
    private Integer status;

    /** 令牌版本：+1 后该用户已签发的 JWT 全部失效（退出登录 / 重置密码） */
    private Integer tokenVersion;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
