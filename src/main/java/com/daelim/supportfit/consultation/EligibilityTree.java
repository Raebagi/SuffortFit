package com.daelim.supportfit.consultation;

import com.daelim.supportfit.program.ReviewedAgeRange;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
class EligibilityTree {
    enum Verdict { PASS, FAIL, UNKNOWN }
    record Assessment(String status, List<String> reasons, boolean askHousing, Map<String,Integer> evidenceOrdinals) {}
    private record Node(UUID id, UUID parent, String type, String field, String operator, String expected,
                        String evidence, int paragraph, boolean complete) {}
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    EligibilityTree(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    Assessment evaluate(UUID version, ChatAgeProfile.Summary profile) {
        var nodes = jdbc.query("""
                select n.*, cast(n.value_json as varchar) as expected, e.text as evidence,e.ordinal as paragraph,v.requirements_complete
                from eligibility_node n join program_version v on v.id=n.program_version_id
                left join evidence_chunk e on e.id=n.evidence_chunk_id and e.program_version_id=n.program_version_id
                where n.program_version_id=? and v.verification_status='REVIEWED' order by n.ordinal,n.id
                """, (r,i) -> new Node(r.getObject("id",UUID.class),r.getObject("parent_id",UUID.class),
                r.getString("node_type"),r.getString("field_key"),r.getString("operator"),r.getString("expected"),
                r.getString("evidence"),r.getInt("paragraph"),r.getBoolean("requirements_complete")), version);
        var root = nodes.stream().filter(n -> n.parent()==null).findFirst();
        if (root.isEmpty()) return new Assessment("추가 확인 필요", List.of("원문에서 지원 조건을 확인하세요."), false, Map.of());
        Map<UUID,List<Node>> children = new HashMap<>();
        for (var node : nodes) children.computeIfAbsent(node.parent(), key -> new ArrayList<>()).add(node);
        var reasons = new LinkedHashMap<String,Integer>();
        var visited = new HashSet<UUID>();
        Verdict result = evaluate(root.get(), children, profile, reasons, visited);
        if (visited.size() != nodes.size()) result = Verdict.UNKNOWN;
        String status = switch (result) {
            case FAIL -> "조건 불일치";
            case PASS -> root.get().complete() ? "조건 충족 가능" : "추가 확인 필요";
            case UNKNOWN -> "추가 확인 필요";
        };
        if (result == Verdict.PASS && !root.get().complete()) reasons.put("나머지 지원 조건은 원문에서 확인하세요.", 0);
        boolean askHousing = result == Verdict.UNKNOWN && profile.housing() == null && nodes.stream()
                .anyMatch(n -> "housingType".equals(n.field()) && "EQ".equals(n.operator()) && n.evidence() != null);
        return new Assessment(status, List.copyOf(reasons.keySet()), askHousing, reasons);
    }

    private Verdict evaluate(Node node, Map<UUID,List<Node>> children, ChatAgeProfile.Summary profile,
                             Map<String,Integer> reasons, Set<UUID> visited) {
        visited.add(node.id());
        if ("RULE".equals(node.type())) {
            if (node.evidence()==null || node.evidence().isBlank()) return Verdict.UNKNOWN;
            var local = new LinkedHashSet<String>();
            local.add(node.evidence());
            var verdict = evaluateRule(node, profile, local);
            for (var reason : local) reasons.putIfAbsent(reason, node.paragraph());
            return verdict;
        }
        return evaluateGroup(node, children, profile, reasons, visited);
    }

    private Verdict evaluateRule(Node node, ChatAgeProfile.Summary profile, Set<String> reasons) {
            if ("internationalAge".equals(node.field()) && "BETWEEN".equals(node.operator())) {
                return evaluateAge(node.expected(), profile.age(), reasons);
            }
            if ("birthYear".equals(node.field()) && "BETWEEN".equals(node.operator())) {
                var year = profile.age().birthYear();
                if (year == null || !"CONFIRMED".equals(profile.age().state())) return Verdict.UNKNOWN;
                try {
                    var range = json.readValue(node.expected(), BirthYears.class);
                    if (range == null || range.min() > range.max() || range.min() < 1000 || range.max() > 9999)
                        return Verdict.UNKNOWN;
                    reasons.add("확인한 출생연도 " + year + "년");
                    return year >= range.min() && year <= range.max() ? Verdict.PASS : Verdict.FAIL;
                } catch (JacksonException invalid) {
                    return Verdict.UNKNOWN;
                }
            }
            var housing = profile.housing();
            if (!"housingType".equals(node.field()) || !"EQ".equals(node.operator())
                    || housing == null || !"CONFIRMED".equals(housing.state())) return Verdict.UNKNOWN;
            if (!Set.of("\"MONTHLY_RENT\"","\"JEONSE\"","\"OWNED\"","\"OTHER\"").contains(node.expected()))
                return Verdict.UNKNOWN;
            return ("\"" + housing.value() + "\"").equals(node.expected()) ? Verdict.PASS : Verdict.FAIL;
    }

    private Verdict evaluateGroup(Node node, Map<UUID,List<Node>> children, ChatAgeProfile.Summary profile,
                                  Map<String,Integer> reasons, Set<UUID> visited) {
        var outcomes = EnumSet.noneOf(Verdict.class);
        for (var child : children.getOrDefault(node.id(),List.of())) {
            outcomes.add(evaluate(child, children, profile, reasons, visited));
        }
        if (outcomes.isEmpty()) return Verdict.UNKNOWN;
        boolean all = "ALL".equals(node.type());
        Verdict decisive = all ? Verdict.FAIL : Verdict.PASS;
        if (outcomes.contains(decisive)) return decisive;
        return outcomes.contains(Verdict.UNKNOWN) ? Verdict.UNKNOWN : (all ? Verdict.PASS : Verdict.FAIL);
    }

    private record BirthYears(int min, int max) {}

    private Verdict evaluateAge(String expected, ChatAgeProfile.View age, Set<String> reasons) {
        ReviewedAgeRange range;
        try {
            range = json.readValue(expected, ReviewedAgeRange.class);
        } catch (JacksonException invalid) {
            return Verdict.UNKNOWN;
        }
        if (range == null) return Verdict.UNKNOWN;
        String condition = range.asOf() + " 기준 만 " + range.min() + "~" + range.max() + "세";
        if (age != null && age.birthYear() != null) {
            Boolean eligible = age.matchesBirthYearRange(range.asOf(), range.min(), range.max());
            reasons.add(condition + (eligible == null ? " · 생일 확인 필요" : eligible ? " · 충족" : " · 불일치"));
            return eligible == null ? Verdict.UNKNOWN : eligible ? Verdict.PASS : Verdict.FAIL;
        }
        if (age == null || !"CONFIRMED".equals(age.state()) || age.ageBasis() != ChatAgeProfile.Basis.INTERNATIONAL
                || age.years() == null || !range.asOf().equals(age.ageAsOf())) {
            reasons.add(condition + " 조건을 판단하려면 해당 기준일의 만 나이 확인이 필요합니다.");
            return Verdict.UNKNOWN;
        }
        boolean within = range.min() <= age.years() && age.years() <= range.max();
        reasons.add(condition + " · 확인한 나이 " + age.years() + "세 (" + (within ? "충족" : "불일치") + ")");
        return within ? Verdict.PASS : Verdict.FAIL;
    }
}
