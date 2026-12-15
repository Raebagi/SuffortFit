package com.daelim.supportfit.program;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Pattern;

/** Independent mentions in official text. Never combine them into an eligibility decision. */
public final class AnsanEligibility {
    private AnsanEligibility() {}

    public enum Field { AGE, CHILD_MONTHS, MEDIAN_INCOME, HOUSEHOLD_SIZE, RESIDENCE, HOUSING, EMPLOYMENT }
    public record Condition(Field field, String expression, String evidence) {}

    private static final Pattern AGE = Pattern.compile(
            "(?<![\\d.])(?:만\\s*)?\\d{1,3}\\s*(?:세(?!대)\\s*(?:이상|초과)?\\s*)?"
            + "(?:[~～˜∼–-]\\s*(?:만\\s*)?|(?<=이상)\\s*|(?<=초과)\\s*)\\d{1,3}\\s*세(?!대)(?:\\s*(?:미만|이하))?"
            + "|(?<![\\d.])(?:만\\s*)?\\d{1,3}\\s*세\\s*(?:이상|미만|이하|초과)");
    private static final Pattern MONTHS = Pattern.compile(
            "(?<!\\d)\\d{1,3}\\s*개월\\s*[~～˜∼–-]\\s*\\d{1,3}\\s*개월\\s*(?:아동|영아|유아|영유아|자녀)");
    private static final Pattern INCOME = Pattern.compile(
            "(?:기준\\s*)?중위\\s*소득\\s*\\d{1,3}(?:\\.\\d+)?\\s*[%％]\\s*(?:이상|초과|이하|미만)");
    private static final Pattern HOUSEHOLD = Pattern.compile(
            "가구원\\s*수?\\s*[:：]?\\s*\\d{1,2}\\s*[인명]\\s*(?:이상|초과|이하|미만)"
            + "|(?<![\\d.])\\d{1,2}\\s*인\\s*(?:이상|초과|이하|미만)\\s*가구");
    private static final Pattern RESIDENCE = Pattern.compile(
            "(?:안산시(?:에)?\\s*(?:주민등록(?:상)?|거주)|주민등록상\\s*안산시\\s*거주)");
    private static final Pattern HOUSING = Pattern.compile("무주택\\s*(?:세대\\s*구성원|세대주|임차인|자)");
    private static final Pattern EMPLOYMENT = Pattern.compile("미취업(?:자|\\s*청년)?|구직\\s*청년|청년\\s*구직자");
    private static final Pattern DATE = Pattern.compile("(?<!\\d)(?:19|20)\\d{2}\\.\\s*\\d{1,2}\\.\\s*\\d{1,2}\\.?(?!\\d)");
    private static final Pattern SENSITIVE = Pattern.compile("@|(?:\\d[ .()-]*){9,}");

    static List<Condition> extract(String body) {
        var result = new LinkedHashSet<Condition>();
        for (String raw : body.split("\\R|[○●□▢❍]")) {
            String line = raw.strip().replaceAll("\\s+", " ");
            if (line.isEmpty() || SENSITIVE.matcher(DATE.matcher(line).replaceAll("날짜")).find()) continue;
            add(result, line, Field.AGE, AGE);
            add(result, line, Field.CHILD_MONTHS, MONTHS);
            add(result, line, Field.MEDIAN_INCOME, INCOME);
            add(result, line, Field.HOUSEHOLD_SIZE, HOUSEHOLD);
            add(result, line, Field.RESIDENCE, RESIDENCE);
            add(result, line, Field.HOUSING, HOUSING);
            add(result, line, Field.EMPLOYMENT, EMPLOYMENT);
            if (result.size() >= 16) break;
        }
        return List.copyOf(result);
    }

    private static void add(LinkedHashSet<Condition> result, String line, Field field, Pattern pattern) {
        var match = pattern.matcher(line);
        while (result.size() < 16 && match.find()) {
            int start = Math.max(0, match.start() - 75);
            int end = Math.min(line.length(), match.end() + 100);
            String quote = (start == 0 ? "" : "…") + line.substring(start, end) + (end == line.length() ? "" : "…");
            result.add(new Condition(field, match.group().strip(), quote));
        }
    }
}
