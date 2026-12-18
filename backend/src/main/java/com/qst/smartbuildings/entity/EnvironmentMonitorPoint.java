package com.qst.smartbuildings.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("environment_monitor_point")
public class EnvironmentMonitorPoint implements Serializable {

    @TableId(value = "id", type = IdType.AUTO)
    private Integer id;
    private String pointCode;
    private String pointName;
    private String deviceCode;
    private String unit;
    private BigDecimal alarmUpper;
    private BigDecimal alarmLower;
    private BigDecimal warnUpper;
    private BigDecimal warnLower;
    private LocalDateTime updateTime;
    private Long updateUserId;
}
