package com.qst.smartbuildings.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@TableName("equipment_location")
public class EquipmentLocation implements Serializable {

    @TableId(value = "location_id", type = IdType.AUTO)
    private Integer locationId;
    private String locationCode;
    private String locationName;
    private Integer locationPid;
    private Integer sort;
    private LocalDateTime createTime;
    private Long createUserId;
    private LocalDateTime updateTime;
    private Long updateUserId;
}
