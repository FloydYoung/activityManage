package com.xingong.activitymanage.system.service;

import java.util.List;

final class AssignmentScope {
    private static final List<String> LEVELS = List.of("SELF", "CURRENT_ORGANIZATION", "ORGANIZATION_AND_DESCENDANTS");

    private AssignmentScope() {}

    static boolean valid(String scope) {
        return scope != null && LEVELS.contains(scope);
    }

    static boolean allows(String max, String requested, String type) {
        if (!valid(requested) || !valid(max) || LEVELS.indexOf(requested) > LEVELS.indexOf(max)) return false;
        return !"ORGANIZATION_AND_DESCENDANTS".equals(requested) || "SCHOOL".equals(type) || "COLLEGE".equals(type);
    }
}
