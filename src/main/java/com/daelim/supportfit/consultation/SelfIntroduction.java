package com.daelim.supportfit.consultation;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.regex.Pattern;

/** Candidates for confirmation only. Never infer a birth year from a stated age. */
record SelfIntroduction(boolean ansan, Integer birthYear, Integer age) {
    private static final Pattern OTHER_PERSON = Pattern.compile(
            "친구|동생|언니|오빠|누나|(?:^|\\s)형[은이]|엄마|아빠|부모|어머니|아버지|할머니|할아버지|아들|딸|자녀|남편|아내|배우자|아이[가는의]|조카");
    private static final Pattern RESIDENCE = Pattern.compile(
            "(?<![가-힣])(?:경기도?\\s*)?안산(?:시)?(?:\\s+(?:상록구|단원구))?(?:에서?)?\\s*"
            + "(?:살(?:고|아|면서|거든|지요)|사는|삽니다|거주(?:하고|해요|합니다|중|\\s+중|자|하며|하는|지예요|(?=[,.!\\s]|$))|자취)");
    private static final Pattern NOT_RESIDENT = Pattern.compile(
            "살지\\s*않|안\\s*살|거주하지|거주\\s*안|살다가|살았|이사\\s*예정|살면(?!서)|이사\\s*갈|거주\\s*예정|거주자만|거주할|사는게아니|거주여부");
    private static final Pattern BIRTH = Pattern.compile("(?<!\\d)(\\d{4})\\s*년\\s*생");
    private static final Pattern AGE = Pattern.compile("(?<!\\d)(\\d{1,3})\\s*(?:살|세)(?!대)");
    private static final Pattern AMBIGUOUS_AGE = Pattern.compile(
            "(?:년\\s*생|살|세)\\s*(?:이상|이하|미만|초과|부터|까지|이후|이전|대상|이?\\s*아니|이?\\s*아닌|이?\\s*아닙|이라면|이면|도\\s*(?:가능|신청))|\\d\\s*[~∼～]\\s*\\d");
    private static final Pattern SELF = Pattern.compile(
            "^(?:안녕하세요[,.!\\s]*)?(?:저는|나는|제가|전\\s|현재\\s|올해\\s|만\\s*\\d|\\d{1,4}\\s*(?:년\\s*생|살|세))");

    static SelfIntroduction read(String message) {
        String text = message.strip();
        var empty = new SelfIntroduction(false, null, null);
        if (text.startsWith("[") || OTHER_PERSON.matcher(text).find()) return empty;
        boolean ansan = RESIDENCE.matcher(text).find() && !NOT_RESIDENT.matcher(text).find();
        var locationOnly = new SelfIntroduction(ansan, null, null);
        if (AMBIGUOUS_AGE.matcher(text).find()) return locationOnly;
        if (!ansan && !SELF.matcher(text).find() && !text.matches(".*에\\s*사는\\s*\\d{4}\\s*년생.*")) {
            return locationOnly;
        }
        var birth = BIRTH.matcher(text);
        var age = AGE.matcher(text);
        if (birth.find()) {
            int year = Integer.parseInt(birth.group(1));
            int current = LocalDate.now(ZoneId.of("Asia/Seoul")).getYear();
            if (birth.find() || age.find() || year > current || year < current - 120) return locationOnly;
            return new SelfIntroduction(ansan, year, null);
        }
        if (!age.find()) return locationOnly;
        int years = Integer.parseInt(age.group(1));
        return age.find() || years > 120 ? locationOnly : new SelfIntroduction(ansan, null, years);
    }
}
