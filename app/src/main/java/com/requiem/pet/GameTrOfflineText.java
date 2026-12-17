package com.requiem.pet;

import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pure-Java helpers for GAME TR offline mode: UI dictionary, safe OCR error correction, and fuzzy dedup. */
final class GameTrOfflineText {
    private static final Map<String, String> UI_DICT;
    private static final Map<String, String> RN_TO_M_WORDS;
    private static final Pattern WORD_TOKEN = Pattern.compile("[A-Za-z0-9|']+");
    private static final Pattern INTERNAL_ZERO = Pattern.compile("(?<=[A-Za-z])0+(?=[A-Za-z])");
    private static final Pattern PIPE_BEFORE_LETTER = Pattern.compile("(?<=\\s|^)\\|(?=[a-z])");
    private static final Pattern PIPE_INTERNAL = Pattern.compile("(?<=[A-Za-z])\\|(?=[A-Za-z])");
    private static final Pattern CONTRACTION_L = Pattern.compile("(?<=\\s|^)l('(m|ll|ve|d))\\b");
    private static final Pattern TRAILING_PUNCT = Pattern.compile("[.:!?]+$");

    static {
        Map<String, String> ui = new HashMap<>();
        ui.put("start", "开始");
        ui.put("continue", "继续");
        ui.put("new game", "新游戏");
        ui.put("load game", "读取存档");
        ui.put("save game", "保存游戏");
        ui.put("options", "选项");
        ui.put("settings", "设置");
        ui.put("exit", "退出");
        ui.put("quit", "退出");
        ui.put("ok", "确定");
        ui.put("okay", "好的");
        ui.put("cancel", "取消");
        ui.put("back", "返回");
        ui.put("yes", "是");
        ui.put("no", "否");
        ui.put("confirm", "确认");
        ui.put("retry", "重试");
        ui.put("restart", "重新开始");
        ui.put("resume", "继续");
        ui.put("pause", "暂停");
        ui.put("skip", "跳过");
        ui.put("next", "下一步");
        ui.put("prev", "上一步");
        ui.put("previous", "上一步");
        ui.put("play", "开始");
        ui.put("stop", "停止");
        ui.put("close", "关闭");
        ui.put("open", "打开");
        ui.put("accept", "接受");
        ui.put("decline", "拒绝");
        ui.put("apply", "应用");
        ui.put("reset", "重置");
        ui.put("default", "默认");
        ui.put("help", "帮助");
        ui.put("menu", "菜单");
        ui.put("main menu", "主菜单");
        ui.put("inventory", "背包");
        ui.put("items", "道具");
        ui.put("item", "道具");
        ui.put("equip", "装备");
        ui.put("equipment", "装备");
        ui.put("skills", "技能");
        ui.put("skill", "技能");
        ui.put("status", "状态");
        ui.put("stats", "属性");
        ui.put("quest", "任务");
        ui.put("quests", "任务");
        ui.put("map", "地图");
        ui.put("shop", "商店");
        ui.put("store", "商店");
        ui.put("buy", "购买");
        ui.put("sell", "出售");
        ui.put("craft", "制作");
        ui.put("upgrade", "升级");
        ui.put("talk", "对话");
        ui.put("use", "使用");
        ui.put("drop", "丢弃");
        ui.put("delete", "删除");
        ui.put("remove", "移除");
        ui.put("take", "拾取");
        ui.put("pick", "拾取");
        ui.put("fight", "战斗");
        ui.put("attack", "攻击");
        ui.put("defend", "防御");
        ui.put("run", "逃跑");
        ui.put("flee", "撤退");
        ui.put("heal", "治疗");
        ui.put("save", "存档");
        ui.put("load", "读档");
        ui.put("undo", "撤销");
        ui.put("done", "完成");
        ui.put("audio", "音频");
        ui.put("video", "画面");
        ui.put("graphics", "画质");
        ui.put("controls", "操作");
        ui.put("language", "语言");
        ui.put("credits", "制作人员");
        ui.put("loading", "加载中");
        ui.put("game over", "游戏结束");
        ui.put("victory", "胜利");
        ui.put("defeat", "失败");
        ui.put("press any key", "按任意键");
        ui.put("press start", "按开始键");
        // Common RPG/game stats & key labels
        ui.put("hp", "生命值");
        ui.put("mp", "魔法值");
        ui.put("sp", "体力值");
        ui.put("ep", "能量值");
        ui.put("atk", "攻击");
        ui.put("def", "防御");
        ui.put("matk", "魔攻");
        ui.put("mdef", "魔防");
        ui.put("spd", "速度");
        ui.put("agi", "敏捷");
        ui.put("str", "力量");
        ui.put("int", "智力");
        ui.put("dex", "灵巧");
        ui.put("vit", "体质");
        ui.put("luk", "幸运");
        ui.put("crt", "暴击");
        ui.put("crit", "暴击");
        ui.put("exp", "经验");
        ui.put("xp", "经验");
        ui.put("lv", "等级");
        ui.put("lvl", "等级");
        ui.put("esc", "退出键");
        ui.put("tab", "切换键");
        UI_DICT = Collections.unmodifiableMap(ui);

        Map<String, String> rnm = new HashMap<>();
        rnm.put("tirne", "time");
        rnm.put("narne", "name");
        rnm.put("rnenu", "menu");
        rnm.put("rnagic", "magic");
        rnm.put("rnap", "map");
        rnm.put("corne", "come");
        rnm.put("sorne", "some");
        rnm.put("frorn", "from");
        rnm.put("therne", "theme");
        rnm.put("garne", "game");
        rnm.put("rnan", "man");
        rnm.put("rnost", "most");
        rnm.put("rnore", "more");
        rnm.put("rnust", "must");
        rnm.put("itern", "item");
        rnm.put("iterns", "items");
        rnm.put("enerny", "enemy");
        rnm.put("arrnor", "armor");
        rnm.put("arnount", "amount");
        rnm.put("darnage", "damage");
        rnm.put("rnove", "move");
        rnm.put("rnoving", "moving");
        rnm.put("rny", "my");
        rnm.put("arne", "are");
        // Curated unambiguous 1->i/l game OCR confusions (never blindly mangle words like fight/will).
        rnm.put("p1ayer", "player");
        rnm.put("f1ght", "fight");
        rnm.put("k1ll", "kill");
        rnm.put("t1me", "time");
        rnm.put("l1fe", "life");
        rnm.put("w1th", "with");
        rnm.put("w1ll", "will");
        rnm.put("th1s", "this");
        rnm.put("sk1ll", "skill");
        rnm.put("1tem", "item");
        rnm.put("1tems", "items");
        rnm.put("he1p", "help");
        rnm.put("c1ose", "close");
        rnm.put("ex1t", "exit");
        RN_TO_M_WORDS = Collections.unmodifiableMap(rnm);
    }

