package com.example.uiproject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class PiiTextMatcher {

    private PiiTextMatcher() {}

    public static final class Match {
        public final MaskType type;
        public final int start;
        public final int end;

        Match(MaskType type, int start, int end) {
            this.type = type;
            this.start = start;
            this.end = end;
        }

        @Override
        public String toString() {
            return type + "[" + start + "," + end + ")";
        }
    }

    private static final class Rule {
        final MaskType type;
        final Pattern pattern;
        final boolean hasValueGroup;
        final int minDigits, maxDigits;

        Rule(MaskType type, String regex) {
            this(type, regex, 0, 0);
        }

        Rule(MaskType type, String regex, int minDigits, int maxDigits) {
            this.type = type;
            this.pattern = Pattern.compile(regex, Pattern.CASE_INSENSITIVE);
            this.hasValueGroup = pattern.matcher("").groupCount() >= 1;
            this.minDigits = minDigits;
            this.maxDigits = maxDigits;
        }

        boolean digitCountOk(String s) {
            if (minDigits == 0 && maxDigits == 0) return true;
            int n = 0;
            for (int i = 0; i < s.length(); i++) if (Character.isDigit(s.charAt(i))) n++;
            return n >= minDigits && n <= maxDigits;
        }
    }

    private static final String DASH = "\\s*[-~–—.]?\\s*";
    private static final String HID = "[\\d*●•Xx]";
    private static final String NOT_HID = "(?![\\d*●•Xx])";

    private static final Rule[] RULES = {
            new Rule(MaskType.PASSPORT,
                    "(?:여\\s*권\\s*번\\s*호|passport(?:\\s*no\\.?)?)\\s*[:：]?\\s*([A-Z0-9](?:\\d{8}|\\d{3}[A-Z]\\d{4}))(?![A-Z0-9])"),
            new Rule(MaskType.LICENSE,
                    "(?:운\\s*전\\s*면\\s*허\\s*번\\s*호|면\\s*허\\s*번\\s*호)\\s*[:：]?\\s*"
                            + "(\\d{2}\\s*-\\s*\\d{2}\\s*-\\s*\\d{6}\\s*-\\s*\\d{2})(?!\\d)"),
            new Rule(MaskType.AUTH_CODE,
                    "(?:인\\s*증\\s*번\\s*호|인\\s*증\\s*코\\s*드|OTP)\\s*[:：]?\\s*(\\d{4,8})(?!\\d)"),
            new Rule(MaskType.TRACKING,
                    "(?:운\\s*송\\s*장|송\\s*장|등\\s*기)\\s*(?:번\\s*호)?\\s*[:：]?\\s*(\\d(?:[\\s-]?\\d){9,13})(?!\\d)"),
            new Rule(MaskType.RRN,
                    "(?<!\\d)\\d{2}(?:0[1-9]|1[0-2])(?:0[1-9]|[12]\\d|3[01])\\s*[-~–—]\\s*[1-8]" + HID + "{6}" + NOT_HID),
            new Rule(MaskType.RRN,
                    "(?<![\\d-])\\d{2}(?:0[1-9]|1[0-2])(?:0[1-9]|[12]\\d|3[01])[1-8]" + HID + "{6}(?![\\d*●•Xx-])"),
            new Rule(MaskType.RRN,
                    "(?:주\\s*민\\s*(?:등\\s*록\\s*)?번\\s*호|외\\s*국\\s*인\\s*등\\s*록\\s*번\\s*호)\\s*[:：.]?\\s*"
                            + "([0-9*●•][0-9*●•Xx\\s\\-~–—]{4,}[0-9*●•Xx])"),
            new Rule(MaskType.CARD,
                    "(?<!\\d)\\d{4}[-\\s]\\d{4}[-\\s]\\d{4}[-\\s]\\d{4}(?!\\d)"),
            new Rule(MaskType.CARD,
                    "(?<![\\d*●•Xx])" + HID + "{4}(?:[-\\s]+" + HID + "{4}){3}" + NOT_HID, 4, 16),
            new Rule(MaskType.CARD,
                    "(?<!\\d)\\d{4}\\s*[-_]\\s*[*●•Xx][*●•Xx_\\-\\s]{0,14}[*●•Xx]\\s*[-_]?\\s*\\d{4}(?!\\d)"),
            new Rule(MaskType.CARD,
                    "(?:카드|card)(?:\\s*번호)?[^\\d]{0,6}(\\d[\\d\\s-]{11,24}\\d)(?!\\d)", 14, 19),
            new Rule(MaskType.PHONE,
                    "(?<!\\d)\\+82\\s*[-.]?\\s*(?:\\(0\\)\\s*)?10\\s*[-.]?\\s*\\d{4}\\s*[-.]?\\s*\\d{4}(?!\\d)"),
            new Rule(MaskType.PHONE,
                    "(?<!\\d)(?:01[016789]\\s*[-~–—.)]?\\s*\\d{3,4}" + DASH + "\\d{3,4}"
                            + "|0(?:2|[3-6][1-5]|70|50\\d)\\s*[-~–—.)]\\s*\\d{3,4}\\s*[-~–—.]\\s*\\d{4})(?!\\d)"),
            new Rule(MaskType.PHONE,
                    "(?<!\\d)01[016789]\\s*[-.)]?\\s*" + HID + "{3,4}\\s*[-.]?\\s*" + HID + "{4}" + NOT_HID),
            new Rule(MaskType.PHONE,
                    "(?<!\\d)01[016789]\\s*[-._)]?\\s*[*●•Xx]{1,4}\\s*[-._]?\\s*\\d(?:\\s?\\d){3}(?!\\d)"),
            new Rule(MaskType.PHONE,
                    "(?:연\\s*락\\s*처|전\\s*화(?:\\s*번\\s*호)?|휴\\s*대\\s*(?:폰|전\\s*화)?|핸\\s*드\\s*폰|H\\.?P|TEL|mobile|phone)"
                            + "\\s*[:：.]?\\s*([0-9(][0-9\\s\\-~–—.)(]{6,}[0-9])"),
            new Rule(MaskType.EMAIL,
                    "[A-Z0-9._%+\\-\\u00C0-\\u024F]+\\s*@\\s*[A-Z0-9.\\-\\u00C0-\\u024F]*[A-Z0-9\\u00C0-\\u024F]\\s?\\.\\s?[A-Z]{2,}"),
            new Rule(MaskType.ACCOUNT,
                    "(?:계좌(?:번호)?|입금계좌)\\s*[:：]?\\s*(" + HID + "{2,6}(?:\\s*-\\s*" + HID + "{2,7}){2,3})"),
            new Rule(MaskType.ACCOUNT,
                    "(?:계좌(?:번호)?|입금|예금|국민|신한|우리|하나|농협|기업|카카오뱅크|토스뱅크|케이뱅크|새마을|우체국|SC제일|씨티)"
                            + "(?:은행)?[^\\d]{0,6}(\\d[\\d\\s-]{8,18}\\d)(?!\\d)"),
            new Rule(MaskType.ACCOUNT,
                    "(?<![\\d-])\\d{2,6}\\s*-\\s*\\d{2,6}\\s*-\\s*\\d{2,7}(?:\\s*-\\s*\\d{1,3})?(?![\\d-])", 10, 14),
            new Rule(MaskType.NAME,
                    "(?:(?:성\\s*명|이\\s*름|예금주|받는\\s*분|보내는\\s*분|수령인|수취인|주문자|신청인|대표자|name)(?:\\s*[:：]|\\s)"
                            + "|서\\s*명\\s*[:：])"
                            + "\\s*\\(?\\s*([가-힣]{2,4}?)(?=\\s*\\(?\\s*(?:서명|인\\))|[^가-힣]|$)"),
            new Rule(MaskType.NAME,
                    "^\\s*([가-힣]{2,4}?)\\s*(?:고객님|회원님|귀하)\\s*$"),
            new Rule(MaskType.ADDRESS,
                    "(?:주\\s*소|거주지|배송지|도로명|지번|address)(?:\\s*[:：]|\\s)\\s*(\\S.*)"),
            new Rule(MaskType.ADDRESS,
                    "(?:[가-힣]{1,10}(?:특별시|광역시|특별자치시|특별자치도|시|도)\\s+)?[가-힣]{1,10}(?:시|군|구)"
                            + "(?:\\s+[가-힣0-9]{1,15}(?:로|길|동|읍|면|리))+\\s*\\d+(?:-\\d+)?(?:\\s*[0-9가-힣-]*(?:동|호|층))*"),
            new Rule(MaskType.ADDRESS,
                    "(?<!\\d)\\d{1,4}\\s*동\\s*\\d{1,4}\\s*호"),
            new Rule(MaskType.ADDRESS,
                    "(?<![가-힣])(?!(?:으|새|도|경|별|바|서|주|실|진|항|통|선|수|따|최대|최소|그대)로\\s)"
                            + "[가-힣]{1,10}\\d*(?:대로|로|길)\\s*\\d{1,5}(?:-\\d{1,5})?(?![\\d가-힣])"),
            new Rule(MaskType.CAR_PLATE,
                    "(?<![\\d가-힣])(?:(?:서울|부산|대구|인천|광주|대전|울산|세종|경기|강원|충북|충남|전북|전남|경북|경남|제주)\\s?)?"
                            + "\\d{2,3}\\s?[가나다라마거너더러머버서어저고노도로모보소오조구누두루무부수우주아바사자배하허호]\\s?"
                            + "(?:\\d{4}|\\d{3}\\s[|lI1])(?![\\d|])"),
    };

    private static final Pattern STANDALONE_NAME = Pattern.compile(
            "^(?:(?:남궁|황보|제갈|선우|독고|사공|서문)[가-힣]{1,2}"
                    + "|[김이박최정강조윤장임한오서신권황안송류전홍고문양손배백허유남심노하곽성차주우구민진나지엄변채원방천공현함염여추도석소선설마길연위표명기반라왕금옥육인맹제모탁국어은편용예경봉사부][가-힣]{2})$");

    private static final Set<String> NAME_STOPWORDS = new HashSet<>(Arrays.asList(
            "연락처", "이메일", "주소지", "신청서", "계약서", "확인서", "영수증", "수령증", "신청인", "대표자", "수취인",
            "수령인", "주문자", "예금주", "생년월", "서명란", "고객님", "회원님", "담당자", "관리자", "사용자", "이용자",
            "보호자", "학생증", "신분증", "주민증", "전화번", "휴대폰", "핸드폰", "계좌번", "카드번", "차량번", "안녕하",
            "감사합", "부탁드", "확인서", "증명서", "명세서", "견적서", "청구서", "주문서", "배송지", "거주지", "도로명",
            "이용료", "사용료", "수수료", "판매자", "구매자", "거래처", "기타사", "특이사", "비고란", "날짜란", "서비스"));

    public static boolean isStandaloneName(String line) {
        if (line == null) return false;
        String t = line.trim();
        return STANDALONE_NAME.matcher(t).matches() && !NAME_STOPWORDS.contains(t);
    }

    private static final Map<Character, String> LETTER_LIKE = new HashMap<>();
    private static final Map<Character, String> SYMBOL_LIKE = new HashMap<>();

    static {
        for (char c : "OoDQㅇ".toCharArray()) LETTER_LIKE.put(c, "0");
        for (char c : "lIiㅣ".toCharArray()) LETTER_LIKE.put(c, "1");
        for (char c : "Zz".toCharArray()) LETTER_LIKE.put(c, "2");
        LETTER_LIKE.put('S', "5");
        LETTER_LIKE.put('B', "8");
        for (char c : "bG".toCharArray()) LETTER_LIKE.put(c, "6");
        for (char c : "gq".toCharArray()) LETTER_LIKE.put(c, "9");
        LETTER_LIKE.put('이', "01");
        for (char c : "|![]".toCharArray()) LETTER_LIKE.put(c, "1");

        for (char c : "/\\".toCharArray()) SYMBOL_LIKE.put(c, "1");
    }

    static final class Normalized {
        final String text;
        final int[] origStart;
        final int[] origEnd;

        Normalized(String text, int[] origStart, int[] origEnd) {
            this.text = text;
            this.origStart = origStart;
            this.origEnd = origEnd;
        }
    }

    static Normalized normalize(String s) {
        int n = s.length();
        boolean[] conv = new boolean[n];
        boolean changed = true;
        while (changed) {
            changed = false;
            for (int i = 0; i < n; i++) {
                if (conv[i]) continue;
                char c = s.charAt(i);
                boolean left = isDigitLike(s, conv, i - 1, -1);
                boolean right = isDigitLike(s, conv, i + 1, +1);
                boolean doConv = (LETTER_LIKE.containsKey(c) && (left || right))
                        || (SYMBOL_LIKE.containsKey(c) && (left ^ right));
                if (doConv) {
                    conv[i] = true;
                    changed = true;
                }
            }
        }

        StringBuilder sb = new StringBuilder(n + 4);
        List<Integer> starts = new ArrayList<>(n + 4);
        for (int i = 0; i < n; i++) {
            char c = s.charAt(i);
            String rep = !conv[i] ? String.valueOf(c)
                    : LETTER_LIKE.containsKey(c) ? LETTER_LIKE.get(c) : SYMBOL_LIKE.get(c);
            for (int k = 0; k < rep.length(); k++) starts.add(i);
            sb.append(rep);
        }
        int[] os = new int[starts.size()];
        int[] oe = new int[starts.size()];
        for (int k = 0; k < os.length; k++) {
            os[k] = starts.get(k);
            oe[k] = starts.get(k) + 1;
        }
        return new Normalized(sb.toString(), os, oe);
    }

    private static boolean isDigitLike(String s, boolean[] conv, int i, int dir) {
        if (i < 0 || i >= s.length()) return false;
        char c = s.charAt(i);
        if ((c >= '0' && c <= '9') || conv[i]) return true;
        if (c == '-') {
            int j = i + dir;
            if (j >= 0 && j < s.length() && s.charAt(j) == ' ') j += dir;
            if (j >= 0 && j < s.length()) {
                char d = s.charAt(j);
                return (d >= '0' && d <= '9') || conv[j];
            }
        }
        return false;
    }

    public static List<Match> find(String original) {
        List<Match> result = new ArrayList<>();
        if (original == null || original.isEmpty()) return result;

        Normalized norm = normalize(original);
        String text = norm.text;
        boolean[] taken = new boolean[text.length()];

        for (Rule rule : RULES) {
            Matcher m = rule.pattern.matcher(text);
            while (m.find()) {
                int s, e;
                if (rule.hasValueGroup && m.group(1) != null) {
                    s = m.start(1);
                    e = m.end(1);
                } else {
                    s = m.start();
                    e = m.end();
                }
                while (e > s && Character.isWhitespace(text.charAt(e - 1))) e--;
                if (e <= s || anyTaken(taken, s, e)) continue;
                if (!rule.digitCountOk(text.substring(s, e))) continue;
                for (int k = s; k < e; k++) taken[k] = true;

                result.add(new Match(rule.type, norm.origStart[s], norm.origEnd[e - 1]));
            }
        }
        return result;
    }

    private static boolean anyTaken(boolean[] taken, int s, int e) {
        for (int k = s; k < e; k++) if (taken[k]) return true;
        return false;
    }
}
