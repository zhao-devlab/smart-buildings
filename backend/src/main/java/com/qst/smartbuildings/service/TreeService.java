package com.qst.smartbuildings.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.qst.smartbuildings.entity.EquipmentLocation;
import com.qst.smartbuildings.entity.EquipmentType;
import com.qst.smartbuildings.mapper.EquipmentAssetsMapper;
import com.qst.smartbuildings.mapper.EquipmentLocationMapper;
import com.qst.smartbuildings.mapper.EquipmentTypeMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 设备类型 / 设备位置 树形管理
 */
@Service
public class TreeService {

    private final EquipmentTypeMapper typeMapper;
    private final EquipmentLocationMapper locationMapper;
    private final EquipmentAssetsMapper assetsMapper;

    public TreeService(EquipmentTypeMapper typeMapper, EquipmentLocationMapper locationMapper,
                       EquipmentAssetsMapper assetsMapper) {
        this.typeMapper = typeMapper;
        this.locationMapper = locationMapper;
        this.assetsMapper = assetsMapper;
    }

    public List<Map<String, Object>> typeTree() {
        List<EquipmentType> all = typeMapper.selectList(
                Wrappers.<EquipmentType>lambdaQuery().orderByAsc(EquipmentType::getSort, EquipmentType::getTypeId));
        Map<Integer, List<EquipmentType>> byParent = all.stream()
                .collect(Collectors.groupingBy(t -> t.getTypePid() == null ? 0 : t.getTypePid()));
        return buildTypeNodes(byParent, 0, all);
    }

    private List<Map<String, Object>> buildTypeNodes(Map<Integer, List<EquipmentType>> byParent, int pid,
                                                     List<EquipmentType> all) {
        List<Map<String, Object>> nodes = new ArrayList<>();
        for (EquipmentType type : byParent.getOrDefault(pid, List.of())) {
            Map<String, Object> node = new LinkedHashMap<>();
            node.put("id", type.getTypeId());
            node.put("typeId", type.getTypeId());
            node.put("label", type.getTypeName());
            node.put("typeName", type.getTypeName());
            node.put("code", type.getTypeCode());
            node.put("typeCode", type.getTypeCode());
            node.put("pid", type.getTypePid());
            node.put("sort", type.getSort());
            long assetCount = assetsMapper.selectCount(
                    Wrappers.lambdaQuery(com.qst.smartbuildings.entity.EquipmentAssets.class)
                            .eq(com.qst.smartbuildings.entity.EquipmentAssets::getTypeId, type.getTypeId()));
            node.put("assetCount", assetCount);
            node.put("children", buildTypeNodes(byParent, type.getTypeId(), all));
            nodes.add(node);
        }
        return nodes;
    }

    @Transactional
    public void saveType(EquipmentType type, Long userId) {
        if (type.getTypePid() == null) {
            type.setTypePid(0);
        }
        if (!StringUtils.hasText(type.getTypeCode())) {
            type.setTypeCode("T" + System.currentTimeMillis());
        }
        if (type.getSort() == null) {
            type.setSort(99);
        }
        if (type.getTypeId() == null) {
            type.setCreateTime(LocalDateTime.now());
            type.setCreateUserId(userId == null ? 1L : userId);
            typeMapper.insert(type);
        } else {
            type.setUpdateTime(LocalDateTime.now());
            type.setUpdateUserId(userId);
            typeMapper.updateById(type);
        }
    }

    @Transactional
    public void deleteType(Integer id) {
        Long children = typeMapper.selectCount(
                Wrappers.<EquipmentType>lambdaQuery().eq(EquipmentType::getTypePid, id));
        if (children != null && children > 0) {
            throw new IllegalArgumentException("该类型下存在子类型，无法删除");
        }
        Long assetCount = assetsMapper.selectCount(
                Wrappers.lambdaQuery(com.qst.smartbuildings.entity.EquipmentAssets.class)
                        .eq(com.qst.smartbuildings.entity.EquipmentAssets::getTypeId, id));
        if (assetCount != null && assetCount > 0) {
            throw new IllegalArgumentException("该类型下存在设备，无法删除");
        }
        typeMapper.deleteById(id);
    }

