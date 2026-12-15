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

    enum Topic {
        EMPLOYMENT("취업|취준|구직|일자리|취직|직업훈련", "취업 준비에 도움이 되는 제도를 모았어요. 원하는 제도를 펼치면 신청 방법을 볼 수 있어요."),
        HOUSING("주거|주택|월세|전세", "주거 관련 제도를 모았어요. 신청 조건과 지원 방식을 확인해 보세요."),
        EDUCATION("교육|직무교육|직업교육", "교육과 직업훈련을 지원하는 제도를 모았어요."),
        STARTUP("창업|사업준비", "창업 준비에 활용할 수 있는 제도를 모았어요.");

        final String reply;
        private final Pattern request;

        Topic(String words, String reply) {
            this.reply = reply;
            request = Pattern.compile("(?:저는|저|나는|나|지금|현재)?(?:" + words + ")"
                    + "(?:을|를|에|에도|에대한)?(?:준비|활동)?(?:중|중이에요|중입니다|하고있어요|하는데|중인데)?"
                    + "(?:에도|에|할때)?(?:도움이?(?:되는|될|될만한)|관련(?:된|해서)?|지원하는|위한)?"
                    + "(?:정부|경기도|청년)?(?:지원사업|지원제도|지원금|지원|혜택|공고|제도|정책|프로그램)?"
                    + "(?:들)?(?:이|가|을|를)?(?:좀)?(?:추천|추천해줘|추천해주세요|찾아줘|알려줘|알려주세요|보여줘|뭐가있어|있나요|있을까요|있어)?(?:요)?");
        }
    }

    static Topic topic(String input) {
        String compact = input.replaceAll("[\\s,.!~?？]", "");
        for (var topic : Topic.values()) if (topic.request.matcher(compact).matches()) return topic;
        return null;
    }

    static String replyTopic(String reply) {
        for (var topic : Topic.values()) if (topic.reply.equals(reply)) return topic.name();
        return null;
    }

    static boolean matches(String input) {
        return REQUEST.matcher(input.replaceAll("[\\s.!?？]", "")).matches();
    }
}
