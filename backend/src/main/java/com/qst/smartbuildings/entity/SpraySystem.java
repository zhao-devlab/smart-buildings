package com.qst.smartbuildings.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@TableName("spray_system")
public class SpraySystem implements Serializable {

    @TableId(value = "id", type = IdType.AUTO)
    private Integer id;
    private Integer monitorPointId;
    private Integer locationId;
    private Integer equipmentId;
    private Integer triggerType;
    private String operationType;
    private String operationReason;
    private LocalDateTime operationTime;
}