    /** 类型及其全部子孙 id */
    public List<Integer> typeIdsWithChildren(Integer typeId) {
        List<EquipmentType> all = typeMapper.selectList(Wrappers.emptyWrapper());
        Map<Integer, List<Integer>> byParent = new LinkedHashMap<>();
        all.forEach(t -> byParent.computeIfAbsent(t.getTypePid() == null ? 0 : t.getTypePid(),
                k -> new ArrayList<>()).add(t.getTypeId()));
        List<Integer> result = new ArrayList<>();
        collect(byParent, typeId, result);
        if (result.isEmpty()) {
            result.add(typeId);
        }
        return result;
    }

    private void collect(Map<Integer, List<Integer>> byParent, Integer id, List<Integer> result) {
        result.add(id);
        for (Integer child : byParent.getOrDefault(id, List.of())) {
            collect(byParent, child, result);
        }
    }

    public List<Map<String, Object>> locationTree() {
        List<EquipmentLocation> all = locationMapper.selectList(
                Wrappers.<EquipmentLocation>lambdaQuery()
                        .orderByAsc(EquipmentLocation::getSort, EquipmentLocation::getLocationId));
        Map<Integer, List<EquipmentLocation>> byParent = all.stream()
                .collect(Collectors.groupingBy(l -> l.getLocationPid() == null ? 0 : l.getLocationPid()));
        return buildLocationNodes(byParent, 0);
    }

    private List<Map<String, Object>> buildLocationNodes(Map<Integer, List<EquipmentLocation>> byParent, int pid) {
        List<Map<String, Object>> nodes = new ArrayList<>();
        for (EquipmentLocation location : byParent.getOrDefault(pid, List.of())) {
            Map<String, Object> node = new LinkedHashMap<>();
            node.put("id", location.getLocationId());
            node.put("locationId", location.getLocationId());
            node.put("label", location.getLocationName());
            node.put("locationName", location.getLocationName());
            node.put("code", location.getLocationCode());
            node.put("locationCode", location.getLocationCode());
            node.put("pid", location.getLocationPid());
            node.put("sort", location.getSort());
            node.put("children", buildLocationNodes(byParent, location.getLocationId()));
            nodes.add(node);
        }
        return nodes;
    }

    @Transactional
    public void saveLocation(EquipmentLocation location, Long userId) {
        if (location.getLocationPid() == null) {
            location.setLocationPid(0);
        }
        if (!StringUtils.hasText(location.getLocationCode())) {
            location.setLocationCode("L" + System.currentTimeMillis());
        }
        if (location.getSort() == null) {
            location.setSort(99);
        }
        if (location.getLocationId() == null) {
            location.setCreateTime(LocalDateTime.now());
            location.setCreateUserId(userId == null ? 1L : userId);
            locationMapper.insert(location);
        } else {
            location.setUpdateTime(LocalDateTime.now());
            location.setUpdateUserId(userId);
            locationMapper.updateById(location);
        }
    }

    @Transactional
    public void deleteLocation(Integer id) {
        Long children = locationMapper.selectCount(
                Wrappers.<EquipmentLocation>lambdaQuery().eq(EquipmentLocation::getLocationPid, id));
        if (children != null && children > 0) {
            throw new IllegalArgumentException("该位置下存在子位置，无法删除");
        }
        Long assetCount = assetsMapper.selectCount(
                Wrappers.lambdaQuery(com.qst.smartbuildings.entity.EquipmentAssets.class)
                        .eq(com.qst.smartbuildings.entity.EquipmentAssets::getLocationId, id));
        if (assetCount != null && assetCount > 0) {
            throw new IllegalArgumentException("该位置下存在设备，无法删除");
        }
        locationMapper.deleteById(id);
    }

    /** 位置及其全部子孙 id */
    public List<Integer> locationIdsWithChildren(Integer locationId) {
        List<EquipmentLocation> all = locationMapper.selectList(Wrappers.emptyWrapper());
        Map<Integer, List<Integer>> byParent = new LinkedHashMap<>();
        all.forEach(l -> byParent.computeIfAbsent(l.getLocationPid() == null ? 0 : l.getLocationPid(),
                k -> new ArrayList<>()).add(l.getLocationId()));
        List<Integer> result = new ArrayList<>();
        collect(byParent, locationId, result);
        if (result.isEmpty()) {
            result.add(locationId);
        }
        return result;
    }
}
