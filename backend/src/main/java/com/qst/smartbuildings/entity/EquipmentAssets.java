package com.qst.smartbuildings.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("equipment_assets")
public class EquipmentAssets implements Serializable {

    @TableId(value = "asset_id", type = IdType.AUTO)
    private Integer assetId;
    private String assetCode;
    private String assetName;
    private Integer locationId;
    private Integer typeId;
    private String brand;
    private String specification;
    private String model;
    private String status;
    private Integer sort;
    private String level;
    private String factory;
    private LocalDate productionDate;
    private String supplier;
    private LocalDate supplyDate;
    private LocalDate acceptanceDate;
    private LocalDate installDate;
    private LocalDate startDate;
    private LocalDate scrapPre;
    private Integer serviceTerm;
    private LocalDate scrapDate;
    private LocalDate serviceDate;
    private Integer original;
    private Integer originalPre;
    private String assetPic;
    private String remarks;
    private LocalDateTime createTime;
    private Long createUserId;
    private LocalDateTime updateTime;
    private Long updateUserId;
    private Integer platform;
    private String planeCoordinate;
    private String planeCoordinatePc;
    private String platformEqCode;
    private LocalDateTime offlineDate;
    private String offlineStatus;
    private String openStatus;
}
