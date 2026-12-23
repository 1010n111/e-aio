package com.eaio.mdm.application.config;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.eaio.common.exception.BusinessException;
import com.eaio.mdm.api.MdmErrorCode;

public final class MdCodeRuleTemplate {

    private static final Pattern LITERAL = Pattern.compile("[A-Z0-9_-]+");
    private static final Pattern PREFIX_PATTERN = Pattern.compile("^[A-Z0-9_-]{1,16}$");
    private static final Pattern SEQ_TOKEN = Pattern.compile("^\\{SEQ:(\\d+)}$");
    private static final int MAX_CODE_LENGTH = 64;
    private static final int MAX_DATE_LENGTH = 8;

    private MdCodeRuleTemplate() {
    }

    public enum SegmentType { PREFIX, DATE, SEQ, LITERAL }

    public record Segment(SegmentType type, String value, int width) {
    }

    public record ParsedRule(String pattern, String prefix, String dateFormat, int seqLength,
            List<Segment> segments) {
    }

    public static ParsedRule parse(String pattern, String prefix, int seqLength) {
        String text = pattern == null ? null : pattern.trim();
        if (text == null || text.isEmpty()) {
            throw invalid("编码模板不能为空");
        }
        if (text.length() > MAX_CODE_LENGTH) {
            throw invalid("编码模板长度超过上限 64");
        }
        if (seqLength < 1 || seqLength > 12) {
            throw invalid("序列位数必须在 1–12 之间");
        }
        List<Segment> segments = new ArrayList<>();
        String dateFormat = "NONE";
        boolean hasPrefix = false;
        boolean hasDate = false;
        int seqCount = 0;
        int seqWidth = -1;
        int index = 0;
        while (index < text.length()) {
            char ch = text.charAt(index);
            if (ch == '{') {
                int end = text.indexOf('}', index);
                if (end < 0) {
                    throw invalid("编码模板花括号不匹配");
                }
                String token = text.substring(index, end + 1);
                if ("{PREFIX}".equals(token)) {
                    if (hasPrefix) {
                        throw invalid("{PREFIX} 至多出现一次");
                    }
                    hasPrefix = true;
                    segments.add(new Segment(SegmentType.PREFIX, token, 0));
                } else if ("{YYYY}".equals(token) || "{YYYYMM}".equals(token) || "{YYYYMMDD}".equals(token)) {
                    if (hasDate) {
                        throw invalid("日期片段至多出现一次");
                    }
                    hasDate = true;
                    dateFormat = token.substring(1, token.length() - 1);
                    segments.add(new Segment(SegmentType.DATE, dateFormat, 0));
                } else {
                    Matcher seq = SEQ_TOKEN.matcher(token);
                    if (seq.matches()) {
                        seqCount++;
                        seqWidth = Integer.parseInt(seq.group(1));
                        if (seqWidth < 1 || seqWidth > 12) {
                            throw invalid("序列位数必须在 1–12 之间");
                        }
                        segments.add(new Segment(SegmentType.SEQ, token, seqWidth));
                    } else {
                        throw invalid("编码模板包含非法片段: " + token);
                    }
                }
                index = end + 1;
            } else if (ch == '}') {
                throw invalid("编码模板花括号不匹配");
            } else {
                int start = index;
                while (index < text.length() && text.charAt(index) != '{' && text.charAt(index) != '}') {
                    index++;
                }
                String literal = text.substring(start, index);
                if (!LITERAL.matcher(literal).matches()) {
                    throw invalid("编码模板包含非法字面量: " + literal);
                }
                segments.add(new Segment(SegmentType.LITERAL, literal, 0));
            }
        }
        if (seqCount != 1 || seqWidth != seqLength) {
            throw invalid("{SEQ:n} 必须恰好出现一次且与序列位数一致");
        }
        if (!hasPrefix && !hasDate && seqCount == 0) {
            throw invalid("编码模板至少包含一个非字面量片段");
        }
        String normalizedPrefix = null;
        if (hasPrefix) {
            String candidate = prefix == null ? null : prefix.trim();
            if (candidate == null || !PREFIX_PATTERN.matcher(candidate).matches()) {
                throw invalid("规则前缀非法: 需为 1–16 位大写字母、数字、下划线或连字符");
            }
            normalizedPrefix = candidate;
        } else if (prefix != null && !prefix.isBlank()) {
            if (!PREFIX_PATTERN.matcher(prefix.trim()).matches()) {
                throw invalid("规则前缀非法: 需为 1–16 位大写字母、数字、下划线或连字符");
            }
            normalizedPrefix = prefix.trim();
        }
        int renderedMaxLength = (hasPrefix ? normalizedPrefix.length() : 0)
                + (hasDate ? MAX_DATE_LENGTH : 0) + seqLength;
        for (Segment segment : segments) {
            if (segment.type() == SegmentType.LITERAL) {
                renderedMaxLength += segment.value().length();
            }
        }
        if (renderedMaxLength > MAX_CODE_LENGTH) {
            throw invalid("编码最大长度超过上限 64");
        }
        return new ParsedRule(text, normalizedPrefix, dateFormat, seqLength, List.copyOf(segments));
    }

    public static String periodKey(ParsedRule rule, LocalDate date) {
        return switch (rule.dateFormat()) {
            case "YYYY" -> date.format(DateTimeFormatter.ofPattern("yyyy"));
            case "YYYYMM" -> date.format(DateTimeFormatter.ofPattern("yyyyMM"));
            case "YYYYMMDD" -> date.format(DateTimeFormatter.ofPattern("yyyyMMdd"));
            default -> "NONE";
        };
    }

    public static String render(ParsedRule rule, LocalDate date, long sequence) {
        StringBuilder builder = new StringBuilder();
        for (Segment segment : rule.segments()) {
            switch (segment.type()) {
                case PREFIX -> builder.append(rule.prefix() == null ? "" : rule.prefix());
                case DATE -> builder.append(periodKey(rule, date));
                case SEQ -> builder.append(pad(sequence, segment.width()));
                case LITERAL -> builder.append(segment.value());
                default -> throw new IllegalStateException("未知片段类型");
            }
        }
        return builder.toString();
    }

    private static String pad(long value, int width) {
        String text = Long.toString(value);
        if (text.length() >= width) {
            return text;
        }
        return "0".repeat(width - text.length()) + text;
    }

    private static BusinessException invalid(String message) {
        return new BusinessException(MdmErrorCode.MDM_CODE_RULE_INVALID, message);
    }
}
