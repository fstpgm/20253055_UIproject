package com.example.uiproject;

public enum MaskType {
    NAME("이름", 0xFF5C6BC0, true),
    RRN("주민등록번호", 0xFFD32F2F, true),
    PHONE("전화번호", 0xFF388E3C, true),
    EMAIL("이메일", 0xFF0288D1, true),
    CARD("카드번호", 0xFFF57C00, true),
    ACCOUNT("계좌번호", 0xFF7B1FA2, true),
    ADDRESS("주소", 0xFF6D4C41, true),
    CAR_PLATE("차량번호", 0xFF455A64, true),
    PASSPORT("여권번호", 0xFF1A237E, true),
    LICENSE("운전면허번호", 0xFF558B2F, true),
    AUTH_CODE("인증번호", 0xFF0097A7, true),
    TRACKING("운송장번호", 0xFFAD8B00, true),
    MANUAL("직접 가림", 0xFF00897B, true),
    OTHER("기타", 0xFF9E9E9E, false);

    private final String displayName;
    private final int color;
    private final boolean sensitive;

    MaskType(String displayName, int color, boolean sensitive) {
        this.displayName = displayName;
        this.color = color;
        this.sensitive = sensitive;
    }

    public String getDisplayName() { return displayName; }

    public String getLabel() { return "🔒 " + displayName + " 가려짐"; }

    public int getColor() { return color; }

    public boolean isSensitive() { return sensitive; }
}
