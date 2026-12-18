package com.qst.smartbuildings.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@TableName("admin_user")
public class AdminUser implements Serializable {

    @TableId(value = "user_id", type = IdType.AUTO)
    private Long userId;
    private String username;
    private String password;
    private String salt;
    private String img;
    private LocalDateTime createTime;
    private String realname;
    private String num;
    private String mobile;
    private String email;
    private Integer sex;
    private Integer deptId;
    private String post;
    private Integer status;
    private Long parentId;
    private LocalDateTime lastLoginTime;
    private String lastLoginIp;
    private Long oldUserId;
    private Integer tenantId;
    private Integer projectId;
}
