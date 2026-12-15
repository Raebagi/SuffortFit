package com.daelim.supportfit.consultation;

import java.util.regex.Pattern;

final class CandidateRequest {
    static final String REPLY = "확인한 정보로 지원제도를 찾아봤어요. 관심 있는 공고나 제도를 골라 조건과 신청 방법을 확인해 보세요.";
    private static final Pattern REQUEST = Pattern.compile(
            "(?:(?:저|나)(?:에게|한테|도|는|가)?|(?:제|내)(?:정보|상황|조건)(?:에|으로|을기준으로)?)?"
            + "(?:맞는|맞춤|해당하는|받을수있는|신청할수있는|신청가능한|받을만한)?"
            + "(?:중앙정부|정부|경기도?|안산시?)?(?:지원사업|지원제도|지원금|지원|혜택|공고|제도|정책)(?:들)?(?:을|를|이|가)?"
            + "(?:좀)?(?:추천|추천해|추천해줘|추천해주세요|추천해줄래|찾아줘|찾아주세요|알려줘|알려주세요|보여줘|보여주세요|뭐있어|뭐가있어|있나요|있을까요|있어)(?:요)?");

    private CandidateRequest() {}

    static boolean matches(String input) {
        return REQUEST.matcher(input.replaceAll("[\\s.!?？]", "")).matches();
    }
}
