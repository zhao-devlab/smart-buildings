package com.qst.smartbuildings.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@TableName("ai_alert")
public class AiAlert implements Serializable {

    @TableId(value = "id", type = IdType.AUTO)
    private Integer id;
    private LocalDateTime alertTime;
    private String alertType;
    private String alertContent;
    private String alertImg;
    private String handleBy;
    private String handleContent;
    private LocalDateTime handleTime;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private Long updateUserId;
    private String alertStatus;
    private Integer equipmentId;
}
