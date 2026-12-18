package com.qst.smartbuildings.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;

@Data
@TableName("device_camera")
public class DeviceCamera implements Serializable {

    @TableId(value = "id", type = IdType.AUTO)
    private Integer id;
    private Integer assetId;
    private String status;
    private String isEnable;
    private String wvpOpenUrl;
    private String aiMonitorType;
    private Integer sort;
}
