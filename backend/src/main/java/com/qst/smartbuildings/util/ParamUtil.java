package com.qst.smartbuildings.util;

import java.util.Map;

/**
 * 前端 POST 参数读取工具
 */
public final class ParamUtil {

    private ParamUtil() {
    }

    public static int page(Map<String, Object> params) {
        return Math.max(1, DbUtil.intVal(get(params, "page", "current"), 1));
    }

    public static int limit(Map<String, Object> params) {
        int limit = DbUtil.intVal(get(params, "limit", "size"), 10);
        return Math.min(Math.max(limit, 1), 200);
    }

    public static String str(Map<String, Object> params, String... keys) {
        Object value = get(params, keys);
        return value == null ? null : value.toString().trim();
    }

    public static Integer integer(Map<String, Object> params, String... keys) {
        Object value = get(params, keys);
        if (value == null || "".equals(value)) {
            return null;
        }
        return DbUtil.intVal(value, 0);
    }

    public static Object get(Map<String, Object> params, String... keys) {
        if (params == null) {
            return null;
        }
        for (String key : keys) {
            Object value = params.get(key);
            if (value != null && !"".equals(value)) {
                return value;
            }
        }
        return null;
    }

    public static boolean bool(Map<String, Object> params, String key, boolean def) {
        Object value = params == null ? null : params.get(key);
        if (value == null) {
            return def;
        }
        if (value instanceof Boolean b) {
            return b;
        }
        return "true".equalsIgnoreCase(value.toString()) || "1".equals(value.toString());
    }

    /** 模糊查询参数 */
    public static String like(String value) {
        return value == null || value.isBlank() ? null : "%" + value + "%";
    }
}
