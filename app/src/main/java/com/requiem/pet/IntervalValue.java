package com.requiem.pet;

import org.json.JSONObject;

/** Seconds at every persistence/scheduling boundary; legacy settings were stored in minutes. */
public final class IntervalValue {
    public static final int MAX_SECONDS = 24 * 60 * 60;
    public static int requireSeconds(double seconds) {
        if (!Double.isFinite(seconds) || seconds != Math.floor(seconds) || seconds < 1 || seconds > MAX_SECONDS)
            throw new IllegalArgumentException("间隔需要在 1 秒到 24 小时之间，且为整秒数");
        return (int) seconds;
    }
    public static int legacyMinutes(int minutes, int fallbackMinutes) {
        return minutes >= 1 && minutes <= 1440 ? minutes * 60 : fallbackMinutes * 60;
    }
    public static int configSeconds(JSONObject config, String secondsKey, String legacyKey, int current) {
        if (!config.has(secondsKey) && !config.has(legacyKey)) return current;
        Object value = config.opt(config.has(secondsKey) ? secondsKey : legacyKey);
        if (!(value instanceof Number)) throw new IllegalArgumentException("请输入有效的发言间隔");
        return requireSeconds(((Number)value).doubleValue() * (config.has(secondsKey) ? 1 : 60));
    }
}
