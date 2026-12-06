package com.example.tvguard;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class Policy {
    public final long budgetMinutes;
    public final long holidayBudgetMinutes;
    public final String mode;
    public final Set<String> allow;
    public final Set<String> entertainment;
    public final Set<String> normal;
    public final Set<String> study;
    public final Set<String> locked;
    public final int version;
    public final Map<String, AppLimit> appLimits;
    public final Map<String, AppLimit> groups;
    public final Map<String, String> calendar;
    public final QuizConfig quiz;
    public final int questionBankVersion;

    public Policy(long budgetMinutes, String mode, Set<String> allow,
                  Set<String> entertainment, Set<String> locked, int version) {
        this(budgetMinutes, -1, mode, allow, entertainment,
                new HashSet<String>(), locked, version,
                new HashMap<String, AppLimit>(),
                new HashMap<String, AppLimit>(),
                new HashMap<String, String>());
    }

    public Policy(long budgetMinutes, String mode, Set<String> allow,
                  Set<String> entertainment, Set<String> locked, int version,
                  Map<String, AppLimit> appLimits) {
        this(budgetMinutes, -1, mode, allow, entertainment,
                new HashSet<String>(), locked, version, appLimits,
                new HashMap<String, AppLimit>(),
                new HashMap<String, String>());
    }

    public Policy(long budgetMinutes, long holidayBudgetMinutes, String mode,
                  Set<String> allow, Set<String> entertainment,
                  Set<String> locked, int version,
                  Map<String, AppLimit> appLimits,
                  Map<String, String> calendar) {
        this(budgetMinutes, holidayBudgetMinutes, mode, allow, entertainment,
                new HashSet<String>(), locked, version, appLimits,
                new HashMap<String, AppLimit>(), calendar);
    }

    public Policy(long budgetMinutes, long holidayBudgetMinutes, String mode,
                  Set<String> allow, Set<String> entertainment,
                  Set<String> normal, Set<String> locked, int version,
                  Map<String, AppLimit> appLimits,
                  Map<String, AppLimit> groups,
                  Map<String, String> calendar) {
        this(budgetMinutes, holidayBudgetMinutes, mode, allow, entertainment,
                normal, new HashSet<String>(), locked, version,
                appLimits, groups, calendar);
    }

    public Policy(long budgetMinutes, long holidayBudgetMinutes, String mode,
                  Set<String> allow, Set<String> entertainment,
                  Set<String> normal, Set<String> study, Set<String> locked,
                  int version, Map<String, AppLimit> appLimits,
                  Map<String, AppLimit> groups,
                  Map<String, String> calendar) {
        this(budgetMinutes, holidayBudgetMinutes, mode, allow, entertainment,
                normal, study, locked, version, appLimits, groups, calendar,
                QuizConfig.disabled(), 1);
    }

    public Policy(long budgetMinutes, long holidayBudgetMinutes, String mode,
                  Set<String> allow, Set<String> entertainment,
                  Set<String> normal, Set<String> study, Set<String> locked,
                  int version, Map<String, AppLimit> appLimits,
                  Map<String, AppLimit> groups,
                  Map<String, String> calendar, QuizConfig quiz,
                  int questionBankVersion) {
        this.budgetMinutes = budgetMinutes;
        this.holidayBudgetMinutes = holidayBudgetMinutes;
        this.mode = mode;
        this.allow = allow;
        this.entertainment = entertainment;
        this.normal = normal;
        this.study = study;
        this.locked = locked;
        this.version = version;
        this.appLimits = appLimits;
        this.groups = groups;
        this.calendar = calendar;
        this.quiz = quiz;
        this.questionBankVersion = questionBankVersion;
    }
}
