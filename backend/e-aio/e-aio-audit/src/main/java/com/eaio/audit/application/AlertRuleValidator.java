package com.eaio.audit.application;

final class AlertRuleValidator {

    private AlertRuleValidator() {
    }

    static void validate(String expr) {
        AlertExprParser.parse(expr);
    }
}
