package com.qst.smartbuildings.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("equipment_monitor_point")
public class EquipmentMonitorPoint implements Serializable {

    @TableId(value = "id", type = IdType.AUTO)
    private Integer id;
    private String pointCode;
    private String pointName;
    private String deviceCode;
    private String monitorType;
    private String monitorSonType;
    private Integer equipmentId;
    private String statisticalType;
    private String unit;
    private String sort;
    private BigDecimal alarmUpper;
    private BigDecimal alarmLower;
    private BigDecimal warnUpper;
    private BigDecimal warnLower;
    private String isSpraySystem;
    private BigDecimal startSprayValue;
    private BigDecimal closeSprayValue;
    private LocalDateTime createTime;
    private Long createUserId;
    private LocalDateTime updateTime;
    private Long updateUserId;
    private Integer rangeTime;
    private String status;
    private String pointLocation;
}
