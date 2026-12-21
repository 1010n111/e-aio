package com.eaio.audit.application;

import com.eaio.audit.api.AuditErrorCode;
import com.eaio.common.exception.BusinessException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Restricted alert expression parser and evaluator. No reflection, SpEL, regex or arithmetic.
 *
 * <p>Grammar: or := and (('||'|'or') and)*; and := not (('&&'|'and') not)*; not := 'not' not | cmp;
 * cmp := value (('=='|'!='|'>'|'>='|'<'|'<='|'in'|'not in') value | 'in' list); values are
 * literals, event fields, function calls and lists.
 */
public final class AlertExprParser {
    private static final Set<String> EVENT_FIELDS = Set.of("action", "module", "result", "orgId", "operatorId",
            "objectType", "amount", "bizType", "source");

    private AlertExprParser() {
    }

    public static Expr parse(String expression) {
        if (expression == null || expression.isBlank()) {
            throw invalid("规则表达式不能为空");
        }
        if (expression.length() > 2000) {
            throw invalid("规则表达式过长");
        }
        return new Parser(expression).parse();
    }

    /** Evaluation context supplied by the matcher; aggregates return {@code null} when unavailable. */
    public interface EvalContext {
        Object eventField(String field);

        Instant occurredAt();

        Long count(int windowSeconds);

        Long distinctCount(String field, int windowSeconds);

        Double sum(String field, int windowSeconds);

        Double metric(String name, int windowSeconds);
    }

    public interface Expr {
        boolean test(EvalContext context);
    }

    private record Or(Expr left, Expr right) implements Expr {
        public boolean test(EvalContext c) {
            return left.test(c) || right.test(c);
        }
    }

    private record And(Expr left, Expr right) implements Expr {
        public boolean test(EvalContext c) {
            return left.test(c) && right.test(c);
        }
    }

    private record Not(Expr inner) implements Expr {
        public boolean test(EvalContext c) {
            return !inner.test(c);
        }
    }

    private record BoolLiteral(boolean value) implements Expr {
        public boolean test(EvalContext c) {
            return value;
        }
    }

    private record Compare(Value left, Op op, Value right) implements Expr {
        public boolean test(EvalContext c) {
            Object l = left.eval(c);
            Object r = right.eval(c);
            if (l == null || r == null) {
                return op == Op.NE;
            }
            if (op == Op.IN || op == Op.NOT_IN) {
                if (!(r instanceof ListValue list)) {
                    throw invalid("in 右侧必须是列表");
                }
                return (op == Op.IN) == list.contains(l);
            }
            int cmp = compare(l, r);
            return switch (op) {
                case EQ -> cmp == 0;
                case NE -> cmp != 0;
                case GT -> cmp > 0;
                case GE -> cmp >= 0;
                case LT -> cmp < 0;
                case LE -> cmp <= 0;
                default -> false;
            };
        }
    }

    private enum Op {
        EQ, NE, GT, GE, LT, LE, IN, NOT_IN
    }

    private interface Value {
        Object eval(EvalContext context);
    }

    private record Literal(Object value) implements Value {
        public Object eval(EvalContext c) {
            return value;
        }
    }

    private record Field(String name) implements Value {
        public Object eval(EvalContext c) {
            if ("occurredAt".equals(name) || "ts".equals(name)) {
                return c.occurredAt();
            }
            return c.eventField(name.substring("event.".length()));
        }
    }

    private record ListValue(List<Object> values, List<Range> ranges) implements Value {
        public Object eval(EvalContext c) {
            return this;
        }

        boolean contains(Object value) {
            if (value instanceof Number n) {
                double d = n.doubleValue();
                for (Range r : ranges) {
                    if (d >= r.lo && d <= r.hi) {
                        return true;
                    }
                }
                return values.stream().anyMatch(v -> v instanceof Number num && num.doubleValue() == d);
            }
            return values.stream().anyMatch(v -> valueEquals(v, value));
        }
    }

    private record Range(double lo, double hi) {
    }

