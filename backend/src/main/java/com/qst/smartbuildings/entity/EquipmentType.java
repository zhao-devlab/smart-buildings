package com.qst.smartbuildings.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@TableName("equipment_type")
public class EquipmentType implements Serializable {

    @TableId(value = "type_id", type = IdType.AUTO)
    private Integer typeId;
    private String typeCode;
    private String typeName;
    private Integer typePid;
    private Integer sort;
    private LocalDateTime createTime;
    private Long createUserId;
    private LocalDateTime updateTime;
    private Long updateUserId;
}
