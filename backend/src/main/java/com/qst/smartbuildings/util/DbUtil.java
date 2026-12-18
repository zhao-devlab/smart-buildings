package com.qst.smartbuildings.util;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 数据库结果处理工具：下划线转驼峰、分页组装、类型转换
 */
public final class DbUtil {

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private DbUtil() {
    }

    /** Map key 下划线转驼峰 */
    public static Map<String, Object> camel(Map<String, Object> row) {
        if (row == null) {
            return null;
        }
        Map<String, Object> result = new LinkedHashMap<>();
        row.forEach((k, v) -> result.put(toCamel(k), normalize(v)));
        return result;
    }

    public static List<Map<String, Object>> camelList(List<Map<String, Object>> rows) {
        List<Map<String, Object>> result = new ArrayList<>();
        if (rows != null) {
            rows.forEach(r -> result.add(camel(r)));
        }
        return result;
    }

    private static String toCamel(String name) {
        if (name == null || !name.contains("_")) {
            return name;
        }
        StringBuilder sb = new StringBuilder();
        boolean upper = false;
        for (char c : name.toCharArray()) {
            if (c == '_') {
                upper = true;
            } else {
                sb.append(upper ? Character.toUpperCase(c) : Character.toLowerCase(c));
                upper = false;
            }
        }
        return sb.toString();
    }

    private static Object normalize(Object value) {
        if (value instanceof Timestamp ts) {
            return ts.toLocalDateTime().format(DATE_TIME);
        }
        if (value instanceof java.sql.Date d) {
            return d.toLocalDate().toString();
        }
        if (value instanceof LocalDateTime dt) {
            return dt.format(DATE_TIME);
        }
        if (value instanceof LocalDate d) {
            return d.toString();
        }
        if (value instanceof BigDecimal bd) {
            return bd.doubleValue();
        }
        return value;
    }

    /** 分页结构 */
    public static Map<String, Object> page(long total, int page, int limit, List<Map<String, Object>> rows) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("records", rows);
        result.put("total", total);
        result.put("current", page);
        result.put("size", limit);
        result.put("pages", limit > 0 ? (total + limit - 1) / limit : 0);
        return result;
    }

    public static int intVal(Object value, int def) {
        if (value == null || "".equals(value)) {
            return def;
        }
        if (value instanceof Number n) {
            return n.intValue();
        }
        try {
            return (int) Double.parseDouble(value.toString());
        } catch (Exception e) {
            return def;
        }
    }

    public static long longVal(Object value, long def) {
        if (value == null || "".equals(value)) {
            return def;
        }
        if (value instanceof Number n) {
            return n.longValue();
        }
        try {
            return Long.parseLong(value.toString());
        } catch (Exception e) {
            return def;
        }
    }

    public static double doubleVal(Object value, double def) {
        if (value == null || "".equals(value)) {
            return def;
        }
        if (value instanceof Number n) {
            return n.doubleValue();
        }
        try {
            return Double.parseDouble(value.toString());
        } catch (Exception e) {
            return def;
        }
    }

    public static String str(Object value) {
        return value == null ? null : value.toString();
    }
}