    private record Function(String name, Duration window, Value arg, List<Value> args) implements Value {
        public Object eval(EvalContext c) {
            int seconds = window == null ? 60 : (int) Math.max(1, window.toSeconds());
            return switch (name) {
                case "count" -> c.count(seconds);
                case "distinctCount" -> c.distinctCount(fieldName(arg), seconds);
                case "sum" -> c.sum(fieldName(arg), seconds);
                case "metric" -> c.metric((String) arg.eval(c), seconds);
                case "hourOfDay" -> hourOfDay(c);
                default -> throw invalid("规则表达式调用不允许的函数: " + name);
            };
        }

        private String fieldName(Value value) {
            if (value instanceof Field field && field.name().startsWith("event.")) {
                return field.name().substring("event.".length());
            }
            throw invalid(name + " 第一个参数必须是事件字段");
        }

        private Integer hourOfDay(EvalContext c) {
            Instant ts = c.occurredAt();
            ZoneId zone = ZoneId.systemDefault();
            if (args.size() >= 2 && args.get(1).eval(c) instanceof String tz && !tz.isBlank()) {
                zone = ZoneId.of(tz);
            }
            return ts == null ? null : ts.atZone(zone).getHour();
        }
    }

    private static int compare(Object left, Object right) {
        if (left instanceof Number l && right instanceof Number r) {
            return Double.compare(l.doubleValue(), r.doubleValue());
        }
        if (left instanceof Instant l && right instanceof Instant r) {
            return l.compareTo(r);
        }
        if (left instanceof String l && right instanceof String r) {
            return l.compareTo(r);
        }
        if (left instanceof Boolean l && right instanceof Boolean r) {
            return Boolean.compare(l, r);
        }
        throw invalid("规则表达式比较类型不一致: " + left.getClass().getSimpleName() + " / "
                + right.getClass().getSimpleName());
    }

    private static boolean valueEquals(Object left, Object right) {
        if (left instanceof Number l && right instanceof Number r) {
            return l.doubleValue() == r.doubleValue();
        }
        return left == null ? right == null : left.equals(right);
    }

    private static BusinessException invalid(String message) {
        return new BusinessException(AuditErrorCode.AUDIT_ALERT_RULE_INVALID, message);
    }

    private enum TokenType {
        IDENT, NUMBER, DURATION, STRING, OP, LPAREN, RPAREN, LBRACKET, RBRACKET, COMMA, DOT, RANGE, EOF
    }

    private record Token(TokenType type, String text, Object value, int pos) {
    }

    private static final class Parser {
        private final List<Token> tokens;
        private int index;

        Parser(String input) {
            this.tokens = lex(input);
        }

        Expr parse() {
            Expr expr = or();
            if (peek().type() != TokenType.EOF) {
                throw invalid("规则表达式存在无法识别的内容: " + peek().text());
            }
            return expr;
        }

        private Expr or() {
            Expr left = and();
            while (isWord("or") || isOp("||")) {
                advance();
                left = new Or(left, and());
            }
            return left;
        }

        private Expr and() {
            Expr left = not();
            while (isWord("and") || isOp("&&")) {
                advance();
                left = new And(left, not());
            }
            return left;
        }

