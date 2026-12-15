package com.daelim.supportfit.consultation;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.Set;
import java.util.regex.Pattern;

/** Free text stays local. Model inputs use only known words and bounded eligibility values. */
final class ModelInput {
    private ModelInput() {}
    private static final Set<String> WORDS = Set.copyOf(Arrays.asList("""
            안 않아요 아니에요 제외하고 싫어 빼 말아줘 없는데 있어 있는데 아직 미만 이하 이상 초과 제외한 아닌 제외해줘
            나 저 제 내 저는 나는 제가 내가 우리 지금 현재 요즘 아까 전에 이미 다시 최근 상황 그중 그 중 그건
            이전 처음 첫 첫번째 두 두번째 세 세번째 번째 마지막 말고 빼고 제외 다른 없어 없어요 있어요 아니요 네
            알려줘 알려주세요 추천 추천해줘 추천해주세요 궁금해요 뭘 뭐 어떤 어디 어디서 어떻게 왜 언제 누가
            가능한 가능해요 받을 받는 받으려면 수 있나요 될까요 있죠 하고 하는 방법 자세히 자세한 설명 비교
            배우고 배워요 있다고 했어 했지 기억해 말했어 했더라 했어요 싶어요 시작하면 좋을까요 막막한데
            매달 내기가 힘들어요 구하는 중인데 필요해요 부담돼요 줄이고 도와주세요 부족해요 따로 낼 게
            안녕하세요 안녕 반가워요 감사합니다 고마워 고마워요 도움이 도움 필요해 필요 없나요 잘 모르겠어요
            집주인에게 내는 구직 중입니다 수료했어요 취준생 대학생 학생 직장인 무직 실업 미취업 재직 아르바이트
            취업 일자리 구직활동 취업준비 면접 면접복장 면접정장 정장 대여 준비 비용 직업 직업훈련 교육 훈련
            배우기 제과제빵 요리 기술 자격증 학원 수강료 등록금 학비 장학금 창업 사업 사업자 소상공인 자영업
            주거 주거비 월세 청년월세 전세 전월세 방값 임대료 임차료 보증금 자취 무주택 집 주택 소유 대출 이자
            교통 교통비 대중교통 버스 지하철 생활 생활비 생계 생계비 소득 중위소득 기준중위소득 가구 재산 부모 부모님
            가족 자녀 아이 아동 육아 출산 임신 장애 장애인 노인 어르신 청소년 청년 나이 살 만 출생연도 생일
            안산 안산시 경기도 경기 거주 살아요 지역 주민등록 다른지역 전국 지원 지원금 지원사업 제도 혜택
            공고 자격 조건 대상 기간 일정 마감 기한 신청 접수 서류 준비물 제출 절차 필요서류 대상자 금액 한도
            현금 현금성 수당 무료 유료 자부담 돈 드는 싫어요 만 국민취업지원제도 내일배움카드 국민내일배움카드
            경기패스 청년도전지원사업 버팀목전세자금 창업에듀 국민취업 취업지원 청년전용 지원제도 지원정책 신청하고 추천해 추천해줄래 찾아줘 보여줘 조건으로 있으면 필요한 가능한지 알려줄래 괜찮아 반가워 힘들어 어떻게해
            """.strip().split("\\s+")));
    private static final Pattern TOKEN = Pattern.compile("[가-힣]+|[0-9]{1,4}(?:년생|개월|만원|세|살|명|%)");
    private static final Pattern ENDING = Pattern.compile("(?:은|는|이|가|을|를|만|도|에|에서|로|으로|과|와|의|인데요|이에요|예요|입니다)$");

    static String keywords(String text) {
        if (OllamaIntent.identifying(text)) return "";
        var tokens = TOKEN.matcher(Normalizer.normalize(text, Normalizer.Form.NFKC));
        var result = new java.util.StringJoiner(" ");
        while (tokens.find() && result.length() < 400) {
            String token = tokens.group();
            if (WORDS.contains(token) || WORDS.contains(ENDING.matcher(token).replaceFirst(""))
                    || Character.isDigit(token.charAt(0))) result.add(token);
        }
        return result.toString();
    }
}
