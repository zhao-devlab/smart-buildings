package com.qst.smartbuildings.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@TableName("spray_task")
public class SprayTask implements Serializable {

    @TableId(value = "id", type = IdType.AUTO)
    private Integer id;
    private String taskName;
    private LocalDateTime startTime;
    private LocalDateTime nextTime;
    private Integer duration;
    private Integer cycle;
    private Integer locationId;
    private String cycleUnit;
    private String isEnable;
    private LocalDateTime createTime;
}
