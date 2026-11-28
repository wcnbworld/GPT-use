package com.requiem.pet;

import org.json.*;

/** JSON helpers for internal, already validated data (Android uses checked JSON exceptions). */
final class JsonData {
    static JSONObject object(Object... pairs) {
        JSONObject result = new JSONObject();
        try { for (int i = 0; i < pairs.length; i += 2) result.put((String)pairs[i], pairs[i + 1]); }
        catch (JSONException error) { throw new IllegalArgumentException("Invalid JSON data", error); }
        return result;
    }
    static JSONArray copy(JSONArray source) {
        try { return new JSONArray(source.toString()); }
        catch (JSONException error) { throw new IllegalStateException("Invalid internal array", error); }
    }
}
