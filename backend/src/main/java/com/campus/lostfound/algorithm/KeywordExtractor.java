package com.campus.lostfound.algorithm;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 关键词提取工具
 * <p>
 * 中文文本没有天然空格分词，基础版本采用“文本规范化 + 二元组切分 + 停用词过滤”的简化方案，
 * 不引入额外的中文分词工具，符合课程设计中“关键词规范化及简单词库”的实现要求。
 */
public final class KeywordExtractor {

    private KeywordExtractor() {
    }

    /** 停用词：去掉描述中普遍出现、对区分物品没有帮助的词与二字组合 */
    private static final Set<String> STOP_WORDS = new LinkedHashSet<>(Arrays.asList(
            "的", "了", "在", "是", "和", "与", "及", "或", "有", "我", "他", "她", "它",
            "一个", "一张", "一副", "一把", "一串", "一本", "一支", "一件", "一只", "一条",
            "这个", "那个", "我们", "他们", "自己", "什么", "如果", "因为", "所以", "但是",
            "并且", "以及", "还有", "可以", "已经", "大约", "左右", "大概", "里面", "上面",
            "下面", "旁边", "时候", "地方", "东西", "物品", "相关", "进行", "使用", "非常",
            "丢失", "遗失", "丢失的", "捡到", "拾到", "捡拾", "发现", "看到", "遇见", "位于",
            "请", "谢谢", "麻烦", "联系", "希望", "可能", "应该", "记得", "原本", "当时"
    ));

    /** ASCII 单词或数字 */
    private static final Pattern ASCII_TOKEN = Pattern.compile("[a-z0-9]+");
    /** 连续中文片段 */
    private static final Pattern CJK_SEGMENT = Pattern.compile("[\\u4e00-\\u9fa5]+");

    /**
     * 文本规范化：去空白、统一全角字符与部分标点，转小写
     */
    public static String normalize(String text) {
        if (text == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(text.length());
        for (char c : text.toCharArray()) {
            if (Character.isWhitespace(c)) {
                continue;
            }
            // 全角转半角
            if (c == '\u3000') {
                continue;
            }
            if (c >= '\uFF01' && c <= '\uFF5E') {
                c = (char) (c - 0xFEE0);
            }
            if (Character.isLetterOrDigit(c)) {
                sb.append(Character.toLowerCase(c));
            } else {
                // 标点统一为空格，作为分词边界
                sb.append(' ');
            }
        }
        return sb.toString();
    }

    /**
     * 从若干文本中提取关键词集合（中文使用二元组，英文数字使用整词）
     */
    public static Set<String> extract(String... texts) {
        StringBuilder sb = new StringBuilder();
        for (String text : texts) {
            if (text != null && !text.isBlank()) {
                sb.append(text).append(' ');
            }
        }
        String normalized = normalize(sb.toString());
        Set<String> tokens = new LinkedHashSet<>();
        if (normalized.isBlank()) {
            return tokens;
        }

        Matcher ascii = ASCII_TOKEN.matcher(normalized);
        while (ascii.find()) {
            String word = ascii.group();
            if (word.length() >= 2) {
                tokens.add(word);
            }
        }

        Matcher cjk = CJK_SEGMENT.matcher(normalized);
        while (cjk.find()) {
            String segment = cjk.group();
            if (segment.length() == 1) {
                tokens.add(segment);
                continue;
            }
            for (int i = 0; i + 2 <= segment.length(); i++) {
                tokens.add(segment.substring(i, i + 2));
            }
        }

        tokens.removeIf(STOP_WORDS::contains);
        return tokens;
    }

    /**
     * Jaccard 相似度 |A ∩ B| / |A ∪ B|，返回 0-100 的百分制分数。
     * 两个集合都为空时返回 0，避免除零与虚高分数。
     */
    public static double jaccard(Set<String> a, Set<String> b) {
        if (a.isEmpty() || b.isEmpty()) {
            return 0D;
        }
        int intersection = 0;
        for (String token : a) {
            if (b.contains(token)) {
                intersection++;
            }
        }
        int union = a.size() + b.size() - intersection;
        if (union == 0) {
            return 0D;
        }
        return intersection * 100D / union;
    }

    /** 求两个集合的交集，保持 a 的顺序 */
    public static List<String> intersect(Set<String> a, Set<String> b) {
        List<String> result = new java.util.ArrayList<>();
        for (String token : a) {
            if (b.contains(token)) {
                result.add(token);
            }
        }
        return result;
    }
}