        private Expr not() {
            if (isWord("not") && !(peek(1).type() == TokenType.IDENT && "in".equals(peek(1).text()))) {
                advance();
                return new Not(not());
            }
            if (peek().type() == TokenType.LPAREN) {
                advance();
                Expr inner = or();
                expect(TokenType.RPAREN, "缺少右括号");
                return inner;
            }
            Value left = value();
            if (peek().type() == TokenType.EOF || isOp("&&") || isOp("||") || isWord("or")
                    || isWord("and") || peek().type() == TokenType.RPAREN) {
                if (left instanceof Literal literal && literal.value() instanceof Boolean b) {
                    return new BoolLiteral(b);
                }
                throw invalid("规则表达式缺少比较运算");
            }
            Op op;
            if (isWord("not") && peek(1).type() == TokenType.IDENT && "in".equals(peek(1).text())) {
                advance();
                advance();
                op = Op.NOT_IN;
            } else if (isWord("in")) {
                advance();
                op = Op.IN;
            } else if (peek().type() == TokenType.OP) {
                op = switch (advance().text()) {
                    case "==" -> Op.EQ;
                    case "!=" -> Op.NE;
                    case ">" -> Op.GT;
                    case ">=" -> Op.GE;
                    case "<" -> Op.LT;
                    case "<=" -> Op.LE;
                    default -> throw invalid("不支持的比较运算符");
                };
            } else {
                throw invalid("规则表达式缺少比较运算符: " + peek().text());
            }
            Value right = (op == Op.IN || op == Op.NOT_IN) && peek().type() == TokenType.LBRACKET
                    ? list() : value();
            return new Compare(left, op, right);
        }

        private Value value() {
            Token token = peek();
            if (token.type() == TokenType.STRING) {
                advance();
                return new Literal(token.value());
            }
            if (token.type() == TokenType.NUMBER) {
                advance();
                return new Literal(token.value());
            }
            if (token.type() == TokenType.DURATION) {
                advance();
                return new Literal(token.value());
            }
            if (token.type() == TokenType.IDENT) {
                String word = advance().text();
                if ("true".equals(word) || "false".equals(word)) {
                    return new Literal(Boolean.valueOf(word));
                }
                if ("null".equals(word)) {
                    return new Literal(null);
                }
                if ("event".equals(word)) {
                    expect(TokenType.DOT, "event 后应为字段名");
                    String field = expect(TokenType.IDENT, "event 后应为字段名").text();
                    if (!EVENT_FIELDS.contains(field)) {
                        throw invalid("规则表达式引用未知事件字段: event." + field);
                    }
                    return new Field("event." + field);
                }
                if ("occurredAt".equals(word) || "ts".equals(word)) {
                    return new Field(word);
                }
                if (peek().type() == TokenType.LPAREN) {
                    return function(word);
                }
                throw invalid("规则表达式包含未知标识符: " + word);
            }
            if (token.type() == TokenType.LBRACKET) {
                return list();
            }
            throw invalid("规则表达式在位置 " + token.pos() + " 缺少值: " + token.text());
        }

        private Value list() {
            expect(TokenType.LBRACKET, "缺少左方括号");
            List<Object> values = new ArrayList<>();
            List<Range> ranges = new ArrayList<>();
            if (peek().type() == TokenType.RBRACKET) {
                advance();
                throw invalid("列表不能为空");
            }
            while (true) {
                Object firstValue = literalValue();
                if (peek().type() == TokenType.RANGE) {
                    advance();
                    if (!(firstValue instanceof Number lo)) {
                        throw invalid("区间起点必须是数字");
                    }
                    Object hiValue = literalValue();
                    if (!(hiValue instanceof Number hi)) {
                        throw invalid("区间终点必须是数字");
                    }
                    if (lo.doubleValue() > hi.doubleValue()) {
                        throw invalid("区间起点不能大于终点");
                    }
                    ranges.add(new Range(lo.doubleValue(), hi.doubleValue()));
                } else {
                    values.add(firstValue);
                }
                if (peek().type() == TokenType.COMMA) {
                    advance();
                    continue;
                }
                expect(TokenType.RBRACKET, "缺少右方括号");
                return new ListValue(values, ranges);
            }
        }

        private Object literalValue() {
            Token token = peek();
            if (token.type() == TokenType.STRING || token.type() == TokenType.NUMBER) {
                advance();
                return token.value();
            }
            throw invalid("列表元素必须为字面量: " + token.text());
        }