    private GameTrOfflineText() {}

    /**
     * Returns an instant Chinese translation if the entire text (single word or every line of a menu)
     * hits the built-in game UI dictionary; otherwise returns null so the caller falls through to NMT.
     */
    static String lookupUiTerm(String text) {
        if (text == null) return null;
        String trimmed = text.trim();
        if (trimmed.isEmpty()) return null;
        String[] lines = trimmed.split("\\n");
        StringBuilder out = new StringBuilder();
        for (String raw : lines) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            String key = TRAILING_PUNCT.matcher(line).replaceAll("").trim().toLowerCase(Locale.ROOT);
            String zh = UI_DICT.get(key);
            if (zh == null) return null;
            if (out.length() > 0) out.append('\n');
            out.append(zh);
        }
        return out.length() == 0 ? null : out.toString();
    }

    /** Lightweight, conservative OCR confusion correction that preserves numbers, acronyms, and real words. */
    static String fixOcrNoise(String text) {
        if (text == null || text.isEmpty()) return "";
        String fixed = CONTRACTION_L.matcher(text).replaceAll("I$1");
        fixed = PIPE_BEFORE_LETTER.matcher(fixed).replaceAll("I");
        fixed = PIPE_INTERNAL.matcher(fixed).replaceAll("l");
        fixed = replaceRun(INTERNAL_ZERO, fixed, 'o');

        Matcher m = WORD_TOKEN.matcher(fixed);
        StringBuffer sb = new StringBuffer(fixed.length());
        while (m.find()) {
            String token = m.group();
            String lower = token.toLowerCase(Locale.ROOT);
            String replacement = RN_TO_M_WORDS.get(lower);
            if (replacement != null) {
                if (token.equals(token.toUpperCase(Locale.ROOT))) {
                    replacement = replacement.toUpperCase(Locale.ROOT);
                } else if (Character.isUpperCase(token.charAt(0))) {
                    replacement = Character.toUpperCase(replacement.charAt(0)) + replacement.substring(1);
                }
                m.appendReplacement(sb, Matcher.quoteReplacement(replacement));
            } else {
                m.appendReplacement(sb, Matcher.quoteReplacement(token));
            }
        }
        m.appendTail(sb);
        return sb.toString();
    }

    /** Normalizes text for exact/fuzzy deduplication. */
    static String normalize(String text) {
        if (text == null) return "";
        return text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "");
    }

    /**
     * Returns true when two OCR strings differ only by trivial flicker/noise
     * (e.g., 1 character mismatch on a short line, or >=90% similarity on longer sentences).
     */
    // Only accept known OCR confusions. Preserve quantities, signs and word boundaries.
    static boolean safeMatch(String a,String b) {
        if(a.equals(b)) return true;
        if(a.length()<6 || b.length()<6) return false;
        String x=fixOcrNoise(a).replaceAll("[.!?]+$","").replace('I','l');
        String y=fixOcrNoise(b).replaceAll("[.!?]+$","").replace('I','l');
        return x.equalsIgnoreCase(y);
    }

    static boolean isNearDuplicate(String a, String b) {
        String na = normalize(a), nb = normalize(b);
        if (na.isEmpty() || nb.isEmpty()) return false;
        if (na.equals(nb)) return true;
        int lenA = na.length(), lenB = nb.length();
        int maxLen = Math.max(lenA, lenB);
        int minLen = Math.min(lenA, lenB);
        if (maxLen < 6) return false;
        int allowed = Math.max(1, maxLen / 10); // >=90% similarity (at least 1 char)
        if (maxLen - minLen > allowed) return false;
        return levenshtein(na, nb, allowed) <= allowed;
    }


    private static String replaceRun(Pattern pattern, String input, char ch) {
        Matcher m = pattern.matcher(input);
        StringBuffer sb = new StringBuffer(input.length());
        while (m.find()) {
            char[] fill = new char[m.end() - m.start()];
            java.util.Arrays.fill(fill, ch);
            m.appendReplacement(sb, new String(fill));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private static int levenshtein(String a, String b, int maxDist) {
        int n = a.length(), m = b.length();
        int[] prev = new int[m + 1];
        int[] curr = new int[m + 1];
        for (int j = 0; j <= m; j++) prev[j] = j;
        for (int i = 1; i <= n; i++) {
            curr[0] = i;
            int rowMin = curr[0];
            char ca = a.charAt(i - 1);
            for (int j = 1; j <= m; j++) {
                int cost = ca == b.charAt(j - 1) ? 0 : 1;
                int v = Math.min(Math.min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
                curr[j] = v;
                if (v < rowMin) rowMin = v;
            }
            if (rowMin > maxDist) return maxDist + 1;
            int[] tmp = prev;
            prev = curr;
            curr = tmp;
        }
        return prev[m];
    }
}
