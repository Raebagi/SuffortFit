package com.daelim.supportfit.consultation;

import com.daelim.supportfit.program.AnsanNoticeIndex;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
class AnsanChatSearch {
    static final String HEADING = "안산시청 제목 검색 · ";
    private static final int SIZE = 3;
    private static final Pattern MORE = Pattern.compile("(?:다음|더|계속|다른 결과)(?:\\s*(?:공고|결과))?(?:\\s*(?:보여|알려)\\s*(?:줘|주세요))?[.!? ]*");
    private static final Pattern PREVIOUS = Pattern.compile("^" + HEADING + "([^\\n]+)\\n(\\d+)건 중 (\\d+)~(\\d+)번째");
    private static final Pattern SEARCH = Pattern.compile(
            "^(?:안산(?:시)?\\s+)?([가-힣a-zA-Z0-9 ]{1,40}?)\\s*(?:관련\\s*)?(?:공고|제도|소식)(?:를|들)?\\s*(?:좀\\s*)?(?:찾아|검색|보여|알려|목록|있어|추천).*");
    private final AnsanNoticeIndex index;

    AnsanChatSearch(AnsanNoticeIndex index) { this.index = index; }

    Optional<String> answer(String text, ConsultationMessage last) {
        if (last != null && last.getRole() == ConsultationMessage.Role.ASSISTANT && MORE.matcher(text).matches()) {
            var previous = PREVIOUS.matcher(last.getContent());
            if (previous.find()) {
                int end = Integer.parseInt(previous.group(4));
                if (end >= Integer.parseInt(previous.group(2))) {
                    return Optional.of(HEADING + previous.group(1) + "\n마지막 결과까지 확인했어요. 다른 검색어를 말씀해주세요.");
                }
                return Optional.of(search(previous.group(1), 1 + end / SIZE));
            }
        }
        var search = SEARCH.matcher(text);
        if (!search.matches()) return Optional.empty();
        String keyword = search.group(1).strip();
        if (keyword.isBlank() || List.of("이", "그", "다른", "맞춤", "내 맞춤", "내게 맞는", "나에게 맞는").contains(keyword)) {
            return Optional.empty();
        }
        return Optional.of(search(keyword, 1));
    }

    private String search(String keyword, int pageNumber) {
        var page = index.search(keyword, null, pageNumber, SIZE);
        String heading = HEADING + keyword + "\n";
        if (page.results().isEmpty()) {
            return heading + "일치하는 제목이 없어요. 짧은 검색어로 다시 찾아보세요.";
        }
        int offset = (pageNumber - 1) * SIZE;
        String titles = page.results().stream().map(item -> item.date() + " · " + item.title())
                .collect(Collectors.joining("\n"));
        String result = heading + page.total() + "건 중 " + (offset + 1) + "~" + (offset + page.results().size())
                + "번째예요. 지난 공고도 포함돼요. 접수 기간과 자격은 원문에서 확인해주세요.\n" + titles;
        return result.length() > 1900 ? result.substring(0, 1900) + "…" : result;
    }
}