        private Value function(String name) {
            if (!Set.of("count", "distinctCount", "sum", "hourOfDay", "metric").contains(name)) {
                throw invalid("规则表达式调用不允许的函数: " + name);
            }
            expect(TokenType.LPAREN, "函数缺少左括号");
            List<Value> positional = new ArrayList<>();
            Duration window = null;
            if (peek().type() != TokenType.RPAREN) {
                while (true) {
                    if (peek().type() == TokenType.IDENT && "window".equals(peek().text())
                            && peek(1).type() == TokenType.OP && "=".equals(peek(1).text())) {
                        advance();
                        advance();
                        Token w = peek();
                        if (w.type() != TokenType.DURATION) {
                            throw invalid("window 参数必须是时长，例如 60s");
                        }
                        advance();
                        window = (Duration) w.value();
                    } else {
                        positional.add(value());
                    }
                    if (peek().type() == TokenType.COMMA) {
                        advance();
                        continue;
                    }
                    expect(TokenType.RPAREN, "函数缺少右括号");
                    break;
                }
            } else {
                advance();
            }
            if ("count".equals(name) && !positional.isEmpty()) {
                throw invalid("count 仅接受 window 参数");
            }
            if ("distinctCount".equals(name) || "sum".equals(name)) {
                if (positional.size() != 1 || !(positional.get(0) instanceof Field f)
                        || !f.name().startsWith("event.")) {
                    throw invalid(name + " 第一个参数必须是事件字段");
                }
            }
            if ("metric".equals(name)) {
                if (positional.size() != 1 || !(positional.get(0) instanceof Literal lit)
                        || !(lit.value() instanceof String s) || s.isBlank()) {
                    throw invalid("metric 第一个参数必须是字符串名称");
                }
            }
            if ("hourOfDay".equals(name)) {
                if (positional.isEmpty() || positional.size() > 2
                        || !(positional.get(0) instanceof Field f)
                        || !("occurredAt".equals(f.name()) || "ts".equals(f.name()))) {
                    throw invalid("hourOfDay 第一个参数必须是 occurredAt");
                }
                if (positional.size() == 2 && !(positional.get(1) instanceof Literal lit
                        && lit.value() instanceof String)) {
                    throw invalid("hourOfDay 第二个参数必须是时区字符串");
                }
                if (positional.size() == 2 && positional.get(1) instanceof Literal lit
                        && lit.value() instanceof String tz) {
                    try {
                        ZoneId.of(tz);
                    } catch (RuntimeException ex) {
                        throw invalid("hourOfDay 时区无效: " + tz);
                    }
                }
            }
            if (window != null && window.isZero() || window != null && window.isNegative()) {
                throw invalid("window 必须大于 0");
            }
            if (window != null && window.compareTo(Duration.ofDays(1)) > 0) {
                throw invalid("window 不能超过 1d");
            }
            return new Function(name, window, positional.isEmpty() ? new Literal(null) : positional.get(0),
                    positional);
        }

        private Token peek() {
            return tokens.get(index);
        }

        private Token peek(int offset) {
            return tokens.get(Math.min(index + offset, tokens.size() - 1));
        }

        private Token advance() {
            return tokens.get(index++);
        }

        private boolean isWord(String word) {
            Token t = peek();
            return t.type() == TokenType.IDENT && word.equals(t.text());
        }

        private boolean isOp(String op) {
            Token t = peek();
            return t.type() == TokenType.OP && op.equals(t.text());
        }

        private Token expect(TokenType type, String message) {
            Token t = peek();
            if (t.type() != type) {
                throw invalid(message + "（位置 " + t.pos() + "，实际 token: " + t.text() + "）");
            }
            return advance();
        }
    }

