package com.qst.smartbuildings.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@TableName("monitor_point_alert")
public class MonitorPointAlert implements Serializable {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Integer monitorPointId;
    private Integer equipmentId;
    private LocalDateTime createTime;
    private String monitorData;
    private String recoveryData;
    private LocalDateTime recoveryTime;
    private String content;
    private String monitorLog;
    private LocalDateTime handleTime;
    private String handleBy;
    private String handleMeasures;
    private String handleConclu;
    private String handleState;
    private String batchId;
    private LocalDateTime updateTime;
    private Long updateUserId;
    private String alertType;
    private String monitorAlertType;
}
