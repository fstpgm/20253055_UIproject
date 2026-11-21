package com.example.uiproject;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

public class PiiTextMatcherTest {

    private static String run(String line) {
        StringBuilder sb = new StringBuilder();
        for (PiiTextMatcher.Match m : PiiTextMatcher.find(line)) {
            if (sb.length() > 0) sb.append(" | ");
            sb.append(m.type).append(':').append(line.substring(m.start, m.end));
        }
        return sb.toString();
    }

    @Test public void sample1_phone_handwritten() { assertEquals("PHONE:이0-5678-[234", run("연락처 : 이0-5678-[234")); }
    @Test public void sample1_rrn_brokenDigits() { assertEquals("RRN:95024 - [234567", run("|주민등록번호 : 95024 - [234567")); }
    @Test public void sample1_name() { assertEquals("NAME:총길동", run("성명 : 총길동")); }
    @Test public void sample1_address() { assertEquals("ADDRESS:서을시 마포구 창전로 /2", run("주소 : 서을시 마포구 창전로 /2")); }
    @Test public void sample1_signature() { assertEquals("NAME:홍길동", run("서명 :(홍길동 )")); }
    @Test public void sample1_title_notName() { assertEquals("", run("[계약서 및 서명 수령증]")); }
    @Test public void sample1_date_notPii() { assertEquals("", run("날짜 : 2026. 1.07")); }
    @Test public void sample1_note_notPii() { assertEquals("", run("특이사항 : 위 사항이 틀림없음을 확인합니다.")); }

    @Test public void sample2_phone_handwritten() { assertEquals("PHONE:이0-9816-5432", run("이0-9816-5432")); }
    @Test public void sample2_rrn() { assertEquals("RRN:881205-1234567", run("|주민등록번호: 881205-1234567")); }
    @Test public void sample2_name() { assertEquals("NAME:이진우", run("성명 : 이진우")); }
    @Test public void sample2_address_noKeyword() { assertEquals("ADDRESS:서울시 은녕구 가좌로 345", run("서울시 은녕구 가좌로 345")); }
    @Test public void sample2_applicant_withSignSuffix() { assertEquals("NAME:이진유", run("신청인 : 이진유서명)")); }
    @Test public void sample2_date_notPii() { assertEquals("", run("신청일 : 2026년 //월 이7일")); }

    @Test public void sample3_rrn_pipeAsOne() { assertEquals("RRN:9208|5-|045618", run("9208|5-|045618")); }
    @Test public void sample3_phone() { assertEquals("PHONE:이0-7654-3220", run("이0-7654-3220")); }
    @Test public void sample3_email_accent() { assertEquals("EMAIL:jìnho.kim92@naver.com", run("jìnho.kim92@naver.com")); }
    @Test public void sample3_account_noKeyword() { assertEquals("ACCOUNT:||o-234-567890", run("||o-234-567890")); }
    @Test public void sample3_address() { assertEquals("ADDRESS:수성구 달구벌대로 2345", run("수성구 달구벌대로 2345")); }
    @Test public void sample3_carPlate() { assertEquals("CAR_PLATE:34가 827|", run("34가 827|")); }
    @Test public void sample3_card() { assertEquals("CARD:9402-|234-5678-9012", run("9402-|234-5678-9012")); }
    @Test public void sample3_standaloneName() { assertTrue(PiiTextMatcher.isStandaloneName("김진호")); }

    @Test public void sample4_phone_missingDigit() { assertEquals("PHONE:이0-7654-320", run("이0-7654-320")); }
    @Test public void sample4_account_keyword() { assertEquals("ACCOUNT:|o- 234- 567890", run("신한 |o- 234- 567890")); }
    @Test public void sample4_address() { assertEquals("ADDRESS:대구광역시 수성구 달구벌대로 2345", run("대구광역시 수성구 달구벌대로 2345")); }
    @Test public void sample4_carPlate_spacedPipe() { assertEquals("CAR_PLATE:34가 827 |", run("34가 827 |")); }
    @Test public void sample4_card() { assertEquals("CARD:9402-1234-5678-9이2", run("우리카드 9402-1234-5678-9이2")); }

    @Test public void picker_email_spaceAfterDot() { assertEquals("EMAIL:jìnho.kim92@naver. com", run("jìnho.kim92@naver. com")); }
    @Test public void picker_card_keyword_noisyLastGroup() { assertEquals("CARD:9402-1234-5678-9q이2", run("우리카드 9402-1234-5678-9q이2")); }
    @Test public void picker_account_keyword() { assertEquals("ACCOUNT:110- 234-567890", run("신한 110- 234-567890")); }

    @Test public void standaloneName_rejectsCommonWords() {
        assertTrue(!PiiTextMatcher.isStandaloneName("연락처"));
        assertTrue(!PiiTextMatcher.isStandaloneName("이메일"));
        assertTrue(!PiiTextMatcher.isStandaloneName("감사합니다"));
        assertTrue(!PiiTextMatcher.isStandaloneName("성명 : 홍길동"));
        assertTrue(PiiTextMatcher.isStandaloneName("남궁민수"));
    }
    @Test public void date_notAccount() { assertEquals("", run("2026-11-07")); }

    @Test public void phone_typed() { assertEquals("PHONE:010-1234-5678", run("연락처 010-1234-5678")); }
    @Test public void phone_landline() { assertEquals("PHONE:02-123-4567", run("TEL:02-123-4567")); }
    @Test public void email() { assertEquals("EMAIL:hong.gd@example.com", run("이메일 hong.gd@example.com")); }
    @Test public void carPlate() { assertEquals("CAR_PLATE:12가3456", run("차량 12가3456 판매")); }
    @Test public void price_notPii() { assertEquals("", run("가격 15,000원 네고가능")); }
    @Test public void wordWithI_notConverted() { assertEquals("", run("이메일 주소는 없습니다")); }
    @Test public void nameKeyword_withParticle_notName() { assertEquals("", run("이름은 비공개")); }

    @Test public void offsets_mapBackToOriginal() {
        String s = "연락처 : 이0-5678-[234";
        List<PiiTextMatcher.Match> ms = PiiTextMatcher.find(s);
        assertEquals(1, ms.size());
        assertEquals(s.indexOf('이'), ms.get(0).start);
        assertEquals(s.length(), ms.get(0).end);
        assertTrue(ms.get(0).end <= s.length());
    }
}