    private static List<Token> lex(String input) {
        List<Token> out = new ArrayList<>();
        int i = 0;
        int n = input.length();
        while (i < n) {
            char c = input.charAt(i);
            if (Character.isWhitespace(c)) {
                i++;
                continue;
            }
            int start = i;
            if (c == '(') {
                out.add(new Token(TokenType.LPAREN, "(", null, i++));
            } else if (c == ')') {
                out.add(new Token(TokenType.RPAREN, ")", null, i++));
            } else if (c == '[') {
                out.add(new Token(TokenType.LBRACKET, "[", null, i++));
            } else if (c == ']') {
                out.add(new Token(TokenType.RBRACKET, "]", null, i++));
            } else if (c == ',') {
                out.add(new Token(TokenType.COMMA, ",", null, i++));
            } else if (c == '.') {
                if (i + 1 < n && input.charAt(i + 1) == '.') {
                    out.add(new Token(TokenType.RANGE, "..", null, i));
                    i += 2;
                } else {
                    out.add(new Token(TokenType.DOT, ".", null, i++));
                }
            } else if (c == '\'' || c == '"') {
                char quote = c;
                StringBuilder sb = new StringBuilder();
                i++;
                boolean closed = false;
                while (i < n) {
                    char ch = input.charAt(i++);
                    if (ch == quote) {
                        closed = true;
                        break;
                    }
                    if (ch == '\\' && i < n) {
                        char esc = input.charAt(i++);
                        sb.append(switch (esc) {
                            case 'n' -> '\n';
                            case 't' -> '\t';
                            case '\\' -> '\\';
                            case '\'' -> '\'';
                            case '"' -> '"';
                            default -> throw invalid("字符串包含非法转义");
                        });
                    } else {
                        sb.append(ch);
                    }
                }
                if (!closed) {
                    throw invalid("字符串缺少结束引号（位置 " + start + "）");
                }
                out.add(new Token(TokenType.STRING, sb.toString(), sb.toString(), start));
            } else if (Character.isDigit(c) || (c == '-' && i + 1 < n && Character.isDigit(input.charAt(i + 1)))) {
                i++;
                boolean decimal = false;
                while (i < n && (Character.isDigit(input.charAt(i))
                        || (!decimal && input.charAt(i) == '.' && !(i + 1 < n && input.charAt(i + 1) == '.')))) {
                    if (input.charAt(i) == '.') {
                        decimal = true;
                    }
                    i++;
                }
                String number = input.substring(start, i);
                if (!decimal && i < n && Character.isLetter(input.charAt(i))) {
                    int unitStart = i;
                    while (i < n && Character.isLetter(input.charAt(i))) {
                        i++;
                    }
                    String unit = input.substring(unitStart, i);
                    Duration duration = switch (unit) {
                        case "ms" -> Duration.ofMillis(Long.parseLong(number));
                        case "s" -> Duration.ofSeconds(Long.parseLong(number));
                        case "m" -> Duration.ofMinutes(Long.parseLong(number));
                        case "h" -> Duration.ofHours(Long.parseLong(number));
                        case "d" -> Duration.ofDays(Long.parseLong(number));
                        default -> throw invalid("不支持的时长单位: " + unit);
                    };
                    out.add(new Token(TokenType.DURATION, input.substring(start, i), duration, start));
                } else {
                    Object value = decimal ? (Object) Double.parseDouble(number) : (Object) Long.parseLong(number);
                    out.add(new Token(TokenType.NUMBER, number, value, start));
                }
            } else if (Character.isLetter(c) || c == '_') {
                i++;
                while (i < n && (Character.isLetterOrDigit(input.charAt(i)) || input.charAt(i) == '_')) {
                    i++;
                }
                String word = input.substring(start, i);
                out.add(new Token(TokenType.IDENT, word, word, start));
            } else if (c == '&' || c == '|' || c == '=' || c == '!' || c == '>' || c == '<') {
                String op = String.valueOf(c);
                if (i + 1 < n) {
                    String two = input.substring(i, i + 2);
                    if (Set.of("&&", "||", "==", "!=", ">=", "<=").contains(two)) {
                        op = two;
                        i++;
                    } else if (c == '&' || c == '|' || c == '!') {
                        throw invalid("不支持的运算符: " + c);
                    }
                }
                i++;
                out.add(new Token(TokenType.OP, op, null, start));
            } else {
                throw invalid("规则表达式包含非法字符: " + c);
            }
        }
        out.add(new Token(TokenType.EOF, "<EOF>", null, n));
        return out;
    }

}
